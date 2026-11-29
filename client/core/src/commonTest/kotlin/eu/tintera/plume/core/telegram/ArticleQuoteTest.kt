package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.PageBlock
import dev.g000sha256.tdl.dto.PageBlockParagraph
import dev.g000sha256.tdl.dto.PageBlockTitle
import dev.g000sha256.tdl.dto.RichText
import dev.g000sha256.tdl.dto.RichTextBold
import dev.g000sha256.tdl.dto.RichTextCustomEmoji
import dev.g000sha256.tdl.dto.RichTextPlain
import dev.g000sha256.tdl.dto.RichTextUrl
import dev.g000sha256.tdl.dto.RichTexts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArticleQuoteTest {

    private val labels = RichMediaLabels(
        photo = "Fotka",
        video = "Video",
        gif = "GIF",
        audio = "Audio",
        voice = "Hlasovka",
        file = "Soubor",
    )

    private fun plain(text: String) = RichTextPlain(text = text)

    /** Strom kusu jako čitelný řetězec: `b(…)` tučně, `[…]` skupina, `e(…)` vlastní emoji. */
    private fun RichText.dump(): String = when (this) {
        is RichTextPlain -> text
        is RichTextBold -> "b(${text.dump()})"
        is RichTexts -> texts.joinToString(",", "[", "]") { it.dump() }
        is RichTextCustomEmoji -> "e($alternativeText)"
        else -> "?"
    }

    private fun quote(blocks: Array<PageBlock>, text: String, position: Int = 0) =
        blocks.toRichQuoteSource(labels).let { (rendered, spans) -> articleQuoteInput(rendered, spans, ReplyQuote(text, position)) }

    private val article: Array<PageBlock> = arrayOf(
        PageBlockTitle(title = plain("Nadpis")),
        PageBlockParagraph(text = RichTexts(texts = arrayOf(plain("Ahoj "), RichTextBold(text = plain("světe")), plain(" tady")))),
        PageBlockParagraph(text = plain("Druhý odstavec")),
    )

    @Test
    fun uryvekPresDvaOdstavceJsouDvaKusySFormatovanim() {
        val input = quote(article, "světe tady\nDruhý", position = 12)!!
        assertEquals(listOf("[b(světe), tady]", "Druhý"), input.richTexts.map { it.dump() })
        // „Nadpis" + konec řádku + „Ahoj " — pozice v textech článku spojených koncem řádku.
        assertEquals(12, input.position)
        assertEquals("světe tady\nDruhý", input.text.text)
    }

    /** Prostřední odstavec citace je celý, krajní useknuté. */
    @Test
    fun prostredniTextJeCely() {
        val input = quote(article, "dpis\nAhoj světe tady\nDru")!!
        assertEquals(listOf("dpis", "[Ahoj ,b(světe), tady]", "Dru"), input.richTexts.map { it.dump() })
        assertEquals(2, input.position)
    }

    /** Odkaz v citaci zůstat nesmí, jen jeho text; vlastní emoji se cituje celé. */
    @Test
    fun odkazOdpadneAEmojiZustaneCele() {
        val blocks: Array<PageBlock> = arrayOf(
            PageBlockParagraph(
                text = RichTexts(
                    texts = arrayOf(
                        RichTextUrl(text = plain("web"), url = "https://example.com", isCached = false),
                        RichTextCustomEmoji(customEmojiId = 1, alternativeText = "😀"),
                    ),
                ),
            ),
        )
        // Výběr zasáhne jen první půlku emoji (UTF-16), cituje se celé.
        val input = quote(blocks, "eb\uD83D")!!
        assertEquals(listOf("[eb,e(😀)]"), input.richTexts.map { it.dump() })
    }

    @Test
    fun uryvekKteryVClankuNeniVratiNull() {
        assertNull(quote(article, "tohle tam není"))
    }
}
