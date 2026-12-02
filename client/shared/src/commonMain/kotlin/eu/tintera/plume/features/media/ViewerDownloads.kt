package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.files.savedFileName
import eu.tintera.plume.core.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource

/**
 * Ostrá verze média pro akci prohlížeče (uložit, kopírovat, sdílet, text z fotky…) — stažení,
 * jeho průběh a zrušení.
 *
 * Akce potřebují celý soubor, takže u videa, které ještě stažené není, se čeká i minuty. Aby
 * bylo poznat proč, nese [MediaViewerState.busy] průběh ([BusyMedia.progress]) a tlačítko z něj
 * kreslí kolečko; trvá-li to déle než [HINT_DELAY_MS], řekne to hláška ([MediaViewerState.downloadHint]).
 * Ťuknutí na kolečko nebo „Zrušit" v hlášce akci zruší ([cancel]).
 *
 * Volá se jen z hlavního vlákna (ViewModel a obrazovka), proto obyčejné mapy.
 */
internal class ViewerDownloads(
    private val files: FileRepository,
    private val state: MutableStateFlow<MediaViewerState>,
    /** Kde doběhne zrušení stahování v TDLib — zrušení akce samo je okamžité. */
    private val scope: CoroutineScope,
    private val logger: Logger,
) {
    /** Běžící akce podle zprávy; zruší je [cancel]. */
    private val jobs = mutableMapOf<Long, Job>()

    /** Soubor, jehož stahování spustila akce sama — jen to se při zrušení zastaví i v TDLib. */
    private val startedDownloads = mutableMapOf<Long, Int>()

    /**
     * Stažená ostrá verze média [messageId] se jménem pro galerii, schránku a sdílení.
     *
     * U fotky `fullFileId`, u videa soubor sám — ne zmenšenina z bubliny. Tlačítko akce po dobu
     * stahování ukazuje průběh, takže druhé ťuknutí nic nespustí. `null`, když se soubor stáhnout
     * nepodařilo (hláška [failure] už je ve stavu), když s tou zprávou už něco běží, nebo když
     * uživatel akci zrušil.
     *
     * Akce je „busy", dokud ji neukončí [finish] — i po návratu odsud, protože po stažení
     * ještě něco dělá (zápis do schránky, rozpoznání textu).
     */
    suspend fun prepare(messageId: Long, task: MediaTask, failure: StringResource): PreparedMedia? {
        val current = state.value
        val item = current.items.firstOrNull { it.messageId == messageId } ?: return null
        if (messageId in current.busy) return null
        val (fileId, isVideo) = when (val media = item.media) {
            is MessageMedia.Photo -> media.fullFileId to false
            is MessageMedia.Video -> media.fileId to true
            else -> return null
        }
        state.update { it.copy(busy = it.busy + (messageId to BusyMedia(task))) }
        jobs[messageId] = currentCoroutineContext().job

        val file = try {
            // Stahoval-li soubor už někdo (přehrávač), zrušení akce mu ho nesmí vzít.
            val before = files.observe(fileId).first()
            if (before !is FileState.Downloading && before !is FileState.Ready) startedDownloads[messageId] = fileId
            awaitFile(messageId, fileId, isVideo)
        } catch (e: CancellationException) {
            // Zrušení zvenku (zavřený popis fotky, zavřený prohlížeč): tlačítko nesmí točit dál.
            clear(messageId)
            throw e
        }
        startedDownloads.remove(messageId)
        if (file !is FileState.Ready) {
            logger.w { "Soubor $fileId se nepodařilo stáhnout." }
            finish(messageId, UiText(failure))
            return null
        }
        return PreparedMedia(
            path = file.path,
            fileName = savedFileName(item.fileName, file.path, item.timestamp, TimeZone.currentSystemDefault()),
            isVideo = isVideo,
        )
    }

    /** Čeká na hotový soubor a cestou hlásí průběh; po [HINT_DELAY_MS] ukáže, proč se čeká. */
    private suspend fun awaitFile(messageId: Long, fileId: Int, isVideo: Boolean): FileState = coroutineScope {
        var totalSize = 0L
        var progress: Float? = null
        val hint = launch {
            delay(HINT_DELAY_MS)
            // Skoro stažené by hláška jen problikla.
            if ((progress ?: 0f) < HINT_MAX_PROGRESS) {
                state.update { it.copy(downloadHint = DownloadHint(messageId, isVideo, totalSize)) }
            }
        }
        files.file(fileId)
            .onEach { file ->
                val downloading = file as? FileState.Downloading
                if (downloading != null && downloading.totalSize > 0) {
                    totalSize = downloading.totalSize
                    progress = downloading.progress
                }
                report(messageId, progress)
            }
            .first { it is FileState.Ready || it is FileState.Failed }
            .also { hint.cancel() }
    }

    /**
     * Průběh do stavu, jen po celých procentech: TDLib hlásí průběh po každém kousku a každá
     * změna stavu znovu skládá prohlížeč.
     */
    private fun report(messageId: Long, progress: Float?) {
        val rounded = progress?.let { (it * PERCENT).toInt() / PERCENT }
        state.update { current ->
            val busy = current.busy[messageId] ?: return@update current
            if (busy.progress == rounded) current else current.copy(busy = current.busy + (messageId to busy.copy(progress = rounded)))
        }
    }

    /**
     * Zruší akci nad [messageId]. Stahování v TDLib se zastaví jen tehdy, když ho spustila
     * akce sama — video, které zároveň streamuje přehrávač, se stahuje dál.
     */
    fun cancel(messageId: Long) {
        jobs.remove(messageId)?.cancel()
        startedDownloads.remove(messageId)?.let { fileId -> scope.launch { files.cancelDownload(fileId) } }
        clear(messageId)
    }

    /** Akce skončila: tlačítko zpátky, hláška [notice] (`null` = bez hlášky) s akcí [action]. */
    fun finish(messageId: Long, notice: UiText?, action: NoticeAction? = null) {
        jobs.remove(messageId)
        state.update {
            it.copy(
                busy = it.busy - messageId,
                downloadHint = it.downloadHint?.takeUnless { hint -> hint.messageId == messageId },
                notice = notice ?: it.notice,
                noticeAction = if (notice != null) action else it.noticeAction,
            )
        }
    }

    private fun clear(messageId: Long) {
        jobs.remove(messageId)
        state.update {
            it.copy(
                busy = it.busy - messageId,
                downloadHint = it.downloadHint?.takeUnless { hint -> hint.messageId == messageId },
            )
        }
    }

    internal companion object {
        /** Kratší čekání vysvětlovat netřeba, stačí kolečko. */
        const val HINT_DELAY_MS = 1_500L

        /** Nad touhle částí staženého by hláška stihla jen probliknout. */
        const val HINT_MAX_PROGRESS = 0.5f

        private const val PERCENT = 100f
    }
}

/** Co s médiem právě běží a kolik je staženo; podle toho tlačítko akce ukazuje průběh. */
data class BusyMedia(
    val task: MediaTask,
    /** Stažená část originálu 0f–1f; `null` = velikost ještě není známá (neurčité čekání). */
    val progress: Float? = null,
)

/**
 * Hláška, proč akce trvá: stahuje se originál. [totalSize] 0 = velikost neznámá. Drží se ve
 * stavu po celou dobu stahování a zmizí s koncem akce — snackbar s ní zmizí taky.
 */
data class DownloadHint(val messageId: Long, val isVideo: Boolean, val totalSize: Long)

/** Akce u jednorázové hlášky ([MediaViewerState.notice]). */
sealed interface NoticeAction {
    /** Uloženo do Stažených (desktop): „Zobrazit ve složce". */
    data class RevealInFolder(val path: String) : NoticeAction

    /** Video je stažené, ale schránku mezitím změnil někdo jiný: „Kopírovat" na požádání. */
    data class CopyReady(val messageId: Long) : NoticeAction
}
