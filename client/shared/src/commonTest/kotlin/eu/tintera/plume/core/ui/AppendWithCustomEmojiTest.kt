package eu.tintera.plume.core.ui

import androidx.compose.ui.text.buildAnnotatedString
import eu.tintera.plume.ui.components.INLINE_CONTENT_TAG
import eu.tintera.plume.ui.components.customEmojiKey
import eu.tintera.plume.ui.components.customEmojiRanges
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Vlastní emoji v obyčejném `Text` (náhled v seznamu chatů, citace). Offsety entit platí pro
 * připojovaný text, ne pro celý řetězec — před náhledem konceptu stojí „Koncept: ".
 */
class AppendWithCustomEmojiTest {

    private val text = "Ahoj 😀"
    private val emoji = MessageEntity(5, 2, MessageEntityType.CustomEmoji(42L))

    @Test
    fun offsetySePosunouZaPrefix() {
        val prefix = "Koncept: "
        var ids = emptySet<Long>()
        val built = buildAnnotatedString {
            append(prefix)
            ids = appendWithCustomEmoji(text, listOf(emoji))
        }

        assertEquals(setOf(42L), ids)
        val annotation = built.getStringAnnotations(INLINE_CONTENT_TAG, 0, built.length).single()
        assertEquals(customEmojiKey(42L), annotation.item)
        assertEquals("😀", built.text.substring(annotation.start, annotation.end))
    }

    @Test
    fun spoilerSeVNahleduNedaPrecist() {
        val message = "Vrah je zahradník"
        val spoiler = MessageEntity(8, 9, MessageEntityType.Spoiler)
        val built = buildAnnotatedString {
            append("Jana: ")
            appendWithCustomEmoji(message, listOf(spoiler))
        }

        assertEquals("Jana: Vrah je ▒▒▒▒▒▒▒▒▒", built.text)
    }

    @Test
    fun emojiVeSpoileruZustaneZakryte() {
        val spoiler = MessageEntity(0, text.length, MessageEntityType.Spoiler)
        var ids = emptySet<Long>()
        val built = buildAnnotatedString { ids = appendWithCustomEmoji(text, listOf(spoiler, emoji)) }

        assertEquals(emptySet(), ids)
        assertEquals(emptyList(), built.getStringAnnotations(INLINE_CONTENT_TAG, 0, built.length))
        assertEquals("▒▒▒▒ ▒▒", built.text)
    }
}
