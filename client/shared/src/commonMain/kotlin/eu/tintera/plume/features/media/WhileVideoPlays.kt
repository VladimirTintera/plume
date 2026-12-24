package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.ui.KeepScreenOn
import eu.tintera.plume.ui.components.WatchingVideo
import org.koin.compose.koinInject

/**
 * Co platí, dokud vybraná stránka hraje video: displej nezhasne (ani v okénku obrazu v obraze)
 * a v prohlížeči ([viewer]) nejsme pro ostatní online. Náhled vlastní přílohy před odesláním
 * online nechává — uživatel zrovna píše.
 *
 * Okénko na desktopu online taky nechává: prohlížeč se zavře a pod okénkem se dá psát dál.
 */
@Composable
internal fun WhileVideoPlays(viewer: Boolean) {
    KeepScreenOn()
    if (viewer) WatchingVideo(koinInject())
}
