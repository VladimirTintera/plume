package eu.tintera.plume.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType

/**
 * Co dělá ťuknutí na úsek textu. Co je `null`, klikatelné není: odkaz se jen obarví (televize
 * otvírá odkaz OK na celé zprávě, ne v textu), zmínka zůstane obyčejným textem (pokud ji
 * platforma nechce jen označit, `markInertEntities`) a zakrytý spoiler se neodkryje ťuknutím.
 */
class TextLinkHandlers(
    val onLink: ((String) -> Unit)? = null,
    /** Zmínka, hashtag, příkaz bota, čas v médiu — vedou dovnitř aplikace, ne na adresu. */
    val onEntity: ((MessageEntityType) -> Unit)? = null,
    val onSpoiler: (() -> Unit)? = null,
)

/**
 * Text zprávy se styly z entit — telefon, televize i hodinky ([MessageEntity] je holý řetězec
 * a seznam rozsahů nad ním; text se připojí jednou a každá entita jen přidá svůj styl, takže se
 * **vnořené rozsahy vyřeší samy**). Dřív měla televize vlastní kopii (jiné průhlednosti kódu
 * a spoileru, citace kurzívou) a hodinky formátování neuměly vůbec — ani skrýt spoiler.
 *
 * Rozsahy se **ořezávají do délky textu**. Server posílá platné hodnoty, ale `addStyle` mimo
 * rozsah je pád kvůli jedné zprávě a to je příliš vysoká cena za důvěru v cizí data.
 *
 * - [linkColor] musí jít předat: v odchozí bublině je pozadí `primary` a natvrdo zadaná
 *   `primary` by odkaz schovala. Odkaz je vždy podtržený; zmínka jen tam, kde [linkColor] splývá
 *   s textem ([overlayColor]).
 * - [overlayColor] je barva textu plochy: z ní je podklad kódu, zakrytého a odkrytého spoileru —
 *   ne ze `surface` role, světlý obdélník by v odchozí bublině z kódu udělal cizí těleso.
 * - Zakrytý spoiler je OPRAVDU nečitelný: průhledné písmo pod plnou plochou, ne jiná barva.
 * - [customEmoji] a [dates] se nahradí vloženým obsahem ([INLINE_CONTENT_TAG]); bez nich zůstane
 *   náhradní emoji a datum textem od pisatele.
 */
fun buildMessageText(
    text: String,
    entities: List<MessageEntity>,
    linkColor: Color,
    overlayColor: Color,
    spoilersRevealed: Boolean,
    handlers: TextLinkHandlers = TextLinkHandlers(),
    /** Příkazy bota jen tam, kde je komu příkaz poslat; jinde obyčejný text. */
    commandsClickable: Boolean = false,
    /** Čas v médiu („1:23") jen v konverzaci; jinde (bio, popis) obyčejný text. */
    timestampsClickable: Boolean = false,
    /**
     * Zmínky a tagy obarvit, i když na ně ťuknout nejde (televize: OK na zprávě otevře první
     * odkaz nebo zmínku). Jinak neklikatelná zmínka zůstane obyčejným textem — modrý text, po
     * kterém se nic nestane, je horší.
     */
    markInertEntities: Boolean = false,
    /** Odsazení citace odstavcem; `null` = odsazuje se `padding`em celého textu, nebo vůbec. */
    quoteIndent: TextUnit? = null,
    /** Styl citace navíc k menšímu písmu (televize: podklad a kurzíva; telefon kreslí pás zvlášť). */
    quoteStyle: SpanStyle? = null,
    highlights: List<IntRange> = emptyList(),
    highlightColor: Color = Color.Unspecified,
    customEmoji: List<Pair<IntRange, Long>> = emptyList(),
    dates: List<Pair<IntRange, String>> = emptyList(),
): AnnotatedString = buildAnnotatedString {
    append(text)

    customEmoji.forEach { (range, id) ->
        addStringAnnotation(INLINE_CONTENT_TAG, customEmojiKey(id), range.first, range.last + 1)
    }
    dates.forEach { (range, key) ->
        addStringAnnotation(INLINE_CONTENT_TAG, key, range.first, range.last + 1)
    }

    entities.forEach { entity ->
        val start = entity.offset.coerceIn(0, text.length)
        val end = (entity.offset + entity.length).coerceIn(start, text.length)
        if (start == end) return@forEach

        when (val type = entity.type) {
            is MessageEntityType.Link -> {
                val style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                val onLink = handlers.onLink
                if (onLink == null) {
                    addStyle(style, start, end)
                } else {
                    addLink(
                        url = LinkAnnotation.Url(
                            url = type.url,
                            styles = TextLinkStyles(style = style),
                            // Vlastní posluchač schválně: bez něj by odkaz otevíral `LocalUriHandler`
                            // a nebylo by kam vložit obsluhu interních `t.me` odkazů.
                            linkInteractionListener = { onLink(type.url) },
                        ),
                        start = start,
                        end = end,
                    )
                }
            }

            /*
             * Zmínka a hashtag: barva odkazu, ale bez podtržení. Podtržení zůstává adresám, které
             * odvedou z aplikace; tohle vede dovnitř, jako v ostatních klientech. VÝJIMKA je
             * odchozí bublina: barva odkazu je tam barva textu, takže bez podtržení by zmínka
             * nebyla k poznání.
             */
            is MessageEntityType.Mention, is MessageEntityType.MentionUser, is MessageEntityType.Hashtag,
            is MessageEntityType.BotCommand, is MessageEntityType.MediaTimestamp -> {
                val style = SpanStyle(
                    color = linkColor,
                    textDecoration = if (linkColor == overlayColor) TextDecoration.Underline else null,
                )
                val onEntity = handlers.onEntity
                val clickable = onEntity != null && when (type) {
                    is MessageEntityType.BotCommand -> commandsClickable
                    is MessageEntityType.MediaTimestamp -> timestampsClickable
                    else -> true
                }
                when {
                    clickable -> addLink(
                        clickable = LinkAnnotation.Clickable(
                            tag = ENTITY_TAG,
                            styles = TextLinkStyles(style = style),
                            linkInteractionListener = { onEntity?.invoke(type) },
                        ),
                        start = start,
                        end = end,
                    )
                    markInertEntities -> addStyle(style, start, end)
                }
            }

            MessageEntityType.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)

            MessageEntityType.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)

            MessageEntityType.Underline -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)

            MessageEntityType.Strikethrough -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, end)

            is MessageEntityType.Code -> addStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = overlayColor.copy(alpha = CODE_BACKGROUND_ALPHA)),
                start,
                end,
            )

            /*
             * Citace: menší písmo a odsazení odstavcem (`ParagraphStyle` rozdělí text na odstavce
             * přesně na hranicích citace). Podklad ve `SpanStyle` je hranatý obdélník po řádcích —
             * telefon proto kreslí pás zvlášť (`drawQuoteBlocks`), televize si podklad dá stylem.
             */
            is MessageEntityType.Quote -> {
                addStyle(SpanStyle(fontSize = QUOTE_FONT_SCALE.em), start, end)
                quoteStyle?.let { addStyle(it, start, end) }
                if (quoteIndent != null) {
                    addStyle(ParagraphStyle(textIndent = TextIndent(firstLine = quoteIndent, restLine = quoteIndent)), start, end)
                }
            }

            // Nahrazuje se inline obsahem, viz `customEmojiRanges` a `dateTimeRanges`.
            is MessageEntityType.CustomEmoji, is MessageEntityType.DateTime -> Unit

            MessageEntityType.Spoiler -> if (spoilersRevealed) {
                // Po odkrytí zůstane jen jemný podklad, aby bylo poznat, co bylo skryté.
                addStyle(SpanStyle(background = overlayColor.copy(alpha = CODE_BACKGROUND_ALPHA)), start, end)
            } else {
                val style = SpanStyle(color = Color.Transparent, background = overlayColor)
                val onSpoiler = handlers.onSpoiler
                // Kliknutí musí být `LinkAnnotation`, ne `Modifier.clickable` — to by platilo pro
                // celou zprávu, ne jen pro skrytý úsek.
                if (onSpoiler == null) {
                    addStyle(style, start, end)
                } else {
                    addLink(
                        clickable = LinkAnnotation.Clickable(
                            tag = SPOILER_TAG,
                            styles = TextLinkStyles(style = style),
                            linkInteractionListener = { onSpoiler() },
                        ),
                        start = start,
                        end = end,
                    )
                }
            }
        }
    }

    // Až ZA entitami, aby barva zvýraznění přebila styl pod ní (kód, odkaz).
    if (highlightColor.isSpecified) highlights.forEach { addStyle(SpanStyle(color = highlightColor), it.first, it.last + 1) }
}

/**
 * Úseky textu, které se nahradí vlastním emoji, s jeho id.
 *
 * Mimo ty v zakrytém spoileru (obrázek by skryté prozradil) a mimo prázdné a neplatné rozsahy —
 * inline obsah nad prázdným úsekem by `Text` nevykreslil a nad úsekem za koncem textu spadl.
 */
fun customEmojiRanges(
    text: String,
    entities: List<MessageEntity>,
    spoilersRevealed: Boolean,
): List<Pair<IntRange, Long>> = inlineRanges(text, entities, spoilersRevealed) {
    (it as? MessageEntityType.CustomEmoji)?.id
}

/**
 * Úseky textu, místo kterých se ukáže datum a čas v místním pásmu — se stejnými výjimkami jako
 * vlastní emoji: v zakrytém spoileru ne (datum by skryté prozradilo) a prázdné úseky ne.
 */
fun dateTimeRanges(
    text: String,
    entities: List<MessageEntity>,
    spoilersRevealed: Boolean,
): List<Pair<IntRange, MessageEntityType.DateTime>> = inlineRanges(text, entities, spoilersRevealed) {
    it as? MessageEntityType.DateTime
}

private inline fun <T : Any> inlineRanges(
    text: String,
    entities: List<MessageEntity>,
    spoilersRevealed: Boolean,
    select: (MessageEntityType) -> T?,
): List<Pair<IntRange, T>> {
    val hidden = if (spoilersRevealed) {
        emptyList()
    } else {
        entities.filter { it.type == MessageEntityType.Spoiler }.map { it.offset until it.offset + it.length }
    }
    return entities.mapNotNull { entity ->
        val value = select(entity.type) ?: return@mapNotNull null
        val start = entity.offset.coerceIn(0, text.length)
        val end = (entity.offset + entity.length).coerceIn(start, text.length)
        if (start == end) return@mapNotNull null
        if (hidden.any { start in it }) return@mapNotNull null
        (start until end) to value
    }
}


/** Značka vloženého obsahu v `AnnotatedString` (klíč, podle kterého `Text` dosadí obrázek). */
const val INLINE_CONTENT_TAG: String = "androidx.compose.foundation.text.inlineContent"

/** Klíč vloženého obsahu pro vlastní emoji [id]. */
fun customEmojiKey(id: Long): String = "$CUSTOM_EMOJI_PREFIX$id"

/** Id vlastního emoji z klíče [customEmojiKey]; `null`, když klíč patří jinému obsahu (datum). */
fun customEmojiIdFromKey(key: String): Long? =
    if (key.startsWith(CUSTOM_EMOJI_PREFIX)) key.removePrefix(CUSTOM_EMOJI_PREFIX).toLongOrNull() else null

private const val CUSTOM_EMOJI_PREFIX = "custom-emoji:"

/** Citace je o kus menší než text kolem — převzatý text, ne hlavní sdělení. */
const val QUOTE_FONT_SCALE: Float = 0.94f

/** Podklad kódu a odkrytého spoileru z barvy textu. */
private const val CODE_BACKGROUND_ALPHA = 0.15f

/** Tagy klikatelných úseků — rozliší je obsluha dlouhého stisku nad odkazem na telefonu. */
const val SPOILER_TAG: String = "spoiler"
const val ENTITY_TAG: String = "entity"
