package eu.tintera.plume.features.media

import eu.tintera.plume.core.ui.TextClipboard
import eu.tintera.plume.core.files.MediaSaver
import eu.tintera.plume.core.files.autosavesToGallery
import eu.tintera.plume.core.files.copiesAnyFile
import eu.tintera.plume.core.files.MediaSharer
import eu.tintera.plume.core.files.UnknownClipboardChanges
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_save_denied
import eu.tintera.plume.resources.media_save_failed
import eu.tintera.plume.resources.media_saved_as
import eu.tintera.plume.resources.media_share_failed
import eu.tintera.plume.resources.media_saved
import eu.tintera.plume.resources.media_saved_downloads
import eu.tintera.plume.resources.media_copied
import eu.tintera.plume.resources.media_copy_ready_photo
import eu.tintera.plume.resources.media_copy_ready_video
import eu.tintera.plume.resources.media_copy_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Uložení do galerie, „Uložit jako…", kopírování do schránky a sdílení média, na kterém
 * uživatel stojí. Originál stahuje [ViewerDownloads], tady se s ním jen naloží.
 *
 * Část [MediaViewerViewModel] — ten na ni deleguje.
 */
internal class ViewerMediaActions(
    private val state: MutableStateFlow<MediaViewerState>,
    private val scope: CoroutineScope,
    private val downloads: ViewerDownloads,
    private val saver: MediaSaver,
    private val sharer: MediaSharer,
    private val clipboard: TextClipboard?,
) {
    /**
     * Uloží snímek nebo video, na kterém uživatel stojí, do galerie.
     *
     * Běží ve `scope`: zavření prohlížeče ukládání zruší, dřív než uživatel uvidí,
     * jestli se povedlo.
     */
    fun save(messageId: Long) {
        scope.launch {
            val file = prepare(messageId, MediaTask.Gallery) ?: return@launch
            val saved = saver.save(file.path, file.fileName, file.isVideo)
            val done = if (autosavesToGallery) Res.string.media_saved else Res.string.media_saved_downloads
            // Soubor ve Stažených (desktop) jde z hlášky ukázat ve složce; galerie telefonu ne.
            downloads.finish(
                messageId,
                UiText(if (saved != null) done else Res.string.media_save_failed),
                saved?.file?.let { NoticeAction.RevealInFolder(it) },
            )
        }
    }

    /**
     * Jde médium, na kterém uživatel stojí, zkopírovat do schránky? Fotka všude, video jen tam,
     * kde schránka nese soubory ([copiesAnyFile], desktop).
     */
    fun canCopy(item: ViewerItem): Boolean = when (item.media) {
        is MessageMedia.Photo -> true
        is MessageMedia.Video -> copiesAnyFile
        else -> false
    }

    /**
     * Zkopíruje ostrou verzi média do schránky ([MediaSharer.copy]). Hláška jen tam, kde
     * zkopírování nepotvrdí systém sám (`TextClipboard.confirmsCopy`, Android 13+ ukáže náhled).
     *
     * Čekání na stažení videa trvá i minuty. Když si uživatel mezitím zkopíroval něco jiného,
     * schránka se mu nepřepíše; hláška nabídne „Kopírovat" ([NoticeAction.CopyReady]).
     * [guard] `false` = to „Kopírovat" z hlášky, tam už se hlídat nemá.
     */
    fun copy(messageId: Long, guard: Boolean = true) {
        scope.launch {
            val watch = if (guard) sharer.watchClipboard() else UnknownClipboardChanges
            val file = try {
                prepare(messageId, MediaTask.Copy, failure = Res.string.media_copy_failed)
            } finally {
                watch.stop()
            } ?: return@launch
            if (watch.changed) {
                val ready = if (file.isVideo) Res.string.media_copy_ready_video else Res.string.media_copy_ready_photo
                downloads.finish(messageId, UiText(ready), NoticeAction.CopyReady(messageId))
                return@launch
            }
            val copied = sharer.copy(file.path, file.fileName, isImage = !file.isVideo)
            finish(
                messageId,
                when {
                    !copied -> Res.string.media_copy_failed
                    clipboard?.confirmsCopy == true -> null
                    else -> Res.string.media_copied
                },
            )
        }
    }

    /** Systémový dialog sdílení. Hláška jen při selhání — úspěch je vidět na dialogu samém. */
    fun share(messageId: Long) {
        scope.launch {
            val file = prepare(messageId, MediaTask.Share) ?: return@launch
            val shared = sharer.share(file.path, file.fileName)
            finish(messageId, if (shared) null else Res.string.media_share_failed)
        }
    }

    /**
     * Soubor pro „Uložit jako…". Výběr umístění je aktivita systému, takže ho spouští obrazovka;
     * odsud jen dostane stažený soubor a jméno. Výsledek hlásí zpátky [onSavedAs].
     */
    suspend fun prepareSaveAs(messageId: Long): PreparedMedia? = prepare(messageId, MediaTask.SaveAs)

    /** `null` = uživatel výběr umístění zavřel; to není chyba a hláška by jen rušila. */
    fun onSavedAs(messageId: Long, saved: Boolean?) {
        finish(
            messageId,
            when (saved) {
                true -> Res.string.media_saved_as
                false -> Res.string.media_save_failed
                null -> null
            },
        )
    }

    /** Stažená ostrá verze média, viz [ViewerDownloads.prepare]. */
    suspend fun prepare(
        messageId: Long,
        task: MediaTask,
        failure: StringResource = Res.string.media_save_failed,
    ): PreparedMedia? = downloads.prepare(messageId, task, failure)

    fun finish(messageId: Long, notice: StringResource?) = downloads.finish(messageId, notice?.let { UiText(it) })

    /** Systém zápis do galerie nepovolil. Bez hlášky by ťuknutí vypadalo, že nic neudělalo. */
    fun onSaveDenied() {
        state.update { it.copy(notice = UiText(Res.string.media_save_denied)) }
    }
}
