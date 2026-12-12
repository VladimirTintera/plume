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
    caption: String,
    skip: VideoSkip?,
) {
    PauseInBackground(session, inPip, resume = current)
    val currentSkip by rememberUpdatedState(skip)
    if (session != null && current && leavesApp) PageSystemControls(player, session, caption) { currentSkip }
}

/**
 * Systémové ovládání ([VideoSystemControls]) pro video na vybrané stránce prohlížeče. Název
 * v notifikaci je první řádek popisku, bez popisku „Video". Další a Předchozí jdou na frontu
 * prohlížeče ([skip]) stejně jako tlačítka a klávesy: Předchozí v pozdější části videa začne
 * hrající od začátku.
 */
@Composable
internal fun PageSystemControls(player: VideoPlayer, session: VideoSession, caption: String, skip: () -> VideoSkip?) {
    val title = caption.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: stringResource(Res.string.media_video)
    VideoSystemControls(player, title) { control ->
        val restart = { session.dispatch(VideoAction.SeekTo(0)) }
        when (control) {
            SystemControl.Next -> skip()?.next()
            SystemControl.Previous -> skip()?.previous(session.progress.value.positionMs, restart) ?: restart()
        }
    }
}
