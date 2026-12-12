package eu.tintera.plume.core.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.tintera.plume.video.SystemControl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Které video na iPhonu má Now Playing (zamčená obrazovka, Ovládací centrum, sluchátka): nejvýš
 * jedno, to na vybrané stránce prohlížeče ([VideoSystemControls]). Povely ze systému i hlášení
 * do `MPNowPlayingInfoCenter` obstarává `NowPlayingControls` — centrum povelů je v procesu
 * jedno, takže hudba a video nemohou mít každé svoje. Dokud je tu video, patří Now Playing jemu;
 * po odhlášení se vrátí hudbě.
 */
internal object VideoNowPlaying {
    class Entry(val player: VideoPlayer, val title: String, val onControl: (SystemControl) -> Unit) {
        /** Aplikace je vidět; jinak se video ze systému pustit nedá (stránka ho na pozadí pozastavuje). */
        val foreground = MutableStateFlow(true)
    }

    private val mutableCurrent = MutableStateFlow<Entry?>(null)
    val current: StateFlow<Entry?> = mutableCurrent.asStateFlow()

    fun show(entry: Entry) {
        mutableCurrent.value = entry
    }

    /** Odhlásí [entry]; novější přihlášení (další stránka) nechá být. */
    fun clear(entry: Entry) {
        mutableCurrent.compareAndSet(entry, null)
    }
}

/**
 * Přihlásí video do [VideoNowPlaying], dokud je composable v kompozici. „Na pozadí" = stránka
 * není aspoň `STARTED`, stejně jako na Androidu.
 */
@Composable
internal actual fun VideoSystemControls(player: VideoPlayer, title: String, onControl: (SystemControl) -> Unit) {
    val control by rememberUpdatedState(onControl)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, title, lifecycle) {
        val entry = VideoNowPlaying.Entry(player, title) { control(it) }
        val observer = LifecycleEventObserver { _, _ ->
            entry.foreground.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        VideoNowPlaying.show(entry)
        onDispose {
            lifecycle.removeObserver(observer)
            VideoNowPlaying.clear(entry)
        }
    }
}
