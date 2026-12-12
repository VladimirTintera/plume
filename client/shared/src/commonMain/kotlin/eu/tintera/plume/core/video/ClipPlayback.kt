package eu.tintera.plume.core.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import eu.tintera.plume.video.ClipSession
import eu.tintera.plume.video.ClipState

/**
 * [ClipSession] nad přehrávačem [player], žije s kompozicí: kolečko se zvukem a náhled nahrávky,
 * video a hudba příběhu, náhled úseku hudby. Pravidla (průběh, konec a chyba jednou, pauza,
 * ztlumení, úsek) jsou v `:client:video`; tady jen to, že session skončí s kompozicí a [onEnded]
 * dostane vždy nejnovější lambdu.
 */
@Composable
internal fun rememberClipSession(
    player: VideoPlayer,
    knownDurationMs: Long = 0,
    onEnded: (ClipState) -> Unit = {},
): ClipSession {
    val scope = rememberCoroutineScope()
    val ended by rememberUpdatedState(onEnded)
    val clip = remember(player) { ClipSession(player.videoEngine, scope, knownDurationMs) { ended(it) } }
    DisposableEffect(clip) { onDispose { clip.close() } }
    return clip
}
