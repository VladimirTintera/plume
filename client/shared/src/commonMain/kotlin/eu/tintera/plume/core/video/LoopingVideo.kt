package eu.tintera.plume.core.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import eu.tintera.plume.video.LoopSession

/**
 * Video dokola, tiše a bez ovládání: GIF v bublině i v náhledu, tiché kolečko, ukázka mini
 * aplikace. Pravidla (tichý zvuk, rozběh po stažení, žádné nové načtení téhož souboru) drží
 * [LoopSession] v `:client:video`; tady jen přehrávač s kompozicí a obraz.
 *
 * [path] je `null`, dokud se soubor stahuje; náhled pod smyčkou si kreslí volající. Neaktivní
 * smyčka ([active] `false`: pozastavený GIF) stojí a obraz nekreslí, takže je vidět náhled.
 */
@Composable
internal fun LoopingVideo(path: String?, modifier: Modifier = Modifier, active: Boolean = true) {
    val player = rememberVideoPlayer()
    val loop = remember(player) { LoopSession(player.videoEngine) }
    LaunchedEffect(loop, path) { loop.show(path) }
    LaunchedEffect(loop, active) { loop.setActive(active) }
    if (active && path != null) VideoSurface(player, modifier)
}
