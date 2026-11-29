package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputTextQuote
import dev.g000sha256.tdl.dto.RichText
import dev.g000sha256.tdl.dto.RichTextAnchorLink
import dev.g000sha256.tdl.dto.RichTextBankCardNumber
import dev.g000sha256.tdl.dto.RichTextBold
import dev.g000sha256.tdl.dto.RichTextBotCommand
import dev.g000sha256.tdl.dto.RichTextCashtag
import dev.g000sha256.tdl.dto.RichTextCustomEmoji
import dev.g000sha256.tdl.dto.RichTextDateTime
import dev.g000sha256.tdl.dto.RichTextDiff
import dev.g000sha256.tdl.dto.RichTextEmailAddress
import dev.g000sha256.tdl.dto.RichTextFixed
import dev.g000sha256.tdl.dto.RichTextHashtag
import dev.g000sha256.tdl.dto.RichTextItalic
import dev.g000sha256.tdl.dto.RichTextMarked
import dev.g000sha256.tdl.dto.RichTextMathematicalExpression
import dev.g000sha256.tdl.dto.RichTextMention
import dev.g000sha256.tdl.dto.RichTextMentionName
import dev.g000sha256.tdl.dto.RichTextPhoneNumber
import dev.g000sha256.tdl.dto.RichTextPlain
import dev.g000sha256.tdl.dto.RichTextReference
import dev.g000sha256.tdl.dto.RichTextReferenceLink
import dev.g000sha256.tdl.dto.RichTextSpoiler
import dev.g000sha256.tdl.dto.RichTextStrikethrough
import dev.g000sha256.tdl.dto.RichTextSubscript
import dev.g000sha256.tdl.dto.RichTextSuperscript
import dev.g000sha256.tdl.dto.RichTextTonAddress
import dev.g000sha256.tdl.dto.RichTextUnderline
import dev.g000sha256.tdl.dto.RichTextUrl
import dev.g000sha256.tdl.dto.RichTexts
import dev.g000sha256.tdl.dto.TextQuote

/**
 * Jeden citovatelný text článku (odstavec, nadpis, buňka tabulky, popisek média, podpis citace…)
 * a kde v textu článku, jak ho kreslí bublina ([toRichBody]), leží. Vyrábí ho TENTÝŽ průchod
 * jako text — rozsahy ze dvou průchodů by se rozešly při první změně jednoho z nich.
 */
internal class QuotableSpan(val start: Int, val end: Int, val text: RichText)

/**
 * Citace úryvku z článku (`MessageRichMessage`) pro TDLib.
 *
 * Bublina kreslí článek jako JEDEN text (odrážky, volné řádky, „[Fotka]"), kdežto TDLib chce
 * citaci po kusech (`inputTextQuote.rich_texts`): jeden `RichText` za každý citovaný text článku,
 * v pořadí, krajní smějí být useknuté, prostřední celé, formátování zachované, nejvýš 32 kusů
 * a 1024 znaků dohromady. Úryvek označený v bublině se proto najde v textu bubliny ([rendered])
 * a rozřízne podle [spans]; co leží mimo citovatelné texty (odrážka, slovo „[Fotka]"), odpadne.
 *
 * `position` se u článku počítá v textu ze VŠECH citovatelných textů spojených znakem nového
 * řádku (dokumentace TDLib), ne v textu bubliny. `text` TDLib u neprázdných `rich_texts`
 * ignoruje; nese úryvek, jak ho vidí uživatel (koncept pak citaci ukáže stejně).
 *
 * Úryvek, který v textu není nebo nezasáhne žádný citovatelný text, vrátí `null` — odpověď
 * pak míří na celou zprávu, jako u obyčejného textu.
 */
internal fun articleQuoteInput(rendered: String, spans: List<QuotableSpan>, quote: ReplyQuote): InputTextQuote? {
    if (quote.text.isEmpty()) return null
    val start = rendered.indexOf(quote.text, startIndex = quote.position.coerceAtLeast(0)).takeIf { it >= 0 }
        ?: rendered.indexOf(quote.text).takeIf { it >= 0 }
        ?: return null
    val end = start + quote.text.length
    val hit = spans.withIndex().filter { (_, span) -> span.start < end && span.end > start }.take(MAX_RICH_QUOTE_TEXTS)
    if (hit.isEmpty()) return null

    var budget = MAX_ARTICLE_QUOTE_LENGTH
    val parts = mutableListOf<RichText>()
    for ((_, span) in hit) {
        if (budget <= 0) break
        val from = (start - span.start).coerceAtLeast(0)
        val to = minOf(end, span.end) - span.start
        // Přes strop se useknutý kus stane posledním — prostřední tak zůstanou celé.
        val part = span.text.quoteSlice(from, minOf(to, from + budget)) ?: continue
        budget -= part.quoteLength()
        parts += part
    }
    if (parts.isEmpty()) return null

    val first = hit.first()
    val before = spans.take(first.index).sumOf { it.end - it.start + 1 }
    return InputTextQuote(
        text = FormattedText(text = quote.text, entities = emptyArray()),
        richTexts = parts.toTypedArray(),
        position = before + (start - first.value.start).coerceAtLeast(0),
    )
}

/**
 * Délka [RichText], jak ho píše bublina ([toRichBody] → `rich`): text, u vlastního emoji jeho
 * náhradní text, u vzorce vzorec; co bublina nekreslí (ikona, tlačítko), nula.
 */
internal fun RichText.quoteLength(): Int = when (this) {
    is RichTextPlain -> text.length
    is RichTexts -> texts.sumOf { it.quoteLength() }
    is RichTextCustomEmoji -> alternativeText.length
    is RichTextMathematicalExpression -> expression.length
    else -> inner()?.quoteLength() ?: 0
}

/**
 * Úsek [from]–[to] (v délkách [quoteLength]) jako `RichText` pro citaci. TDLib v citaci nechá
 * jen tučné, kurzívu, podtržení, přeškrtnutí, spoiler, dolní a horní index, datum, vlastní emoji
 * a vzorec; ostatní obaly (odkaz, kód, zmínka…) se zahodí a zůstane jejich text. Vlastní emoji
 * a vzorec se citují celé („mathematical expressions must be quoted whole"), datum jen celé
 * s formátem, useknuté jako text.
 */
internal fun RichText.quoteSlice(from: Int, to: Int): RichText? {
    val length = quoteLength()
    val a = from.coerceIn(0, length)
    val b = to.coerceIn(a, length)
    if (a >= b) return null
    return when (this) {
        is RichTextPlain -> RichTextPlain(text = text.substring(a, b))
        is RichTexts -> {
            var offset = 0
            val parts = texts.mapNotNull { child ->
                val part = child.quoteSlice(a - offset, b - offset)
                offset += child.quoteLength()
                part
            }
            parts.singleOrNull() ?: RichTexts(texts = parts.toTypedArray())
        }
        is RichTextCustomEmoji, is RichTextMathematicalExpression -> this
        is RichTextBold -> text.quoteSlice(a, b)?.let { RichTextBold(text = it) }
        is RichTextItalic -> text.quoteSlice(a, b)?.let { RichTextItalic(text = it) }
        is RichTextUnderline -> text.quoteSlice(a, b)?.let { RichTextUnderline(text = it) }
        is RichTextStrikethrough -> text.quoteSlice(a, b)?.let { RichTextStrikethrough(text = it) }
        is RichTextSpoiler -> text.quoteSlice(a, b)?.let { RichTextSpoiler(text = it) }
        is RichTextSubscript -> text.quoteSlice(a, b)?.let { RichTextSubscript(text = it) }
        is RichTextSuperscript -> text.quoteSlice(a, b)?.let { RichTextSuperscript(text = it) }
        is RichTextDateTime -> if (a == 0 && b == length) this else text.quoteSlice(a, b)
        else -> inner()?.quoteSlice(a, b)
    }
}

/** Obsah obalu, který bublina kreslí jako jeho text (`rich(richText.text)`); jinak `null`. */
private fun RichText.inner(): RichText? = when (this) {
    is RichTextBold -> text
    is RichTextItalic -> text
    is RichTextUnderline -> text
    is RichTextStrikethrough -> text
    is RichTextFixed -> text
    is RichTextSpoiler -> text
    is RichTextUrl -> text
    is RichTextEmailAddress -> text
    is RichTextPhoneNumber -> text
    is RichTextMention -> text
    is RichTextMentionName -> text
    is RichTextHashtag -> text
    is RichTextBotCommand -> text
    is RichTextDateTime -> text
    is RichTextMarked -> text
    is RichTextSubscript -> text
    is RichTextSuperscript -> text
    is RichTextCashtag -> text
    is RichTextBankCardNumber -> text
    is RichTextTonAddress -> text
    is RichTextAnchorLink -> text
    is RichTextReference -> text
    is RichTextReferenceLink -> text
    is RichTextDiff -> text
    else -> null
}

/**
 * Citovaný úryvek jako text. Citace z článku má `text` prázdný a úryvek nese po kusech
 * v `rich_texts`; ty se spojí koncem řádku, jak je spojuje i TDLib pro `position`.
 */
internal fun TextQuote.quoteText(): String =
    text.text.ifEmpty { richTexts.joinToString("\n") { it.plainText() } }

/** Server: nejvýš 32 citovaných textů článku. */
private const val MAX_RICH_QUOTE_TEXTS = 32

/** Server `message_reply_quote_length_max` — stejný strop jako u citace z textu. */
private const val MAX_ARTICLE_QUOTE_LENGTH = 1024
