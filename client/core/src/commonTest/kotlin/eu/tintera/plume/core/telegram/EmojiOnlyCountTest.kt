package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Velká emoji podle `getTextEmojiRanges`: síto před dotazem ([mayBeOnlyEmoji]) a počet ([emojiOnlyCount]). */
class EmojiOnlyCountTest {

    @Test
    fun emojiAMezerySePocitaji() {
        // „👍 👍": každé emoji jsou dvě jednotky UTF-16, mezi nimi mezera.
        assertEquals(2, emojiOnlyCount("👍 👍", listOf(0 to 2, 3 to 2)))
        assertEquals(1, emojiOnlyCount(" 👍 ", listOf(1 to 2)))
        // Rodina je jedno emoji, i když má víc kódových bodů — rozsah od TDLib je jeden.
        assertEquals(1, emojiOnlyCount("👨‍👩‍👧", listOf(0 to 8)))
    }

    @Test
    fun cokoliMimoEmojiZnamenaNulu() {
        assertEquals(0, emojiOnlyCount("👍!", listOf(0 to 2)))
        assertEquals(0, emojiOnlyCount("1👍", listOf(1 to 2)))
        assertEquals(0, emojiOnlyCount("👍", emptyList()))
        // Rozsah mimo text nebo překrývající se rozsahy jsou nesmysl — radši bublina.
        assertEquals(0, emojiOnlyCount("👍", listOf(0 to 5)))
        assertEquals(0, emojiOnlyCount("👍👍", listOf(0 to 3, 2 to 2)))
    }

    @Test
    fun sitoPustiJenKratkyTextBezPismen() {
        assertTrue(mayBeOnlyEmoji("👍 1️⃣", emptyList()))
        assertFalse(mayBeOnlyEmoji("ok 👍", emptyList()))
        assertFalse(mayBeOnlyEmoji("   ", emptyList()))
        assertFalse(mayBeOnlyEmoji("👍".repeat(40), emptyList()))
        // Vlastní emoji text nese jako entitu — ta nevadí, jiné formátování ano.
        assertTrue(mayBeOnlyEmoji("👍", listOf(MessageEntity(0, 2, MessageEntityType.CustomEmoji(5)))))
        assertFalse(mayBeOnlyEmoji("👍", listOf(MessageEntity(0, 2, MessageEntityType.Bold))))
    }
}
