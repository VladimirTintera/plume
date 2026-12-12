package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import eu.tintera.plume.core.video.VideoPlayer
import eu.tintera.plume.core.video.VideoSystemControls
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_video
import eu.tintera.plume.video.SystemControl
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.ui.model.meaningfulFileName
import eu.tintera.plume.video.VideoSession
import org.jetbrains.compose.resources.stringResource

/**
 * Co se s videem stránky děje mimo aplikaci: na pozadí se pozastaví ([PauseInBackground])
 * a vybrané načtené video ([current]) má systémové ovládání ([PageSystemControls]) — jen to,
 * které smí z aplikace ven ([leavesApp], stejné pravidlo jako obraz v obraze: mizející médium
 * ne). [skip] je fronta prohlížeče, `null` = bez ní.
 */
@Composable
internal fun PageOutsideApp(
    player: VideoPlayer,
    session: VideoSession?,
    inPip: Boolean,
    current: Boolean,
    leavesApp: Boolean,
    media: VideoPageMedia,
    caption: String,
    skip: VideoSkip?,
) {
    PauseInBackground(session, inPip, resume = current)
    val currentSkip by rememberUpdatedState(skip)
    if (session != null && current && leavesApp) PageSystemControls(player, session, title(caption, media)) { currentSkip }
}

/**
 * Název videa v notifikaci: první řádek popisku, bez popisku jméno souboru od odesílatele
 * (u souboru z disku jeho jméno) jako na televizi — jen když o videu něco říká
 * ([meaningfulFileName]: bez přípony, ne `VID_20261129_183512`) — a jinak „Video".
 */
@Composable
private fun title(caption: String, media: VideoPageMedia): String {
    val fileName = when (media) {
        is VideoPageMedia.Message -> media.video.fileName
        is VideoPageMedia.File -> media.path.substringAfterLast('/').substringAfterLast('\\')
    }
    return caption.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        ?: meaningfulFileName(fileName)
        ?: stringResource(Res.string.media_video)
}

/**
 * Systémové ovládání ([VideoSystemControls]) pro video na vybrané stránce prohlížeče. Další
 * a Předchozí jdou na frontu prohlížeče ([skip]) stejně jako tlačítka a klávesy: Předchozí
 * v pozdější části videa začne hrající od začátku.
 */
@Composable
private fun PageSystemControls(player: VideoPlayer, session: VideoSession, title: String, skip: () -> VideoSkip?) {
    VideoSystemControls(player, title) { control ->
        val restart = { session.dispatch(VideoAction.SeekTo(0)) }
        when (control) {
            SystemControl.Next -> skip()?.next()
            SystemControl.Previous -> skip()?.previous(session.progress.value.positionMs, restart) ?: restart()
        }
    }
}
