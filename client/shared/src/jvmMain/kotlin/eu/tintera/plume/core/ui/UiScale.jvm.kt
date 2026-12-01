package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import eu.tintera.plume.core.settings.AppSettings
import org.koin.compose.koinInject

actual val supportsUiScale: Boolean = true

/**
 * Měřítko rozhraní okna jako násobek (1 = hustota od systému). Čte ho, kdo převádí mezi dp
 * okna a logickými body AWT — dnes jen vlastní titulek (`DesktopTitleBar`).
 */
val LocalUiScale = staticCompositionLocalOf { 1f }

/**
 * Obsah okna v měřítku z nastavení (`AppSettings.uiScale`): hustota okna vynásobená měřítkem,
 * takže se zmenší nebo zvětší všechno včetně písma, jako přiblížení v prohlížeči.
 *
 * - **Obaluje celý obsah okna, i vlastní titulek** — výška titulku se musí převést zpátky do
 *   bodů AWT, jinak by semafory a tlačítka Windows neseděly v řádku s hlavičkou.
 * - **Jen hlavní okno a okna s chatem.** Okénko příchozího hovoru a obraz v obraze mají pevný
 *   rozměr okna v bodech a obsah by z něj při větším měřítku vytekl.
 * - **`fontScale` zůstává**: sp se přepočítávají přes hustotu, takže písmo jde s měřítkem samo.
 * - **Velikost okna v dp se přepočítá taky** ([LocalWindowInfo]). `currentWindowAdaptiveInfoV2`
 *   bere `containerDpSize`, a tu okno počítá z VLASTNÍ hustoty, ne z [LocalDensity]: při 150 %
 *   by třída okna hlásila místo na dva panely, které obsah v dp nemá.
 */
@Composable
fun UiScaled(content: @Composable () -> Unit) {
    val percent by koinInject<AppSettings>().uiScale.collectAsState()
    UiScaled(percent, content)
}

/** [UiScaled] s měřítkem [percent] v procentech, bez nastavení (testy). */
@Composable
internal fun UiScaled(percent: Int, content: @Composable () -> Unit) {
    val scale = percent / PERCENT
    val base = LocalDensity.current
    val scaled = remember(base, scale) { Density(base.density * scale, base.fontScale) }
    val window = LocalWindowInfo.current
    val scaledWindow = remember(window, scaled) { ScaledWindowInfo(window, scaled) }
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalWindowInfo provides scaledWindow,
        LocalUiScale provides scale,
        content = content,
    )
}

/** Okno s velikostí v dp podle přeškálované hustoty; pixely i ostatní údaje jsou z okna. */
private class ScaledWindowInfo(private val base: WindowInfo, private val density: Density) : WindowInfo by base {
    override val containerDpSize: DpSize
        get() {
            // Čte stav okna, takže se třída okna při změně velikosti přepočítá jako dřív.
            val size = base.containerSize
            return with(density) { Size(size.width.toFloat(), size.height.toFloat()).toDpSize() }
        }
}

private const val PERCENT = 100f
