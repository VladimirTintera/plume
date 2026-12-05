package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.telegram.ProfileRepository
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_profile_photo_report_failed
import eu.tintera.plume.resources.media_profile_photo_reported
import eu.tintera.plume.core.telegram.PhotoReportReason
import eu.tintera.plume.resources.media_profile_photo_failed
import eu.tintera.plume.resources.media_profile_photo_set
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Správa profilových fotek v prohlížeči: nastavení hlavní, nahlášení cizí a smazání vlastní.
 *
 * Část [MediaViewerViewModel] — ten na ni deleguje.
 */
internal class ViewerProfilePhotos(
    private val chatId: Long,
    private val state: MutableStateFlow<MediaViewerState>,
    private val scope: CoroutineScope,
    private val profileRepository: ProfileRepository,
    /** Přečte seznam profilovek znovu; server po změně mění pořadí i id. */
    private val reloadPhotos: suspend () -> Unit,
    private val logger: Logger,
) {
    /**
     * Starší vlastní profilovka bude zase hlavní. Bez potvrzení — jde to vrátit stejnou cestou.
     * Seznam se pak čte znovu: server fotku přesune na začátek historie.
     */
    fun setMainProfilePhoto(photoId: Long) {
        if (!state.value.ownProfilePhotos) return
        scope.launch {
            profileRepository.setMainProfilePhoto(photoId)
                .onSuccess {
                    reloadPhotos()
                    // Fotka nastavená znovu dostane NOVÉ id a je teď aktuální, tedy poslední.
                    state.update {
                        it.copy(notice = UiText(Res.string.media_profile_photo_set), focusMessageId = it.items.lastOrNull()?.messageId)
                    }
                }
                .onFailure { failure ->
                    state.update { it.copy(notice = failure.reported(Res.string.media_profile_photo_failed)) }
                }
        }
    }

    /** „Nahlásit fotku" v ⋮: napřed výběr důvodu. */
    fun requestReportProfilePhoto(photoId: Long) {
        if (photoId in state.value.reportablePhotos) state.update { it.copy(reportingPhoto = photoId) }
    }

    fun dismissReportProfilePhoto() {
        state.update { it.copy(reportingPhoto = null) }
    }

    fun reportProfilePhoto(reason: PhotoReportReason, text: String) {
        val photoId = state.value.reportingPhoto ?: return
        val fileId = state.value.reportablePhotos[photoId] ?: return
        state.update { it.copy(reportingPhoto = null) }
        scope.launch {
            profileRepository.reportPhoto(chatId, fileId, reason, text.trim())
                .onSuccess { state.update { it.copy(notice = UiText(Res.string.media_profile_photo_reported)) } }
                .onFailure { failure ->
                    state.update { it.copy(notice = failure.reported(Res.string.media_profile_photo_report_failed)) }
                }
        }
    }

    fun requestDeleteProfilePhoto(photoId: Long) {
        if (state.value.ownProfilePhotos) state.update { it.copy(pendingProfilePhotoDelete = photoId) }
    }

    fun dismissDeleteProfilePhoto() {
        state.update { it.copy(pendingProfilePhotoDelete = null) }
    }

    /** Smaže vlastní profilovku; po poslední se prohlížeč zavře, jinak se seznam čte znovu. */
    fun confirmDeleteProfilePhoto() {
        val photoId = state.value.pendingProfilePhotoDelete ?: return
        state.update { it.copy(pendingProfilePhotoDelete = null) }
        scope.launch {
            profileRepository.deleteProfilePhoto(photoId)
                .onSuccess {
                    if (state.value.items.size <= 1) {
                        state.update { it.copy(closed = true) }
                    } else {
                        reloadPhotos()
                    }
                }
                .onFailure { failure ->
                    state.update { it.copy(notice = failure.reported(Res.string.media_profile_photo_failed)) }
                }
        }
    }

    /** Surovou příčinu do logu, uživateli naše věta. Server řekl ne — očekávané selhání, proto `w`. */
    private fun Throwable.reported(message: StringResource): UiText {
        logger.w(this) { message.key }
        return userMessage(message)
    }
}
