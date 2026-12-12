package eu.tintera.plume.core.video

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import co.touchlab.kermit.Logger
import eu.tintera.plume.video.ExoVideoEngine
import eu.tintera.plume.video.SystemControl

private val logger = Logger.withTag("VideoSystemControls")

/**
 * Přihlásí video do [VideoNowPlaying] a spustí [VideoPlaybackService]. Spouští se obyčejným
 * `startService` jako hudba (`MusicControls`): video na stránce se pouští s aplikací v popředí
 * a do popředí službu přepne Media3, až video hraje.
 *
 * „Na pozadí" = aktivita není aspoň `STARTED`. Obraz v obraze je `STARTED` (jen `PAUSED`),
 * takže v okénku jde video z notifikace pustit i pozastavit.
 */
@Composable
internal actual fun VideoSystemControls(player: VideoPlayer, title: String, onControl: (SystemControl) -> Unit) {
    val context = LocalContext.current.applicationContext
    val engine = player.videoEngine as? ExoVideoEngine ?: return
    val control by rememberUpdatedState(onControl)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(engine, title, lifecycle) {
        val entry = VideoNowPlaying.Entry(engine, title) { control(it) }
        val observer = LifecycleEventObserver { _, _ ->
            entry.foreground.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        VideoNowPlaying.show(entry)
        runCatching { context.startService(Intent(context, VideoPlaybackService::class.java)) }
            .onFailure { failure -> logger.w(failure) { "Službu pro ovládání videa nejde spustit." } }
        onDispose {
            lifecycle.removeObserver(observer)
            VideoNowPlaying.clear(entry)
        }
    }
}
