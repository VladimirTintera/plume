package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Měřítko rozhraní: dp obsahu se přepočítají na pixely v měřítku a velikost okna v dp, ze které
 * se počítá třída okna (jeden / dva panely), s nimi.
 */
@OptIn(ExperimentalTestApi::class)
class UiScaleTest {

    @Test
    fun dpAVelikostOknaJdouSMeritkem() = runComposeUiTest {
        var windowPx = 0
        var windowDp = DpSize.Zero
        var scale = 0f
        setContent {
            UiScaled(percent = 80) {
                val info = LocalWindowInfo.current
                windowPx = info.containerSize.width
                windowDp = info.containerDpSize
                scale = LocalUiScale.current
                Box(Modifier.size(100.dp).testTag("box"))
            }
        }
        waitForIdle()

        assertEquals(0.8f, scale)
        // 100 dp v měřítku 0,8 = 80 dp hustoty okna; strom sémantiky měří v dp okna (testu).
        val box = onNodeWithTag("box").fetchSemanticsNode().size.width
        val windowDensity = density.density
        assertEquals((100 * 0.8f * windowDensity).toInt(), box)
        // Okno v dp obsahu je o čtvrtinu širší než v dp okna.
        assertTrue(windowPx > 0, "okno testu nemá rozměr")
        val expected = windowPx / (windowDensity * 0.8f)
        assertTrue(abs(windowDp.width.value - expected) < 0.5f, "okno ${windowDp.width}, čekáno $expected")
    }

    @Test
    fun stoProcentNechaHustotuOkna() = runComposeUiTest {
        var inner: Density? = null
        var outer: Density? = null
        setContent {
            outer = LocalDensity.current
            UiScaled(percent = 100) { inner = LocalDensity.current }
        }
        waitForIdle()
        assertEquals(outer?.density, inner?.density)
        assertEquals(outer?.fontScale, inner?.fontScale)
    }
}
