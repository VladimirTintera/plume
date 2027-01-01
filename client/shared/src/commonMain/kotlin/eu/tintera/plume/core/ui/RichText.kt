package eu.tintera.plume.core.ui

import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.components.dateTimeRanges
import eu.tintera.plume.ui.components.customEmojiRanges
import eu.tintera.plume.ui.components.TextLinkHandlers
import eu.tintera.plume.ui.components.buildMessageText
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.format_quote_24dp
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType

/**
 * Text zprávy i s formátováním, které k němu Telegram posílá.
 *
 * Telegram markup neposílá — text je holý řetězec a formát je seznam rozsahů nad ním
 * ([MessageEntity]). Tady se z toho skládá `AnnotatedString`: text se připojí jednou a každá
 * entita jen přidá svůj styl na svůj úsek. Díky tomu se **vnořené rozsahy vyřeší samy** (tučné
 * uvnitř odkazu je prostě dva styly přes sebe) a nemusí se skládat strom.
 *
 * Bez entit ([entities] prázdné) je výsledek k nerozeznání od obyčejného [Text] — což je většina
 * zpráv, takže se tu nic nepředpočítává dopředu.
 */
@Composable
fun RichText(
    text: String,
    entities: List<MessageEntity>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    /**
     * Barva odkazu.
     *
     * **Musí jít předat.** Uvnitř odchozí bubliny je pozadí `primary`, takže natvrdo zadaná
     * `primary` by z odkazu udělala neviditelný text na stejné barvě — tatáž past jako
     * u citace. Podtržení nese odlišení i tam, kde barva splývá s okolním textem.
     */
    linkColor: Color = MaterialTheme.colorScheme.primary,
    onLinkClick: (String) -> Unit = {},
    /**
     * Ťuknutí na zmínku nebo hashtag ([MessageEntityType.Mention], [MessageEntityType.MentionUser],
     * [MessageEntityType.Hashtag]). Vedou dovnitř aplikace, ne na adresu, takže jdou zvlášť.
     */
    onEntityClick: (MessageEntityType) -> Unit = {},
    /**
     * Příkazy bota ([MessageEntityType.BotCommand]) jsou klikatelné a ťuknutí jde do
     * [onEntityClick]. Jen tam, kde je komu příkaz poslat (bublina v konverzaci, do které se smí
     * psát); jinde zůstanou obyčejným textem — modrý text, po kterém se nic nestane, je horší.
     */
    commandsClickable: Boolean = false,
    /**
     * Jde ťuknutím na „1:23" pustit médium od toho místa? Jen v konverzaci — jinde (bio,
     * popis) by čas vedl nikam a zůstane obyčejným textem.
     */
    timestampsClickable: Boolean = false,
    /**
     * Dlouhý stisk NAD ODKAZEM. Mimo odkazy ho dostane rodič (bublina) sám.
     *
     * Odkaz je uvnitř `Text` samostatný `combinedClickable` bez `onLongClick`, a ten dlouhý stisk
     * k rodiči nepustí — po puštění ho navíc vyhodnotí jako obyčejné ťuknutí. Nad odkazem se
     * tak místo nabídky otevíral prohlížeč. Proto se dlouhý stisk nad odkazem hlídá tady.
     */
    onLongClick: (() -> Unit)? = null,
    /** Zvýraznění hledaného slova; bez něj nic. */
    highlights: TextHighlights = TextHighlights.None,
    /** Jak se kreslí citace v textu ([MessageEntityType.Quote]); bez podkladu jen menší písmo. */
    quote: QuoteBlockStyle = QuoteBlockStyle.None,
    /** Sbalená citace se ořízne na pár řádků; zbytek ukáže rozbalovač pod ní. */
    maxLines: Int = Int.MAX_VALUE,
    /** Hlásí, jestli se text do [maxLines] nevešel — podle toho se nabízí rozbalovač. */
    onOverflow: ((Boolean) -> Unit)? = null,
    /** Jak se ořízne poslední řádek nad [maxLines]; výpustka, nebo (u dlouhé zprávy) nic. */
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    /*
     * Spoilery se odkrývají po zprávě, ne po jednotlivých úsecích.
     *
     * Kdo ťukne na jeden zakrytý kus, chce vidět zprávu — dohledávat zbytek po kouskách je
     * otrava. `remember(text)` je tu proto, aby se odkrytí nepřeneslo na jinou zprávu, až
     * `LazyColumn` tuhle položku recykluje.
     */
    var spoilersRevealed by remember(text) { mutableStateOf(false) }

    val contentColor = LocalContentColor.current

    // Obsluha kliknutí se drží stranou od klíčů: je to lambda, která se při každé rekompozici
    // vyrábí znovu, takže by `remember` níž nikdy neplatil a text by se skládal pořád dokola.
    val linkHandler by rememberUpdatedState(onLinkClick)
    val entityHandler by rememberUpdatedState(onEntityClick)
    val longClickHandler by rememberUpdatedState(onLongClick)

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    /*
     * Dlouhý stisk už proběhl, takže se puštění prstu nesmí brát jako ťuknutí na odkaz.
     * Obyčejné pole místo stavu: čte se v obsluze kliknutí, ne v kompozici.
     */
    val suppressLinkClick = remember { booleanArrayOf(false) }
    val haptics = LocalHapticFeedback.current

    val visible = remember(text, entities, highlights.ranges, spoilersRevealed) {
        visibleHighlights(text, entities, highlights.ranges, spoilersRevealed)
    }
    val quotes = remember(text, entities) { quoteRanges(text, entities) }
    /*
     * Uvozovky v levém žlábku citace. Kreslí se až v `drawBehind`, ne jako `InlineTextContent`:
     * inline obsah by se musel vejít do řádku a posouval by první slovo, kdežto tady sedí
     * v odsazení, které si citace stejně dělá.
     */
    val quoteIcon = if (quotes.isEmpty()) null else painterResource(Res.drawable.format_quote_24dp)
    // Odsazení se počítá z dp, ne ze sp: lícuje s ikonou vedle sebe, ne s velikostí písma.
    val quoteIndent = if (quote.indentAsPadding) null else with(LocalDensity.current) { QUOTE_INDENT.toSp() }
    /*
     * Vlastní emoji jako inline obsah. Úsek textu (náhradní emoji) zůstává v řetězci, jen se
     * vykreslí obrázkem — offsety ostatních entit, zvýraznění i kopírování tím zůstanou platné.
     * V zakrytém spoileru se nenahrazuje: obrázek by ho prozradil.
     */
    val customEmoji = remember(text, entities, spoilersRevealed) {
        customEmojiRanges(text, entities, spoilersRevealed)
    }
    /*
     * Datum a čas ([MessageEntityType.DateTime]) stejnou cestou: text pisatele zůstává v řetězci
     * a místo něj se vykreslí datum v místním pásmu. Nahradit ho v řetězci by posunulo offsety
     * všech entit za ním, zvýraznění hledání i spoilerů — inline obsah je nechá být. Šířku
     * placeholderu dává změřený text, protože inline obsah se do řádku vejde jen ve své velikosti.
     */
    val dates = remember(text, entities, spoilersRevealed) { dateTimeRanges(text, entities, spoilersRevealed) }
    val dateTexts = dates.mapIndexed { index, (_, date) -> key(index, date) { dateTimeText(date.unixTime, date.format) } }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dateContent = remember(dateTexts, style, contentColor, density) {
        dateTexts.mapIndexed { index, formatted ->
            val size = measurer.measure(formatted, style, softWrap = false, maxLines = 1).size
            dateTimeKey(index) to InlineTextContent(
                with(density) {
                    Placeholder(
                        width = size.width.toSp(),
                        height = size.height.toSp(),
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                    )
                },
            ) { Text(formatted, style = style, color = contentColor, maxLines = 1, softWrap = false) }
        }.toMap()
    }
    val inlineContent = remember(customEmoji, dateContent) {
        customEmojiInlineContent(customEmoji.map { it.second }.toSet()) + dateContent
    }
    val annotated = remember(text, entities, linkColor, contentColor, spoilersRevealed, visible, highlights.color, quoteIndent, customEmoji, dates, commandsClickable, timestampsClickable) {
        buildMessageText(
            text = text,
            entities = entities,
            commandsClickable = commandsClickable,
            timestampsClickable = timestampsClickable,
            quoteIndent = quoteIndent,
            highlights = visible,
            highlightColor = highlights.color,
            linkColor = linkColor,
            overlayColor = contentColor,
            spoilersRevealed = spoilersRevealed,
            handlers = TextLinkHandlers(
                onLink = {
                    if (suppressLinkClick[0]) suppressLinkClick[0] = false else linkHandler(it)
                },
                onEntity = {
                    if (suppressLinkClick[0]) suppressLinkClick[0] = false else entityHandler(it)
                },
                onSpoiler = { spoilersRevealed = true },
            ),
            customEmoji = customEmoji,
            dates = dates.mapIndexed { index, (range, _) -> range to dateTimeKey(index) },
        )
    }

    Text(
        text = annotated,
        style = style,
        inlineContent = inlineContent,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = {
            layout = it
            onOverflow?.invoke(it.hasVisualOverflow)
        },
        modifier = modifier.drawBehind {
            // Napřed pás citace, teprve na něm pilulka zvýraznění — hledané slovo musí být vidět
            // i uvnitř citace.
            if (quotes.isNotEmpty() && quote.background.isSpecified) {
                layout?.let {
                    drawQuoteBlocks(
                        layout = it,
                        ranges = quotes,
                        style = quote,
                        icon = quoteIcon,
                        iconColor = contentColor.copy(alpha = QUOTE_ICON_ALPHA),
                    )
                }
            }
            if (visible.isNotEmpty() && highlights.background.isSpecified) {
                layout?.let { drawHighlightPills(it, visible, highlights.background) }
            }
        }.padding(start = if (quote.indentAsPadding && quotes.isNotEmpty()) QUOTE_INDENT else 0.dp).then(
            if (onLongClick == null) {
                Modifier
            } else {
                Modifier.pointerInput(annotated) {
                    awaitEachGesture {
                        // `Initial` a nic se nekonzumuje: odkaz i bublina dostanou událost
                        // beze změny, tady se jen pozoruje.
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        suppressLinkClick[0] = false

                        val offset = layout?.getOffsetForPosition(down.position) ?: return@awaitEachGesture
                        // Mimo odkaz si dlouhý stisk obslouží bublina; hlídat ho i tady by
                        // nabídku otevřelo dvakrát.
                        if (annotated.getLinkAnnotations(offset, offset + 1).isEmpty()) return@awaitEachGesture

                        // `null` = vypršel čas a prst je pořád dole na místě.
                        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            }
                        }

                        if (released == null) {
                            suppressLinkClick[0] = true
                            haptics.longPress()
                            longClickHandler?.invoke()
                        }
                    }
                }.onSecondaryClick(
                    // Pravé tlačítko myši nad odkazem = podržení nad odkazem; mimo odkaz ho
                    // dostane bublina (`contextClickable`). Odkaz sám bere jen levé tlačítko.
                    accepts = { position ->
                        val offset = layout?.getOffsetForPosition(position)
                        offset != null && annotated.getLinkAnnotations(offset, offset + 1).isNotEmpty()
                    },
                    onClick = { longClickHandler?.invoke() },
                )
            },
        ),
    )
}

/** Zvýraznění úseků textu [RichText] — hledané slovo, viz [highlightRanges]. */
@Immutable
data class TextHighlights(
    /**
     * Úseky, které se mají zvýraznit. Úsek uvnitř zakrytého spoileru se nezvýrazní — zvýraznění
     * by skryté slovo prozradilo.
     */
    val ranges: List<IntRange> = emptyList(),
    /** Barva písma zvýrazněného úseku. */
    val color: Color = Color.Unspecified,
    /** Podklad zvýrazněného úseku — zaoblená pilulka za textem, po řádcích. */
    val background: Color = Color.Unspecified,
) {
    companion object {
        val None = TextHighlights()
    }
}

/**
 * Jak [RichText] kreslí citaci v textu ([MessageEntityType.Quote]): tónovaný pás za jejími
 * řádky, jeho geometrie a odsazení.
 */
@Immutable
data class QuoteBlockStyle(
    /**
     * Podklad citace — tónovaný blok za jejími řádky.
     *
     * Musí jít předat ze stejného důvodu jako barva odkazu: barva se počítá proti ploše, na které
     * zpráva leží (`MessageBodyScope.insetColor`). Bez barvy se blok nekreslí a citace zůstane
     * obyčejným textem.
     */
    val background: Color = Color.Unspecified,
    /**
     * O kolik pás citace přesáhne za text nahoru a dolů, když sahá na PRVNÍ, respektive POSLEDNÍ
     * řádek — tedy o vnitřní odsazení bubliny, aby dosedl na její okraj.
     *
     * Musí to podat volající: `drawBehind` se na hranice textu neořezává, takže uvnitř by se
     * hádalo, jestli nad textem nestojí značka přeposlání nebo hlavička citované zprávy, přes
     * jejichž šev pás přelézt nesmí.
     */
    val bleedTop: Dp = 0.dp,
    val bleedBottom: Dp = 0.dp,
    /**
     * Geometrie pásu citace, kterou podává volající — ať je stejná jako u ostatních dílů zprávy
     * (v konverzaci `MESSAGE_PADDING_H` / `MESSAGE_PADDING_V`).
     *
     * [bleed] je přesah do stran: přesně vnitřní odsazení karty, takže pás dosedne na její
     * okraj. [padding] je svislé odsazení uvnitř pásu, kde citace nesahá na kraj textu.
     */
    val bleed: Dp = 0.dp,
    val padding: Dp = 0.dp,
    /**
     * Citace je CELÝ text zprávy, takže se odsadí `padding`em celý `Text`, ne `ParagraphStyle`em.
     *
     * Odsazení odstavcem by se s ořezem na `maxLines` pralo: **Compose ellipsizovaný poslední
     * řádek zalomí na plnou šířku a teprve pak ho posune o odsazení**, takže mu konec i s výpustkou
     * přeteče za okraj a `Text` ho ořízne — poslední řádek pak končí uprostřed slova a bez „…".
     */
    val indentAsPadding: Boolean = false,
) {
    companion object {
        val None = QuoteBlockStyle()
    }
}

private fun dateTimeKey(index: Int): String = "date-time:$index"

/**
 * Pás citace: tónovaný proužek za jejími řádky, od kraje bubliny ke kraji.
 *
 * **Pás, ne zaoblená plocha uvnitř.** Zaoblený obdélník odsazený od okraje byl karta v kartě —
 * tatáž chyba, kterou už jednou udělala citace nad odpovědí (subkartička v bublině) a náhled
 * odkazu. Náprava je pokaždé stejná: tvar nese vnější karta a části uvnitř jsou rovné a přes
 * celou šířku. Kde pás dosáhne na nároží bubliny, ořízne ho její tvar.
 *
 * **Plocha, ne proužek vlevo.** Proužek je jazyk M2; plocha navíc odliší převzatý text i tam,
 * kde je citace jediný obsah zprávy.
 *
 * Svisle se pás drží mezi `lineTop` a `lineBottom`, takže do sousedních řádků nezasahuje:
 * v těch mezích je i proklad řádku, a ten dělá písmu uvnitř odstup. Do stran přetéká
 * o [QUOTE_BLEED] — jinak by písmo doléhalo přímo k okraji.
 */
private fun DrawScope.drawQuoteBlocks(
    layout: TextLayoutResult,
    ranges: List<IntRange>,
    style: QuoteBlockStyle,
    icon: Painter?,
    iconColor: Color,
) {
    val bleedPx = style.bleed.toPx()
    val paddingPx = style.padding.toPx()
    val iconSize = QUOTE_ICON_SIZE.toPx()
    layout.laidOutRanges(ranges).forEach { range ->
        val firstLine = layout.getLineForOffset(range.first)
        val lastLine = layout.getLineForOffset(range.last)
        /*
         * Pás má svislé odsazení, aby text nesedel na jeho hraně. Uvnitř zprávy ho vezme
         * z prázdné řádky, kterou tam stejně nechává rozdělení na odstavce ([QUOTE_PADDING]) —
         * z místa KOLEM pásu se tím stane místo UVNITŘ. Na kraji textu rozhoduje volající:
         * u bubliny to je její vnitřní odsazení, takže pás dosedne na okraj.
         */
        val top = layout.getLineTop(firstLine) - if (firstLine == 0) style.bleedTop.toPx() else paddingPx
        val bottom = layout.getLineBottom(lastLine) +
            if (lastLine == layout.lineCount - 1) style.bleedBottom.toPx() else paddingPx
        drawRect(
            color = style.background,
            topLeft = Offset(-bleedPx, top),
            size = Size(size.width + 2 * bleedPx, bottom - top),
        )
        if (icon == null) return@forEach
        val lineTop = layout.getLineTop(firstLine)
        val y = lineTop + (layout.getLineBottom(firstLine) - lineTop - iconSize) / 2
        translate(left = 0f, top = y) {
            with(icon) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(iconColor)) }
        }
    }
}

/** Odsazení textu citace zleva; ve žlábku, který tím vznikne, stojí uvozovky. */
private val QUOTE_INDENT = 20.dp


private val QUOTE_ICON_SIZE = 14.dp

/** Uvozovky jsou značka, ne obsah — ustoupí textu, jako značka přeposlání. */
private const val QUOTE_ICON_ALPHA = 0.45f

/** Úseky citací, oříznuté do textu a bez prázdných — kreslí se za nimi blok. */
internal fun quoteRanges(text: String, entities: List<MessageEntity>): List<IntRange> =
    entities.mapNotNull { entity ->
        if (entity.type !is MessageEntityType.Quote) return@mapNotNull null
        val start = entity.offset.coerceIn(0, text.length)
        val end = (entity.offset + entity.length).coerceIn(start, text.length)
        if (start == end) null else start until end
    }

/**
 * Úseky oříznuté na text, který je opravdu rozvržený; celé za ořezem na `maxLines` vypadnou.
 *
 * Citace dělí text na odstavce a odstavce za ořezem Compose vůbec nerozvrhne — dotaz na řádek
 * znaku v nich skončí výjimkou při kreslení. Mez je proto konec posledního řádku, ne délka textu.
 */
private fun TextLayoutResult.laidOutRanges(ranges: List<IntRange>): List<IntRange> {
    val end = minOf(getLineEnd(lineCount - 1), layoutInput.text.length)
    return ranges.mapNotNull { range -> (range.first..minOf(range.last, end - 1)).takeUnless { it.isEmpty() } }
}

/**
 * Podklad zvýrazněných úseků: zaoblená pilulka za každým řádkem úseku. Hranaté obdélníky
 * `SpanStyle.background` v zaoblených (a u zvýrazněné zprávy zvlněných) bublinách působily
 * jako cizí prvek. Pilulka jde kousek do stran, aby písmo nedoléhalo k okraji.
 */
private fun DrawScope.drawHighlightPills(layout: TextLayoutResult, ranges: List<IntRange>, color: Color) {
    val padding = HIGHLIGHT_PADDING.toPx()
    val inset = HIGHLIGHT_LINE_INSET.toPx()
    val radius = CornerRadius(HIGHLIGHT_RADIUS.toPx())
    layout.laidOutRanges(ranges).forEach { range ->
        for (line in layout.getLineForOffset(range.first)..layout.getLineForOffset(range.last)) {
            val start = maxOf(range.first, layout.getLineStart(line))
            val end = minOf(range.last, layout.getLineEnd(line, visibleEnd = true) - 1)
            if (end < start) continue
            val left = minOf(layout.getBoundingBox(start).left, layout.getBoundingBox(end).left)
            val right = maxOf(layout.getBoundingBox(start).right, layout.getBoundingBox(end).right)
            val top = layout.getLineTop(line) + inset
            val bottom = layout.getLineBottom(line) - inset
            drawRoundRect(
                color = color,
                topLeft = Offset(left - padding, top),
                size = Size(right - left + 2 * padding, bottom - top),
                cornerRadius = radius,
            )
        }
    }
}

private val HIGHLIGHT_PADDING = 3.dp
private val HIGHLIGHT_LINE_INSET = 1.dp
private val HIGHLIGHT_RADIUS = 6.dp

/**
 * Úseky ke zvýraznění oříznuté do textu, bez těch, které zasahují do ZAKRYTÉHO spoileru —
 * zvýraznění by skryté slovo prozradilo. Po odkrytí spoilerů se zvýrazní i ony.
 */
internal fun visibleHighlights(
    text: String,
    entities: List<MessageEntity>,
    highlights: List<IntRange>,
    spoilersRevealed: Boolean,
): List<IntRange> {
    if (highlights.isEmpty()) return emptyList()
    val hidden = if (spoilersRevealed) {
        emptyList()
    } else {
        entities.filter { it.type == MessageEntityType.Spoiler }.map { it.offset until it.offset + it.length }
    }
    return highlights.mapNotNull { range ->
        val start = range.first.coerceIn(0, text.length)
        val end = (range.last + 1).coerceIn(start, text.length)
        when {
            start == end -> null
            hidden.any { start <= it.last && it.first < end } -> null
            else -> start until end
        }
    }
}

