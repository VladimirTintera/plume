package eu.tintera.plume.features.media

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.video.VideoSource

/**
 * Co jde udělat s položkou prohlížeče — v liště nahoře, v nabídce ⋮ a v pruhu reakcí. Akce
 * dostane id zprávy; kterou položku se týká, dosadí prohlížeč podle stránky, na které stojí.
 */
internal data class ViewerItemActions(
    val onReact: (messageId: Long, emoji: String) -> Unit,
    /** Ze které zprávy video hraje, k pamatované pozici (Rozkoukaná videa); `null` = stránky nejsou zprávy chatu. */
    val positionSource: ((messageId: Long) -> VideoSource?)? = null,
    /** `null` = není kam odpovědět. */
    val onReply: ((messageId: Long) -> Unit)?,
    val onForward: (messageId: Long) -> Unit,
    /** `null` = stránky nejsou zprávy chatu, není kam skočit. */
    val onShowInChat: ((messageId: Long) -> Unit)?,
    /** Mřížka všech médií chatu v profilu; `null` = stránky nejsou média ze zpráv chatu. */
    val onShowAllMedia: (() -> Unit)?,
    val onDelete: (messageId: Long) -> Unit,
    val onSave: (messageId: Long) -> Unit,
    val onSaveAs: ((messageId: Long) -> Unit)?,
    val onShare: (messageId: Long) -> Unit,
    /** Do schránky; nabízí se jen u média, které jde zkopírovat ([canCopy]). */
    val onCopy: (messageId: Long) -> Unit,
    /** Zruší akci, která čeká na stažení originálu (ťuknutí na průběh místo tlačítka). */
    val onCancelTask: (messageId: Long) -> Unit,
    val canCopy: (ViewerItem) -> Boolean,
    /** „Samolepky na fotce" u stránky, která je má ([hasAttachedStickers]). */
    val onAttachedStickers: (messageId: Long) -> Unit,
    val hasAttachedStickers: (ViewerItem) -> Boolean,
    /** Samolepka z fotky; `null` = platforma ji neumí, nebo není kam ji otevřít. */
    val onMakeSticker: ((messageId: Long) -> Unit)?,
)

/** Správa profilových fotek v nabídce ⋮ (vlastní nastavit jako hlavní a smazat, cizí nahlásit). */
internal data class ProfilePhotoActions(
    val onSetMain: (photoId: Long) -> Unit,
    val onDelete: (photoId: Long) -> Unit,
    val onReport: (photoId: Long) -> Unit,
)

/** Text z fotky: rozpoznání z nabídky ⋮ a panel s rozpoznaným textem. */
internal data class PhotoTextActions(
    /** Text z fotky; `null` = platforma ho neumí. */
    val onRecognize: ((messageId: Long) -> Unit)?,
    val onToggleLine: (index: Int) -> Unit,
    val onClearSelection: () -> Unit,
    val onCopy: () -> Unit,
    val onClose: () -> Unit,
)

/** Popis fotky modelem v telefonu: z nabídky ⋮ a panel s popisem. */
internal data class PhotoDescriptionActions(
    /** `null` = AI v zařízení vypnutá nebo model obraz nebere. */
    val onDescribe: ((messageId: Long) -> Unit)?,
    val onCopy: () -> Unit,
    val onClose: () -> Unit,
)

/** Co jde s reklamou nad videem (viz [ViewerVideoAds]). */
internal class VideoAdActions(
    val onPlaying: (messageId: Long?) -> Unit,
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
    val onReport: () -> Unit,
    val onHeld: (Boolean) -> Unit,
)
