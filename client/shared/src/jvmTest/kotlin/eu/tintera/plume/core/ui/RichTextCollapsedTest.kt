package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Sbalená zpráva, jejíž citace nebo hledané slovo leží až za ořezem na `maxLines`. Odstavce za
 * ořezem nejsou rozvržené a dotaz na jejich řádek shodil aplikaci při kreslení.
 */
@OptIn(ExperimentalTestApi::class)
class RichTextCollapsedTest {

    private val before = (1..10).joinToString("\n") { "Řádek $it" } + "\n"
    private val quoted = (1..5).joinToString("\n") { "Citace $it" }
    private val text = "$before$quoted\nKonec zprávy"
    private val quote = MessageEntity(before.length, quoted.length, MessageEntityType.Quote(expandable = false))

    /** Vykreslí text sbalený na [maxLines] a řekne, jestli je v něm vidět [MARK]. */
    private fun marked(
        maxLines: Int,
        quoteBackground: Color = Color.Unspecified,
        highlights: TextHighlights = TextHighlights.None,
    ): Boolean {
        var found = false
        runComposeUiTest {
            setContent {
                MaterialTheme {
                    Box(Modifier.width(300.dp)) {
                        RichText(
                            text = text,
                            entities = listOf(quote),
                            style = MaterialTheme.typography.bodyLarge,
                            quote = QuoteBlockStyle(background = quoteBackground),
                            highlights = highlights,
                            maxLines = maxLines,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
            val image = onRoot().captureToImage()
            val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
            found = pixels.any { Color(it) == MARK }
        }
        return found
    }

    @Test
    fun citaceZaOrezemSeNekresli() {
        // Ořez přesně na konci odstavce před citací (pád z Crashlytics) i uprostřed něj.
        assertTrue((3..10).none { marked(it, quoteBackground = MARK) })
    }

    @Test
    fun citacePresOrezSeKresliPoOrez() {
        assertTrue(marked(maxLines = 13, quoteBackground = MARK))
        assertTrue(marked(maxLines = Int.MAX_VALUE, quoteBackground = MARK))
    }

    @Test
    fun hledaneSlovoZaOrezemSeNekresli() {
        val start = text.indexOf("Konec")
        val highlights = TextHighlights(ranges = listOf(start until start + 5), background = MARK)
        assertTrue(!marked(maxLines = 5, highlights = highlights))
        assertTrue(marked(maxLines = Int.MAX_VALUE, highlights = highlights))
    }

    private companion object {
        val MARK = Color.Magenta
    }
}
