package eu.tintera.plume.core.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Obrys pro ořez tvarem s různými rohy na desktopu ([roundRectClipPath]). V `runComposeUiTest`,
 * protože `Path` v Compose 1.13 potřebuje zaregistrovaný grafický backend.
 */
@OptIn(ExperimentalTestApi::class)
class RoundRectClipPathTest {

    /** Řádek na začátku bloku: nahoře 20, dole 4 (jako první chat ve skupině). */
    private val firstRow = RoundRect(
        left = 0f,
        top = 0f,
        right = 300f,
        bottom = 72f,
        topLeftCornerRadius = CornerRadius(20f),
        topRightCornerRadius = CornerRadius(20f),
        bottomRightCornerRadius = CornerRadius(4f),
        bottomLeftCornerRadius = CornerRadius(4f),
    )

    @Test
    fun stejneRohyNechavaVrstve() = runComposeUiTest {
        assertNull(roundRectClipPath(Outline.Rounded(RoundRect(Rect(0f, 0f, 300f, 72f), CornerRadius(20f)))))
    }

    @Test
    fun ruzneRohyOrezavaPoObrysu() = runComposeUiTest {
        val path = assertNotNull(roundRectClipPath(Outline.Rounded(firstRow)))
        assertEquals(Rect(0f, 0f, 300f, 72f), path.getBounds())
        val hit = path.asSkiaPath()
        // To je celý smysl: cestu z `addRoundRect` Skia pozná jako zaoblený obdélník a vrstva
        // v okně ji pak neořízne. Z oblouků zaoblený obdélník nepozná.
        assertNull(hit.isRRect)
        // Velký roh nahoře je venku, malý dole jen v posledním pixelu.
        assertFalse(hit.contains(2f, 2f), "levý horní roh")
        assertFalse(hit.contains(298f, 2f), "pravý horní roh")
        assertTrue(hit.contains(3f, 69f), "dole kousek od rohu už uvnitř")
        assertFalse(hit.contains(0.3f, 71.7f), "levý dolní roh")
        assertTrue(hit.contains(150f, 36f), "střed")
        assertTrue(hit.contains(20f, 1f), "horní hrana za obloukem")
        // `setOutline` se ptá dvakrát po sobě; cesta se nestaví podruhé.
        assertSame(path, roundRectClipPath(Outline.Rounded(firstRow)))
    }

    @Test
    fun prilisVelkeRohyZmensi() = runComposeUiTest {
        // 60 + 60 na výšku 72: Skia rohy zmenší, oblouky přes sebe by obrys zkroutily.
        val tall = RoundRect(
            left = 0f,
            top = 0f,
            right = 300f,
            bottom = 72f,
            topLeftCornerRadius = CornerRadius(60f),
            topRightCornerRadius = CornerRadius(4f),
            bottomRightCornerRadius = CornerRadius(4f),
            bottomLeftCornerRadius = CornerRadius(60f),
        )
        val path = arcRoundRectPath(tall)
        assertEquals(Rect(0f, 0f, 300f, 72f), path.getBounds())
        val hit = path.asSkiaPath()
        assertTrue(hit.contains(36f, 36f), "střed levé strany po zmenšení rohů")
        assertFalse(hit.contains(1f, 1f))
    }
}
