package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ComposedText
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.TextFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SendFlightBareGuessTest {

    @Test
    fun pocitaEmojiAMezery() {
        assertEquals(1, catalogEmojiCount("🙂"))
        assertEquals(2, catalogEmojiCount("👍 👍"))
        assertEquals(3, catalogEmojiCount("😀😃😄"))
        assertEquals(0, catalogEmojiCount("👍 ok"))
        assertEquals(0, catalogEmojiCount("123"))
    }

    @Test
    fun spojeneEmojiJeJedno() {
        assertEquals(1, catalogEmojiCount("👨‍👩‍👧‍👦"), "rodina se spojkami")
        assertEquals(1, catalogEmojiCount("❤️"), "s výběrem varianty")
        assertEquals(1, catalogEmojiCount("❤"), "bez výběru varianty")
        assertEquals(1, catalogEmojiCount("👍🏽"), "s odstínem pleti")
        assertEquals(1, catalogEmojiCount("🇨🇿"), "vlajka")
    }

    @Test
    fun velkeEmojiJenBezCitaceAFormatovani() {
        val emoji = ComposedText("🙂")
        assertTrue(emoji.looksLikeLargeEmoji(replyTo = null, threadRootId = null))
        assertFalse(emoji.looksLikeLargeEmoji(replyTo = 5, threadRootId = null), "citace si vynutí bublinu")
        assertTrue(emoji.looksLikeLargeEmoji(replyTo = 5, threadRootId = 5), "kořen vlákna se necituje")
        assertFalse(ComposedText("🙂🙂🙂🙂").looksLikeLargeEmoji(null, null), "čtyři už jdou v bublině")
        assertFalse(ComposedText("ahoj").looksLikeLargeEmoji(null, null))
        val bold = ComposedText("🙂", listOf(FormatSpan(TextFormat.Bold, 0, 2)))
        assertFalse(bold.looksLikeLargeEmoji(null, null), "formátování dělá z emoji text")
        val custom = ComposedText("🙂", listOf(FormatSpan(TextFormat.CustomEmoji, 0, 2, customEmojiId = 1)))
        assertTrue(custom.looksLikeLargeEmoji(null, null))
    }
}
