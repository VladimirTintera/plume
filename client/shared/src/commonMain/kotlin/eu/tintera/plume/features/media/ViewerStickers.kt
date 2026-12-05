package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.sticker_prepare_failed
import eu.tintera.plume.resources.media_attached_stickers_failed
import eu.tintera.plume.resources.media_attached_stickers_none
import eu.tintera.plume.core.telegram.StickerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Samolepky v prohlížeči: samolepka z fotky (stažení pro tvorbu samolepky) a sady samolepek
 * nalepených na médiu.
 *
 * Část [MediaViewerViewModel] — ten na ni deleguje.
 */
internal class ViewerStickers(
    private val state: MutableStateFlow<MediaViewerState>,
    private val scope: CoroutineScope,
    private val downloads: ViewerDownloads,
    private val stickers: StickerRepository?,
    private val logger: Logger,
) {
    /** Fotku stáhne a předá tvorbě samolepky ([MediaViewerState.stickerSource]). */
    fun makeSticker(messageId: Long) {
        val photo = state.value.items.firstOrNull { it.messageId == messageId }?.media as? MessageMedia.Photo ?: return
        scope.launch {
            val file = downloads.prepare(messageId, MediaTask.Sticker, failure = Res.string.sticker_prepare_failed) ?: return@launch
            finish(messageId, null)
            state.update { it.copy(stickerSource = StickerSource(file.path, photo.width, photo.height)) }
        }
    }

    fun stickerSourceHandled() = state.update { it.copy(stickerSource = null) }

    /** Nabídnout „Samolepky na fotce" u stránky [item]: jen fotka nebo video, které je mají. */
    fun hasAttachedStickers(item: ViewerItem): Boolean = stickers != null && when (val media = item.media) {
        is MessageMedia.Photo -> media.hasStickers
        is MessageMedia.Video -> media.hasStickers
        else -> false
    }

    /**
     * Sady samolepek nalepených na médium zprávy [messageId] (`getAttachedStickerSets`). Jediná
     * sada se otevře rovnou, víc se nabídne seznamem.
     */
    fun showAttachedStickers(messageId: Long) {
        val repository = stickers ?: return
        val media = state.value.items.firstOrNull { it.messageId == messageId }?.media ?: return
        val fileId = when (media) {
            is MessageMedia.Photo -> media.fullFileId
            is MessageMedia.Video -> media.fileId
            else -> return
        }
        scope.launch {
            repository.attachedStickerSets(fileId)
                .onSuccess { sets ->
                    state.update {
                        when (sets.size) {
                            0 -> it.copy(notice = UiText(Res.string.media_attached_stickers_none))
                            1 -> it.copy(openStickerSetId = sets.single().id)
                            else -> it.copy(attachedStickerSets = sets)
                        }
                    }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Sady samolepek na fotce ($fileId) se nepodařilo načíst." }
                    state.update { it.copy(notice = failure.userMessage(Res.string.media_attached_stickers_failed)) }
                }
        }
    }

    fun openStickerSet(setId: Long) = state.update { it.copy(attachedStickerSets = null, openStickerSetId = setId) }

    fun dismissAttachedStickers() = state.update { it.copy(attachedStickerSets = null, openStickerSetId = null) }

    private fun finish(messageId: Long, notice: StringResource?) = downloads.finish(messageId, notice?.let { UiText(it) })
}
