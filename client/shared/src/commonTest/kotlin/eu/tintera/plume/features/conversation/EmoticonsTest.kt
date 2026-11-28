package eu.tintera.plume.features.conversation

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.TextFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmoticonsTest {

    private val noCode: (Int, Int) -> Boolean = { _, _ -> false }

    /** Pole, jak ho vidí uživatel: napíše [typed] znak po znaku a pole po každém použije úpravu. */
    private class Field(private val replacer: EmoticonReplacer = EmoticonReplacer()) {
        var text = ""
        var cursor = 0

        fun type(typed: String) = typed.forEach { char ->
            apply(text.substring(0, cursor) + char + text.substring(cursor), cursor + 1)
        }

        fun backspace() = apply(text.removeRange(cursor - 1, cursor), cursor - 1)

        private fun apply(after: String, afterCursor: Int) {
            val edit = replacer.onInput(text, after, afterCursor) { _, _ -> false }
            if (edit == null) {
                text = after
                cursor = afterCursor
            } else {
                text = after.replaceRange(edit.start, edit.end, edit.text)
                cursor = edit.cursor
            }
        }
    }

    @Test
    fun smajlikSeNahradiPoMezere() {
        val field = Field()
        field.type("Ahoj :) ")
        assertEquals("Ahoj 🙂 ", field.text)
        assertEquals(field.text.length, field.cursor)
    }

    @Test
    fun bezOddelovaceZustavaText() {
        val field = Field()
        field.type("Ahoj :)")
        assertEquals("Ahoj :)", field.text)
    }

    @Test
    fun interpunkceANovyRadekJsouOddelovace() {
        Field().apply { type(":D,") }.also { assertEquals("😃,", it.text) }
        Field().apply { type("<3\n") }.also { assertEquals("❤️\n", it.text) }
    }

    @Test
    fun delsiSmajlikSeNahradiCely() {
        val field = Field()
        field.type(":-) ")
        assertEquals("🙂 ", field.text)
    }

    @Test
    fun smajlikPrilepenyKeSlovuNe() {
        val field = Field()
        field.type("Ahoj:) ")
        assertEquals("Ahoj:) ", field.text)
    }

    @Test
    fun adresaNeniSmajlik() {
        val field = Field()
        field.type("https://plume.example ")
        assertEquals("https://plume.example ", field.text)
    }

    @Test
    fun dvojitaZavorkaZustava() {
        val field = Field()
        field.type("(díky :)) ")
        assertEquals("(díky :)) ", field.text)
    }

    @Test
    fun backspaceHnedPoNahrazeniVratiText() {
        val field = Field()
        field.type("Ahoj :P ")
        field.backspace()
        assertEquals("Ahoj :P", field.text)
        assertEquals(7, field.cursor)
    }

    @Test
    fun vracenySmajlikMezeraZnovuNenahradi() {
        val field = Field()
        field.type("Ahoj :P ")
        field.backspace()
        field.type(" a dál :) ")
        assertEquals("Ahoj :P a dál 🙂 ", field.text)
    }

    @Test
    fun backspacePozdejiMazeObycejne() {
        val field = Field()
        field.type(":) a")
        field.backspace()
        field.backspace()
        assertEquals("🙂", field.text)
    }

    @Test
    fun pohybKurzoruZrusiVraceni() {
        val replacer = EmoticonReplacer()
        val edit = replacer.onInput(":)", ":) ", 3, noCode)!!
        val replaced = ":) ".replaceRange(edit.start, edit.end, edit.text)
        // Kurzor odjel na začátek a zpátky: backspace pak maže jen mezeru.
        assertNull(replacer.onInput(replaced, replaced, 0, noCode))
        assertNull(replacer.onInput(replaced, replaced, replaced.length, noCode))
        assertNull(replacer.onInput(replaced, replaced.dropLast(1), replaced.length - 1, noCode))
    }

    @Test
    fun uzavreniSkladaniSlovaVraceniNezrusi() {
        val replacer = EmoticonReplacer()
        val edit = replacer.onInput(":)", ":) ", 3, noCode)!!
        val replaced = ":) ".replaceRange(edit.start, edit.end, edit.text)
        // Klávesnice po mezeře jen uzavře skládání: text i kurzor stejné.
        assertNull(replacer.onInput(replaced, replaced, replaced.length, noCode))
        assertEquals(":)", replacer.onInput(replaced, replaced.dropLast(1), replaced.length - 1, noCode)?.text)
    }

    @Test
    fun vKoduSeNenahrazuje() {
        val replacer = EmoticonReplacer()
        assertNull(replacer.onInput("x :)", "x :) ", 5) { start, end -> start < 4 && end > 2 })
    }

    @Test
    fun meziObracenymiApostrofySeNenahrazuje() {
        val field = Field()
        field.type("`a :) ")
        assertEquals("`a :) ", field.text)
    }

    @Test
    fun vlozenyTextSeNenahrazuje() {
        val replacer = EmoticonReplacer()
        assertNull(replacer.onInput("", ":) ", 3, noCode))
    }

    @Test
    fun smajlikNaKonciPriOdeslani() {
        val replacer = EmoticonReplacer()
        assertEquals(EmoticonEdit(5, 7, "😉", 7), replacer.atEnd("díky ;)", noCode))
        assertNull(replacer.atEnd("díky", noCode))
        assertNull(replacer.atEnd("díky:)", noCode))
    }

    @Test
    fun vracenySmajlikSeNeodesleJakoEmoji() {
        val replacer = EmoticonReplacer()
        val edit = replacer.onInput(":P", ":P ", 3, noCode)!!
        val replaced = ":P ".replaceRange(edit.start, edit.end, edit.text)
        val undo = replacer.onInput(replaced, replaced.dropLast(1), replaced.length - 1, noCode)!!
        val restored = replaced.dropLast(1).replaceRange(undo.start, undo.end, undo.text)
        assertEquals(":P", restored)
        assertNull(replacer.atEnd(restored, noCode))
    }

    @Test
    fun konceptOdesleSmajlikNaKonciJakoEmojiAFormatSePosune() {
        val draft = ComposerDraft(
            value = TextFieldValue("Ahoj :)", TextRange(7)),
            formats = listOf(FormatSpan(TextFormat.Bold, 0, 4)),
        )
        assertEquals("Ahoj 🙂", draft.sending.text)
        assertEquals(listOf(FormatSpan(TextFormat.Bold, 0, 4)), draft.sending.formats)
        // Koncept zůstává, jak je napsaný.
        assertEquals("Ahoj :)", draft.composed.text)
    }

    @Test
    fun vypnuteNahrazovaniNicNemeni() {
        val draft = ComposerDraft(value = TextFieldValue("Ahoj :)", TextRange(7)))
        draft.replaceEmoticons = false
        assertEquals("Ahoj :)", draft.sending.text)
        assertNull(draft.emoticonEdit("Ahoj :)", "Ahoj :) ", 8))
    }

    @Test
    fun smajlikVKoduSeNeodesleJakoEmoji() {
        val draft = ComposerDraft(
            value = TextFieldValue("a :)", TextRange(4)),
            formats = listOf(FormatSpan(TextFormat.Code, 2, 4)),
        )
        assertEquals("a :)", draft.sending.text)
    }
}
