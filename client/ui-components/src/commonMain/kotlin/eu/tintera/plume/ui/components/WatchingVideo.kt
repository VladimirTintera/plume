package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import eu.tintera.plume.core.connectivity.VideoWatching

/**
 * Dokud je tohle v kompozici, uživatel se dívá na video a pro ostatní není online
 * ([VideoWatching]). Skládá ho přehrávač telefonu i televize, jen když video hraje a je to
 * hlavní věc na obrazovce — ne u zmenšeného okna, pod kterým se dá číst a psát.
 */
@Composable
fun WatchingVideo(watching: VideoWatching) {
    DisposableEffect(watching) {
        watching.begin()
        onDispose { watching.end() }
    }
}
