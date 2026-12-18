package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.core.ui.chatLastMessageSurfaceAlpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import eu.tintera.plume.features.conversation.flightContent
import eu.tintera.plume.ui.model.showsSenderName
import eu.tintera.plume.ui.components.originText
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.hasOriginLabel
import eu.tintera.plume.core.ui.VerificationBadge
import eu.tintera.plume.core.ui.tabularNumbers
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.resources.bolt_filled_24dp
import eu.tintera.plume.resources.sender_boosts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.surfaceApart
import eu.tintera.plume.core.ui.senderColor
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.core.telegram.ForwardOrigin
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Obsah zprávy s odsazením. Bez pozadí je to celý obsah samolepky nebo velkých emoji,
 * v [Bubble] vnitřek bubliny.
 *
 * Se čipy reakcí se dole přidá místo, které zaberou — leží NA zprávě a bez toho by podlézaly
 * poslední řádek.
 */
@Composable
internal fun MessageBodyScope.PaddedColumn(
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        // Obsah bubliny se za letu odeslané zprávy prolíná, plocha pod ním ne (`flightContent`).
        Modifier.flightContent().padding(start = MESSAGE_PADDING_H, end = MESSAGE_PADDING_H, top = MESSAGE_PADDING_V, bottom = contentBottom),
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/**
 * Barva bubliny podle strany a zvýraznění — cílová, bez animace. Potřebuje ji i nabídka nad
 * zprávou: úchyty výběru se musí odlišit od bubliny, na jejímž okraji visí.
 */
internal fun bubbleColorFor(colors: ColorScheme, isOutgoing: Boolean, emphasized: Boolean): Color = when {
    isOutgoing && emphasized -> colors.tertiary
    isOutgoing -> colors.primary
    emphasized -> colors.tertiaryContainer
    else -> colors.surfaceContainerHigh
}

/**
 * Tónovaná plocha uvnitř bubliny [bubble] — citace nad odpovědí, popis webu u náhledu odkazu.
 * Kreslí z ní i start letu odeslané odpovědi u pole: musí mít přesně barvu pásu cílové karty,
 * jinak se pás za letu přebarvuje (`SendFlightPlate`).
 */
internal fun insetColorFor(colors: ColorScheme, bubble: Color): Color =
    surfaceApart(background = bubble, container = colors.tertiaryContainer, toward = colors.onTertiaryContainer)

/**
 * Akcent citace [quote] na pásu barvy [background]: citace někoho ze skupiny nese jeho barvu, jako
 * jméno nad jeho zprávou, jinak akcent tónované plochy. Obojí projde kontrolou proti té ploše — ve
 * zvýrazněné zprávě se `tertiary` s `tertiaryContainer` může potkat na téže světlosti (viz accentOn).
 */
@Composable
internal fun replyQuoteAccent(quote: ChatMessage, background: Color): Color = accentOn(
    background = background,
    accent = if (!quote.isOutgoing && quote.senderName != null) senderColor(quote.senderId) else MaterialTheme.colorScheme.tertiary,
    fallback = MaterialTheme.colorScheme.onTertiaryContainer,
)

/** Bublina: pozadí ve tvaru a barvě podle strany a sousedů, obsah odsazený. */
@Composable
internal fun MessageBodyScope.Bubble(content: @Composable ColumnScope.() -> Unit) {
    BubbleSurface(shape = shape) {
        PaddedColumn(content = content)
    }
}

/**
 * Plocha v barvě bubliny — celá bublina i její díly (popisek pod holou fotkou, text u karty
 * náhledu odkazu, hlavička přeposlání). Kromě barvy popředí podává i barvy výběru textu, které
 * k té ploše patří ([MessageBodyScope.selectionColors]); jinak by výběr převzal výchozí
 * `primary`, na odchozí bublině neviditelný.
 */
@Composable
internal fun MessageBodyScope.BubbleSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit,
) {
    // Bublina poslední zprávy se za letu ze seznamu dobarvuje: náhled v řádku plochu nemá.
    val flightAlpha = chatLastMessageSurfaceAlpha(frame.newestInChat)
    val plate = if (flightAlpha == null) {
        modifier
    } else {
        modifier.drawBehind { drawOutline(shape.createOutline(size, layoutDirection, this), bubbleColor, alpha = flightAlpha()) }
    }
    Surface(
        modifier = plate,
        shape = shape,
        color = if (flightAlpha == null) bubbleColor else Color.Transparent,
        contentColor = onBubbleColor,
    ) {
        CompositionLocalProvider(LocalTextSelectionColors provides selectionColors, content = content)
    }
}

/**
 * Barvy obsahu na ploše bubliny bez plochy samotné — pro díl [eu.tintera.plume.ui.components.SectionedCard],
 * jehož plochu kreslí karta: barva popředí a barvy výběru textu jako u [BubbleSurface].
 */
@Composable
internal fun MessageBodyScope.OnBubble(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides onBubbleColor,
        LocalTextSelectionColors provides selectionColors,
        content = content,
    )
}

/**
 * Jméno odesílatele — jen u první zprávy bloku a jen tam, kde ho TDLib vyplní (skupiny). Ve stálé
 * barvě odesílatele ([senderColor]), aby se dal poznat i bez čtení jména.
 *
 * [background] je plocha, na které jméno leží: uvnitř bubliny její barva, u bloků bez bubliny
 * (holá fotka, album, karta náhledu odkazu) plocha konverzace. Barva odesílatele je laděná na
 * plochu konverzace, takže na zvýrazněné bublině může splynout — pak ustoupí barvě popředí
 * (viz [accentOn]).
 */
@Composable
internal fun MessageBodyScope.SenderName(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.background,
) {
    if (continuesAbove) return
    val name = message.senderName ?: return
    val nameColor = accentOn(background, senderColor(message.senderId), LocalContentColor.current)
    val tag = message.senderTag
    val boosts = message.senderBoostCount
    val verification = message.senderVerification
    if (tag == null && boosts == 0 && verification == null) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = nameColor,
            modifier = modifier,
        )
        return
    }
    /*
     * Za jménem blesk boostu (odesílatel skupinu podporuje) a štítek (vlastní štítek člena,
     * u anonymního správce jeho podpis), ztlumeně. Jméno i štítek mají váhu BEZ vyplnění —
     * s vyplněním by se dlouhé jméno a štítek dělily o místo napůl (tatáž past jako u jména
     * a štítku ověření v seznamu chatů). Blesk se nezkracuje.
     */
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        // Hned za jménem, jako v seznamu chatů a v hlavičce: podvodník ve skupině je jinak
        // k nerozeznání od kohokoli jiného. Fajfka nese akcent plochy, štítek podvodu svou barvu.
        verification?.let {
            VerificationBadge(
                verification = it,
                accent = accentOn(background, MaterialTheme.colorScheme.primary, LocalContentColor.current),
                iconSize = SENDER_BADGE_SIZE,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (boosts > 0) SenderBoosts(boosts, nameColor)
        if (tag != null) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelMedium,
                color = LocalContentColor.current.copy(alpha = SENDER_TAG_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
            )
        }
    }
}

/** Fajfka ověření u jména: o kus menší než v seznamu chatů, jméno je tu `labelLarge`. */
private val SENDER_BADGE_SIZE = 14.dp

/**
 * Blesk boostu v barvě jména, s počtem jen od dvou — „1" by u každého boostujícího opakovalo,
 * co říká samotný blesk (stejně jako počet u čipu reakce).
 */
@Composable
private fun SenderBoosts(count: Int, color: Color) {
    val description = stringResource(Res.string.sender_boosts, count)
    Row(
        modifier = Modifier.padding(start = 3.dp).semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.bolt_filled_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        if (count > 1) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = color,
            )
        }
    }
}

/** Štítek za jménem je ztlumený — doplňuje jméno, nesoutěží s ním. */
private const val SENDER_TAG_ALPHA = 0.7f

/**
 * Údaje o původu zprávy nad jejím obsahem: „Přeposláno od …" a „přes @bot". Dohromady proto, že
 * obojí je údaj O ZPRÁVĚ a stojí na témže místě — pro přeposlání i pro inline bota platí, že
 * obsah s údajem navíc je karta (viz [hasOriginLabel]).
 */
@Composable
internal fun MessageBodyScope.OriginLabel(modifier: Modifier = Modifier) {
    val origin = message.forwardOrigin
    val viaBot = message.viaBot
    if (origin == null && viaBot == null) return
    Column(modifier) {
        origin?.let { ForwardLabel(it) }
        viaBot?.let { ViaBotLabel(it) }
    }
}

/**
 * „Přeposláno od …" nad obsahem přeposlané zprávy. Na rozdíl od jména odesílatele u KAŽDÉ
 * zprávy bloku — přeposlané zprávy téhož člověka bývají každá odjinud.
 *
 * Barva je barva popředí plochy, jen ztlumená: značka říká, odkud obsah je, a nesmí se
 * přetahovat se jménem odesílatele nad ní ani s textem pod ní. Jméno zdroje nese řez, ne
 * barvu — barva zdroje by se musela kontrolovat proti každé ploše zvlášť (viz [accentOn]).
 *
 * Ťuknutí vede ke zdroji ([MessageAction.OpenForwardOrigin]); vlastní klikání by bez
 * opakovaného dlouhého stisku nad značkou spolklo nabídku zprávy (stejná past jako u citace).
 */
@Composable
private fun MessageBodyScope.ForwardLabel(origin: ForwardOrigin) {
    val color = LocalContentColor.current.copy(alpha = FORWARD_LABEL_ALPHA)
    // Text se jménem tučně sdílený s televizí a hodinkami (`originText` z :client:ui-components).
    val text = originText(MessageOrigin.Forwarded(origin))
    val clickable = origin !is ForwardOrigin.Hidden
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(
                if (clickable) {
                    Modifier.contextClickable(
                        onClick = { act(MessageAction.OpenForwardOrigin(origin)) },
                        onLongClick = ::requestMenu,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = 2.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.forward_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * „přes @gif" u zprávy poslané přes inline bota. Ťuknutí dá bota do pole
 * ([MessageAction.UseInlineBot]) — jako u oficiálních klientů je to nejrychlejší cesta, jak
 * poslat další výsledek od téhož bota.
 *
 * Stejná ztlumená barva jako značka přeposlání; jméno bota nese řez.
 */
@Composable
private fun MessageBodyScope.ViaBotLabel(username: String) {
    val color = LocalContentColor.current.copy(alpha = FORWARD_LABEL_ALPHA)
    val text = originText(MessageOrigin.ViaBot(username))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .contextClickable(
                onClick = { act(MessageAction.UseInlineBot(username)) },
                onLongClick = ::requestMenu,
            )
            .padding(vertical = 2.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.smart_toy_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Hlavička karty bez bubliny (holý snímek, karta odkazu s obrázkem nahoře): jméno odesílatele
 * a údaje o původu v barvě bubliny, jako horní díl karty. Přeposlání i „přes @bot" jsou údaj
 * O ZPRÁVĚ, takže patří do téhož balíku jako obsah — volně nad fotkou vypadala značka jako
 * popisek něčeho jiného.
 *
 * **Jméno jde do hlavičky, jakmile karta nějakou má** ([withName]) — jako v bublině, kde je
 * prvním řádkem. Dřív stálo i nad kartou s hlavičkou na ploše, takže blok začínající kartou
 * vypadal jinak než blok začínající textem. Holý snímek bez hlavičky má jméno nad sebou dál:
 * přidat hlavičku jen kvůli jménu by z fotky udělalo kartu.
 */
@Composable
internal fun MessageBodyScope.CardHeader(withName: Boolean, plate: Boolean = true) {
    val name = withName && showsSenderName
    if (!name && !message.hasOriginLabel) return
    val header: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(start = MESSAGE_PADDING_H, end = MESSAGE_PADDING_H, top = 6.dp, bottom = 4.dp)) {
            if (name) SenderName(background = bubbleColor)
            OriginLabel()
        }
    }
    // Bez vlastní plochy v dílu [eu.tintera.plume.ui.components.SectionedCard] — tam ji kreslí karta.
    if (plate) BubbleSurface(content = header) else OnBubble(header)
}

/**
 * Akcent obsahu bez bubliny (holý snímek, samolepka, velká emoji): leží na ploše konverzace,
 * takže je to `primary` na obou stranách. Dřív měla odchozí strana barvu popředí plochy — zbytek
 * z doby, kdy snímky ležely v bublině a v odchozí `primary` bublině akcentem být `primary`
 * nemohl; bez bubliny se strany lišily jen tímhle omylem.
 */
internal val MessageBodyScope.surfaceAccent: Color
    @Composable get() = MaterialTheme.colorScheme.primary

/**
 * Akcent předaný kartě, a když žádný není ([Color.Unspecified] — karta mimo bublinu, třeba
 * v nabídce), barva popředí plochy. Dřív to stálo opsané v každé kartě (hovor, kontakt, soutěž,
 * produkt).
 */
@Composable
internal fun Color.orContentColor(): Color = takeIf { it.isSpecified } ?: LocalContentColor.current

/**
 * Barva ikony na tlačítku přehrát u hlasovky a skladby: kolečko má barvu akcentu, ikona barvu,
 * která na něm vynikne — v odchozí bublině je akcentem barva popředí, takže ikona bere bublinu.
 */
internal val MessageBodyScope.voiceOnAccent: Color
    @Composable get() = if (message.isOutgoing) bubbleColor else MaterialTheme.colorScheme.onPrimary

/**
 * Ukáže se u téhle zprávy jméno odesílatele? Jen u první zprávy bloku a jen tam, kde ho `core`
 * vyplní — pravidlo `showsSenderName` z :client:ui-model, totéž jako televize a hodinky.
 */
internal val MessageBodyScope.showsSenderName: Boolean get() = message.showsSenderName(joinsOlder = continuesAbove)

/** Značka přeposlání je doplněk, ne obsah — ustoupí textu zprávy. */
private const val FORWARD_LABEL_ALPHA = 0.78f

/** Jak silně se tónuje pás citace v textu. Stejný řád jako podklad kódu (0,15). */
internal const val QUOTE_TINT_ALPHA = 0.1f
