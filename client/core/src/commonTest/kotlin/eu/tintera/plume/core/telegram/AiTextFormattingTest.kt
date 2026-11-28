package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.TextEntity
import dev.g000sha256.tdl.dto.TextEntityTypeBold
import dev.g000sha256.tdl.dto.TextEntityTypeHashtag
import dev.g000sha256.tdl.dto.TextEntityTypeTextUrl
import kotlin.test.Test
import kotlin.test.assertEquals

/** Koncept pro AI úpravy od serveru: formátování tam ([toFormattedText]) i zpátky ([toComposedText]). */
class AiTextFormattingTest {

    @Test
    fun formatovaniProjdeTamIZpatky() {
        val draft = ComposedText(
            "Ahoj, klikni sem",
            listOf(FormatSpan(TextFormat.Bold, 0, 4), FormatSpan(TextFormat.Link, 11, 16, url = "https://example.com")),
        )
        assertEquals(draft, draft.toFormattedText().toComposedText())
    }

    /** Server vrátí nový text s posunutými entitami; pole vezme jen to, co nese samo. */
    @Test
    fun vysledekOdServeruNeseJenFormatovaniPole() {
        val fromServer = FormattedText(
            text = "Ahoj! #pozdrav",
            entities = arrayOf(
                TextEntity(offset = 0, length = 4, type = TextEntityTypeBold()),
                // Hashtag dohledá server při odeslání znovu — pole ho nenese.
                TextEntity(offset = 6, length = 8, type = TextEntityTypeHashtag()),
            ),
        )
        assertEquals(ComposedText("Ahoj! #pozdrav", listOf(FormatSpan(TextFormat.Bold, 0, 4))), fromServer.toComposedText())
    }

    @Test
    fun odkazBezAdresyNaServerNejde() {
        val draft = ComposedText("sem", listOf(FormatSpan(TextFormat.Link, 0, 3)))
        assertEquals(0, draft.toFormattedText().entities.size)
        val withUrl = ComposedText("sem", listOf(FormatSpan(TextFormat.Link, 0, 3, url = "https://a.cz")))
        assertEquals(TextEntityTypeTextUrl(url = "https://a.cz"), withUrl.toFormattedText().entities.single().type)
    }
}
