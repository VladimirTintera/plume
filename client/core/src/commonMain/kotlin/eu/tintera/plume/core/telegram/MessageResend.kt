package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.InputAnimation
import dev.g000sha256.tdl.dto.InputAudio
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageAnimation
import dev.g000sha256.tdl.dto.InputMessageAudio
import dev.g000sha256.tdl.dto.InputMessageContent
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.InputMessagePhoto
import dev.g000sha256.tdl.dto.InputMessageReplyTo
import dev.g000sha256.tdl.dto.InputMessageReplyToExternalMessage
import dev.g000sha256.tdl.dto.InputMessageReplyToMessage
import dev.g000sha256.tdl.dto.InputMessageReplyToStory
import dev.g000sha256.tdl.dto.InputMessageVideo
import dev.g000sha256.tdl.dto.InputMessageVideoNote
import dev.g000sha256.tdl.dto.InputMessageVoiceNote
import dev.g000sha256.tdl.dto.InputPhoto
import dev.g000sha256.tdl.dto.InputTextQuote
import dev.g000sha256.tdl.dto.InputThumbnail
import dev.g000sha256.tdl.dto.InputVideo
import dev.g000sha256.tdl.dto.InputVideoNote
import dev.g000sha256.tdl.dto.InputVoiceNote
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageReplyTo
import dev.g000sha256.tdl.dto.MessageReplyToMessage
import dev.g000sha256.tdl.dto.MessageReplyToStory
import dev.g000sha256.tdl.dto.MessageSelfDestructType
import dev.g000sha256.tdl.dto.MessageSendOptions
import dev.g000sha256.tdl.dto.MessageSendingStateFailed
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.MessageVideoNote
import dev.g000sha256.tdl.dto.MessageVoiceNote
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Opakované odeslání neodeslaných zpráv.
 *
 * Běžně ho dělá TDLib (`resendMessages`). **Soubor, který server přibrzdil už při nahrávání, ale
 * TDLib znovu poslat odmítne**: `FileManager::on_upload_error_impl` přepíše kód chyby 429 na 400
 * a `can_resend_message` pouští jen 429. Takovou zprávu proto složíme z jejího obsahu znovu
 * a starou smažeme. Soubor jde týmž id, takže TDLib naváže na to, co už nahrál.
 */
internal class MessageResend {

    /** Druhé ťuknutí počká a zprávu už nenajde — jinak by odešla dvakrát. */
    private val mutex = Mutex()

    /** Zprávy poslané potichu. TDLib to u zprávy neprozradí a opakovaná by zazvonila. */
    private val silent = MutableStateFlow<Set<FailedUpload>>(emptySet())

    fun rememberSilent(chatId: Long, messageIds: List<Long>) {
        silent.update { known -> known + messageIds.map { FailedUpload(chatId, it) } }
    }

    /** Neodeslaná zpráva dostala nové id; odeslané už stačí zapomenout ([newId] `null`). */
    fun moved(chatId: Long, oldId: Long, newId: Long?) {
        val old = FailedUpload(chatId, oldId)
        silent.update { known ->
            if (old !in known) known else known - old + setOfNotNull(newId?.let { FailedUpload(chatId, it) })
        }
    }

    suspend fun resend(client: TdlClient, chatId: Long, messageIds: List<Long>): Result<Unit> = mutex.withLock {
        val ids = messageIds.sorted()
        val messages = ids.map { id ->
            client.getMessage(chatId = chatId, messageId = id).toResult().getOrElse { return@withLock Result.failure(it) }
        }
        if (messages.any { (it.sendingState as? MessageSendingStateFailed)?.isUploadLimit() == true }) {
            sendAgain(client, chatId, messages)
        } else {
            resendByTdlib(client, chatId, ids)
        }
    }

    /**
     * `quote` jde `null`: jinou citaci chce server jen u `needAnotherReplyQuote`, a taková zpráva
     * se k opakování nenabízí ([toSendFailure]). Hvězdy taky ne — placené zprávy Plume neumí.
     * Zpráva, kterou TDLib znovu poslat nedokázal, má ve výsledku `null`; když je to každá, je to
     * neúspěch, jinak by ťuknutí nic neudělalo a nikdo by se nedozvěděl proč.
     */
    private suspend fun resendByTdlib(client: TdlClient, chatId: Long, ids: List<Long>): Result<Unit> =
        client.resendMessages(
            chatId = chatId,
            messageIds = ids.toLongArray(),
            quote = null,
            paidMessageStarCount = 0,
        )
            .toResult()
            .mapCatching { result ->
                check(result.messages.any { it != null }) { "TDLib nic znovu neposlal: $ids" }
            }

    /** Nejdřív poslat, pak smazat: když odeslání selže, neodeslaná zpráva v chatu zůstane. */
    private suspend fun sendAgain(client: TdlClient, chatId: Long, messages: List<Message>): Result<Unit> {
        val contents = messages.map { message ->
            message.takeIf { it.canSendAgain() }?.content?.toUploadAgain(message.selfDestructType)
                ?: return Result.failure(IllegalStateException("Zprávu ${message.id} nejde složit znovu."))
        }
        val first = messages.first()
        val replyTo = first.replyTo?.toInput(chatId)
        val quiet = FailedUpload(chatId, first.id) in silent.value
        val options = first.resendOptions(quiet)
        val sent = if (contents.size == 1) {
            client.sendMessage(
                chatId = chatId,
                topicId = first.topicId,
                replyTo = replyTo,
                options = options,
                replyMarkup = null,
                inputMessageContent = contents.single(),
            ).toResult().map { listOf(it.id) }
        } else {
            client.sendMessageAlbum(
                chatId = chatId,
                topicId = first.topicId,
                replyTo = replyTo,
                options = options,
                inputMessageContents = contents.toTypedArray(),
            ).toResult().map { album -> album.messages.filterNotNull().map { it.id } }
        }
        return sent.mapCatching { newIds ->
            if (quiet) rememberSilent(chatId, newIds)
            client.deleteMessages(
                chatId = chatId,
                messageIds = messages.map { it.id }.toLongArray(),
                revoke = false,
            ).toResult().getOrThrow()
        }
    }
}

/** Proč zpráva neodešla a jestli jde poslat znovu; `null`, když odeslání neselhalo. */
internal fun Message.sendFailure(): SendFailure? {
    val failed = sendingState as? MessageSendingStateFailed ?: return null
    return failed.toSendFailure(
        canSendAgain = canRebuild(),
    ).copy(upload = FailedUpload(chatId, id).takeIf { failed.isUploadLimit() })
}

/** Zprávu umíme složit znovu z jejího obsahu. */
internal fun Message.canRebuild(): Boolean = canSendAgain() && content.toUploadAgain(selfDestructType) != null

/**
 * Server přibrzdil nahrávání souboru. Kód 400 s textem o limitu vyrábí jen nahrávání souboru;
 * u skutečné 429 rozhoduje `canRetry` od TDLib (třeba přeposlanou zprávu znovu poslat nejde).
 */
internal fun MessageSendingStateFailed.isUploadLimit(): Boolean =
    !canRetry && error.code != TOO_MANY_REQUESTS && floodWaitSeconds(error.message) != null

/** Přeposlaná zpráva, zpráva přes bota a navržený příspěvek by se složením změnily v něco jiného. */
private fun Message.canSendAgain(): Boolean =
    forwardInfo == null && viaBotUserId == 0L && suggestedPostInfo == null

/**
 * Obsah neodeslané zprávy jako nový obsah k odeslání; `null` u typů, které soubor nenahrávají.
 *
 * Náhled musí jít cestou, `InputFileId` u něj TDLib odmítne (`get_input_thumbnail_file_id`).
 */
internal fun MessageContent.toUploadAgain(selfDestructType: MessageSelfDestructType?): InputMessageContent? = when (this) {
    is MessagePhoto -> photo.sizes.filterNotNull().maxByOrNull { it.width.toLong() * it.height }?.let { original ->
        InputMessagePhoto(
            photo = InputPhoto(
                photo = InputFileId(id = original.photo.id),
                thumbnail = null,
                video = null,
                addedStickerFileIds = intArrayOf(),
                width = original.width,
                height = original.height,
            ),
            caption = caption,
            showCaptionAboveMedia = showCaptionAboveMedia,
            selfDestructType = selfDestructType,
            hasSpoiler = hasSpoiler,
        )
    }

    is MessageVideo -> InputMessageVideo(
        video = InputVideo(
            video = InputFileId(id = video.video.id),
            thumbnail = video.thumbnail?.toInput(),
            cover = null,
            startTimestamp = startTimestamp,
            addedStickerFileIds = intArrayOf(),
            duration = video.duration,
            width = video.width,
            height = video.height,
            supportsStreaming = video.supportsStreaming,
        ),
        caption = caption,
        showCaptionAboveMedia = showCaptionAboveMedia,
        selfDestructType = selfDestructType,
        hasSpoiler = hasSpoiler,
    )

    is MessageDocument -> InputMessageDocument(
        document = InputDocument(
            document = InputFileId(id = document.document.id),
            thumbnail = document.thumbnail?.toInput(),
            // Soubor zůstane souborem, jako při prvním odeslání.
            disableContentTypeDetection = true,
        ),
        caption = caption,
    )

    is MessageAudio -> InputMessageAudio(
        audio = InputAudio(
            audio = InputFileId(id = audio.audio.id),
            albumCoverThumbnail = audio.albumCoverThumbnail?.toInput(),
            duration = audio.duration,
            title = audio.title,
            performer = audio.performer,
        ),
        caption = caption,
    )

    is MessageAnimation -> InputMessageAnimation(
        animation = InputAnimation(
            animation = InputFileId(id = animation.animation.id),
            thumbnail = animation.thumbnail?.toInput(),
            addedStickerFileIds = intArrayOf(),
            duration = animation.duration,
            width = animation.width,
            height = animation.height,
        ),
        caption = caption,
        showCaptionAboveMedia = showCaptionAboveMedia,
        hasSpoiler = hasSpoiler,
    )

    is MessageVoiceNote -> InputMessageVoiceNote(
        voiceNote = InputVoiceNote(
            voiceNote = InputFileId(id = voiceNote.voice.id),
            duration = voiceNote.duration,
            waveform = voiceNote.waveform,
        ),
        caption = caption,
        selfDestructType = selfDestructType,
    )

    is MessageVideoNote -> InputMessageVideoNote(
        videoNote = InputVideoNote(
            videoNote = InputFileId(id = videoNote.video.id),
            thumbnail = videoNote.thumbnail?.toInput(),
            duration = videoNote.duration,
            length = videoNote.length,
        ),
        selfDestructType = selfDestructType,
    )

    else -> null
}

private fun Thumbnail.toInput(): InputThumbnail? =
    file.local.path.takeIf { it.isNotEmpty() && file.local.isDownloadingCompleted }
        ?.let { InputThumbnail(thumbnail = InputFileLocal(path = it), width = width, height = height) }

private fun MessageReplyTo.toInput(chatId: Long): InputMessageReplyTo? = when (this) {
    is MessageReplyToMessage -> {
        val quote = quote?.takeIf { it.isManual }
            ?.let { InputTextQuote(text = it.text, richTexts = it.richTexts, position = it.position) }
        when {
            messageId == 0L -> null
            this.chatId == chatId -> InputMessageReplyToMessage(
                messageId = messageId,
                quote = quote,
                checklistTaskId = checklistTaskId,
                pollOptionId = pollOptionId,
            )
            else -> InputMessageReplyToExternalMessage(
                chatId = this.chatId,
                messageId = messageId,
                quote = quote,
                checklistTaskId = checklistTaskId,
                pollOptionId = pollOptionId,
            )
        }
    }
    is MessageReplyToStory -> InputMessageReplyToStory(storyPosterChatId = storyPosterChatId, storyId = storyId)
}

/** Plán a efekt zprávy; tiché odeslání zpráva od TDLib nenese ([MessageResend.rememberSilent]). */
private fun Message.resendOptions(silent: Boolean): MessageSendOptions? {
    if (!silent && schedulingState == null && effectId == 0L) return null
    return MessageSendOptions(
        suggestedPostInfo = null,
        disableNotification = silent,
        fromBackground = false,
        protectContent = false,
        allowPaidBroadcast = false,
        paidMessageStarCount = 0,
        updateOrderOfInstalledStickerSets = false,
        schedulingState = schedulingState,
        effectId = effectId,
        sendingId = 0,
        onlyPreview = false,
    )
}

private const val TOO_MANY_REQUESTS = 429
