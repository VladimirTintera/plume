package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageSendingStatePending
import dev.g000sha256.tdl.dto.MessageSticker
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateDeleteMessages
import dev.g000sha256.tdl.dto.UpdateFile
import dev.g000sha256.tdl.dto.UpdateFileAddedToDownloads
import dev.g000sha256.tdl.dto.UpdateFileDownload
import dev.g000sha256.tdl.dto.UpdateFileRemovedFromDownloads
import dev.g000sha256.tdl.dto.UpdateMessageSendFailed
import dev.g000sha256.tdl.dto.UpdateMessageSendSucceeded
import dev.g000sha256.tdl.dto.UpdateNewMessage
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [TransferMonitor] nad `updateFile`: nahrávání i stahování se hlásí týmž updatem
 * (`remote.isUploadingActive` / `local.isDownloadingActive`), jako průběh u zprávy
 * v [TdlFileRepository]. Které stahování se počítá, říká seznam Stahování
 * (`updateFileAddedToDownloads`, `updateFileDownload`, `updateFileRemovedFromDownloads`).
 *
 * Ke zrušení nahrávání ([cancelUploads]) se vedou i rozesílané zprávy s jejich soubory
 * (`updateNewMessage` se stavem odesílání, konec `updateMessageSendSucceeded` / `…Failed`
 * / `updateDeleteMessages`): TDLib nahrávání přílohy zastaví jen smazáním zprávy.
 *
 * Všechny zdroje jdou JEDNÍM odběrem (`merge`), takže vymazání po výměně klienta nepředběhne
 * poslední update starého. Zámek je kvůli [cancelUploads], které čte stav z jiné korutiny.
 */
class TdlTransferMonitor(
    private val holder: TelegramClientHolder,
    session: TelegramSession,
    scope: CoroutineScope,
) : TransferMonitor {

    private val logger = Logger.withTag("Transfers")

    private val uploadTracker = TransferTracker()
    private val downloadTracker = TransferTracker(onlyListed = true)
    private val _uploads = MutableStateFlow(TransferActivity.Idle)
    private val _downloads = MutableStateFlow(TransferActivity.Idle)
    override val uploads: StateFlow<TransferActivity> = _uploads.asStateFlow()
    override val downloads: StateFlow<TransferActivity> = _downloads.asStateFlow()
    private val _uploadQueue = MutableStateFlow<Map<Int, QueuedUpload>>(emptyMap())
    override val uploadQueue: StateFlow<Map<Int, QueuedUpload>> = _uploadQueue.asStateFlow()

    private val mutex = Mutex()

    /** Rozesílané zprávy (chat, id) a soubory, které nahrávají. */
    private val sending = mutableMapOf<Pair<Long, Long>, List<Int>>()

    /** Komu nahrávaný soubor patří — pro frontu („čeká na fotku v chatu …"). */
    private val owners = mutableMapOf<Int, UploadOwner>()

    /** Soubory, o kterých přišel update; snímek po startu ([Event.Restored]) je nepřepíše. */
    private val liveFiles = mutableSetOf<Int>()

    private sealed interface Event {
        class FileChanged(val file: File) : Event
        /** Rozestahovaný soubor ze seznamu v databázi (snímek z doby dotazu). */
        class Restored(val fileId: Int, val file: File?) : Event
        class Listed(val fileId: Int, val listed: Boolean) : Event
        class Sending(val message: Message) : Event
        class Sent(val chatId: Long, val messageIds: List<Long>) : Event
        data object Cleared : Event
    }

    init {
        scope.launch {
            merge(
                // Updaty jedním proudem v pořadí od TDLib: `merge` po typech pořadí mezi nimi
                // nedrží (přidání do seznamu stahování a odebrání z něj by se mohly prohodit).
                holder.updates { allUpdates }.mapNotNull { it.transferEvent() },
                // `fileId` platí jen v jedné databázi; po odhlášení by starý soubor visel navždy.
                holder.replaced.map { Event.Cleared },
                session.authStage.filter { it == AuthStage.Ready }.transform { emitActiveDownloads(this) },
            ).collect { event -> mutex.withLock { handle(event) } }
        }
    }

    override suspend fun cancelUploads() {
        val targets = mutex.withLock {
            val active = uploadTracker.activeFileIds
            sending.filterValues { files -> files.any { it in active } }.keys
        }
        logger.i { "Ruším odesílání, počet zpráv: ${targets.size}." }
        // Smazání zastaví nahrávání; zpráva zmizí z konverzace updatem jako po křížku u ní.
        targets.groupBy({ it.first }, { it.second }).forEach { (chatId, messageIds) ->
            holder.client.deleteMessages(chatId = chatId, messageIds = messageIds.toLongArray(), revoke = true)
                .toResult()
                .onFailure { logger.w(it) { "Odesílání v chatu $chatId nejde zrušit." } }
        }
    }

    private fun handle(event: Event) {
        when (event) {
            is Event.FileChanged -> {
                liveFiles += event.file.id
                applyFile(event.file)
            }

            is Event.Listed -> {
                liveFiles += event.fileId
                _downloads.value = downloadTracker.listed(event.fileId, event.listed)
            }

            // Snímek je z doby dotazu. Soubor, o kterém mezitím přišel update („hotovo"), by
            // vrátil mezi stahované — a služba v popředí by kvůli němu běžela do restartu.
            is Event.Restored -> if (event.fileId !in liveFiles) {
                _downloads.value = downloadTracker.listed(event.fileId, listed = true)
                event.file?.let(::applyFile)
            }

            is Event.Sending -> {
                val message = event.message
                if (!message.isOutgoing || message.sendingState !is MessageSendingStatePending) return
                val files = message.content.uploadedFileIds()
                if (files.isEmpty()) return
                sending[message.chatId to message.id] = files
                message.content.uploadOwner(message.chatId, message.id)?.let { owner -> files.forEach { owners[it] = owner } }
                publishUploads()
            }

            is Event.Sent -> {
                event.messageIds.forEach { id -> sending.remove(event.chatId to id)?.forEach(owners::remove) }
                publishUploads()
            }

            Event.Cleared -> {
                liveFiles.clear()
                uploadTracker.clear()
                sending.clear()
                owners.clear()
                publishUploads()
                _downloads.value = downloadTracker.clear()
            }
        }
    }

    private fun applyFile(file: File) {
        val remote = file.remote
        val local = file.local
        val total = file.size.takeIf { it > 0 } ?: file.expectedSize
        uploadTracker.update(
            fileId = file.id,
            transferring = remote.isUploadingActive && !remote.isUploadingCompleted,
            transferredBytes = remote.uploadedSize,
            totalBytes = total,
        )
        publishUploads()
        _downloads.value = downloadTracker.update(
            fileId = file.id,
            transferring = local.isDownloadingActive && !local.isDownloadingCompleted,
            transferredBytes = local.downloadedSize,
            totalBytes = total,
        )
    }

    private fun Update.transferEvent(): Event? = when (this) {
        is UpdateFile -> Event.FileChanged(file)
        // Dokončený soubor v seznamu zůstává („Nedávno staženo"), ale už se nepřenáší.
        is UpdateFileAddedToDownloads -> Event.Listed(fileDownload.fileId, listed = fileDownload.completeDate == 0)
        is UpdateFileDownload -> Event.Listed(fileId, listed = completeDate == 0)
        is UpdateFileRemovedFromDownloads -> Event.Listed(fileId, listed = false)
        is UpdateNewMessage -> Event.Sending(message)
        is UpdateMessageSendSucceeded -> Event.Sent(message.chatId, listOf(oldMessageId))
        is UpdateMessageSendFailed -> Event.Sent(message.chatId, listOf(oldMessageId))
        is UpdateDeleteMessages -> Event.Sent(chatId, messageIds.toList())
        else -> null
    }

    /** Souhrn nahrávání s počtem souborů, jejichž zprávu známe — jen ty jde zrušit. */
    private fun publishUploads() {
        val summary = uploadTracker.summary()
        val active = uploadTracker.activeFileIds
        val ofMessages = sending.values.flatten().toSet()
        _uploads.value = summary.copy(cancellable = active.count { it in ofMessages })
        _uploadQueue.value = uploadTracker.queue().mapValues { (fileId, slot) ->
            QueuedUpload(
                position = slot.position,
                chatId = owners[fileId]?.chatId,
                waitingFor = slot.waitingForFileId?.let { ActiveUpload(it, slot.waitingForFraction, owners[it]) },
            )
        }
    }

    /**
     * Rozestahované soubory ze seznamu, který TDLib vede v databázi. Updaty seznamu chodí až po
     * jeho prvním načtení, a stahování, které TDLib po startu sám obnoví, by jinak nikdo neohlásil.
     */
    private suspend fun emitActiveDownloads(collector: FlowCollector<Event>) {
        val client = holder.client
        var offset = ""
        do {
            val page = client.searchFileDownloads(
                query = "",
                onlyActive = true,
                onlyCompleted = false,
                offset = offset,
                limit = PAGE_SIZE,
            ).toResult().onFailure { logger.w(it) { "Rozestahované soubory nejde načíst." } }.getOrNull() ?: return
            for (download in page.files.filterNotNull()) {
                collector.emit(Event.Restored(download.fileId, client.getFile(fileId = download.fileId).toResult().getOrNull()))
            }
            offset = page.nextOffset
        } while (offset.isNotEmpty())
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}

/**
 * Soubory, které rozesílaná zpráva nahrává. Fotka nese všechny velikosti, nahrává se z nich jedna;
 * typ, který tu chybí, se jen nedá zrušit z notifikace (křížek u zprávy funguje dál).
 */
private fun MessageContent.uploadedFileIds(): List<Int> = when (this) {
    is MessagePhoto -> photo.sizes.filterNotNull().map { it.photo.id }
    is MessageVideo -> listOf(video.video.id)
    is MessageDocument -> listOf(document.document.id)
    is MessageAudio -> listOf(audio.audio.id)
    is MessageAnimation -> listOf(animation.animation.id)
    is MessageVoiceNote -> listOf(voiceNote.voice.id)
    is MessageVideoNote -> listOf(videoNote.video.id)
    is MessageSticker -> listOf(sticker.sticker.id)
    else -> emptyList()
}

/** Kdo soubor nahrává, aby šlo říct, na co fronta čeká; typ, který tu chybí, zůstane bez popisu. */
private fun MessageContent.uploadOwner(chatId: Long, messageId: Long): UploadOwner? {
    val (kind, name) = when (this) {
        is MessagePhoto -> UploadKind.Photo to null
        is MessageVideo -> UploadKind.Video to null
        is MessageDocument -> UploadKind.Document to document.fileName
        is MessageAudio -> UploadKind.Audio to audio.fileName
        is MessageAnimation -> UploadKind.Animation to null
        is MessageVoiceNote -> UploadKind.Voice to null
        is MessageVideoNote -> UploadKind.VideoNote to null
        is MessageSticker -> UploadKind.Sticker to null
        else -> return null
    }
    return UploadOwner(chatId = chatId, messageId = messageId, kind = kind, fileName = name?.takeIf { it.isNotBlank() })
}
