package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Výchozí úprava textu chatu ([CompositionDefaults]) a její použití ([composeWith]). */
class CompositionDefaultsTest {

    /** Zapisuje, co se volalo; oprava připíše „!", přepis „+styl/jazyk/emoji". */
    private class RecordingAiText : AiTextRepository {
        val calls = mutableListOf<String>()
        override val styles: StateFlow<List<TextStyleOption>> = MutableStateFlow(emptyList())
        override suspend fun fix(text: ComposedText): Result<FixedDraft> {
            calls += "fix(${text.text})"
            return Result.success(FixedDraft(ComposedText(text.text + "!"), DraftDiff(text.text, emptyList())))
        }
        override suspend fun fixTranscript(text: String): Result<String> = Result.success(text)
        override suspend fun compose(text: ComposedText, styleName: String, translateTo: String, addEmojis: Boolean): Result<ComposedText> {
            calls += "compose(${text.text}, $styleName, $translateTo, $addEmojis)"
            return Result.success(ComposedText(text.text + "+"))
        }
    }

    @Test
    fun prazdnaUpravaNicNedela() {
        assertTrue(CompositionDefaults().isEmpty)
        assertFalse(CompositionDefaults(fixText = true).isEmpty)
        assertFalse(CompositionDefaults(fixText = true).composes)
        assertTrue(CompositionDefaults(addEmojis = true).composes)
    }

    @Test
    fun opravaJdePrvniAPrekladDostaneOpravenyText() = runTest {
        val ai = RecordingAiText()
        val result = ai.composeWith(ComposedText("ahoj"), CompositionDefaults(translateTo = "en", styleName = "Formal", fixText = true))
        assertEquals(listOf("fix(ahoj)", "compose(ahoj!, Formal, en, false)"), ai.calls)
        assertEquals("ahoj!+", result.getOrNull()?.text)
    }

    @Test
    fun jenOpravaNevolaPrepis() = runTest {
        val ai = RecordingAiText()
        val result = ai.composeWith(ComposedText("ahoj"), CompositionDefaults(fixText = true))
        assertEquals(listOf("fix(ahoj)"), ai.calls)
        assertEquals("ahoj!", result.getOrNull()?.text)
    }

    @Test
    fun bezOpravyJenJedenPrepis() = runTest {
        val ai = RecordingAiText()
        ai.composeWith(ComposedText("ahoj"), CompositionDefaults(addEmojis = true))
        assertEquals(listOf("compose(ahoj, , , true)"), ai.calls)
    }
}
