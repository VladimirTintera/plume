package eu.tintera.plume.features.conversation.items

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.messageTextStyle
import eu.tintera.plume.features.conversation.collapsesLongText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_read_less
import eu.tintera.plume.resources.conversation_read_more

/**
 * Kolik seznamu konverzace nahoře zakrývá lišta a pruhy nad ním (jeho horní `contentPadding`).
 * Čte ho jen [LongText], aby místo ořezu po rozbalení neskončilo pod nimi.
 */
internal val LocalConversationTopInset = compositionLocalOf { 0.dp }

/**
 * Text zprávy, který se po [COLLAPSED_TEXT_LINES] řádcích sbalí s „Číst dál" pod sebou.
 *
 * Dlouhá zpráva (vložený článek, přepis, výpis z logu) zabrala i několik obrazovek a kdo ji
 * číst nechtěl, musel přes ni rolovat — v obou směrech. Sbalená ukáže začátek a zbytek nabídne.
 *
 * - **Že se nevešla, říká layout** (`onOverflow`), ne počet znaků: záleží na šířce bubliny,
 *   velikosti písma i zalomení. Rozbalená drží, co bylo — jinak by po rozbalení „Sbalit" zmizelo
 *   (rozbalená se vejde vždycky). Sbalená bere POSLEDNÍ měření, viz sbalitelná citace.
 * - **Rozbalení drží horní okraj zprávy** ([heldUntilScrolled]). Seznam konverzace je obrácený
 *   a drží spodní hranu: zpráva by narostla NAHORU, nad rozbalovačem by v jednom snímku naskočil
 *   KONEC zprávy a řádek, u kterého se čtení zastavilo, by odjel z obrazovky. Seznam ho pak
 *   doroloval zpátky — skok tam a zpět. Teď zpráva jeden snímek podrží dosavadní výšku (rozbalený
 *   text se změří, ale ořízne), seznamu se předá přírůstek (`dispatchRawDelta`, obsah dolů)
 *   a v dalším snímku ho seznam spotřebuje v TOMTÉŽ měření, ve kterém zpráva naroste: nic, co
 *   bylo vidět, se nepohne a nové řádky přibudou pod místem ořezu. Kde seznam není
 *   ([LocalConversationList], kopie v nabídce nad zprávou), rozbalí se rovnou.
 * - **Pak se ještě požádá o zobrazení místa ořezu** (`bringIntoViewRequester`), aby byly vidět
 *   i řádky za ním; seznam dorolluje co nejméně, takže když jsou vidět, nestane se nic.
 * - **Nesbaluje se zpráva s nálezem hledání ani článek** ([collapsesLongText]).
 */
@Composable
internal fun MessageBodyScope.LongText(atTop: Boolean) {
    val collapsible = collapsesLongText(message, items.chat.searchHighlight())
    var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
    var overflowed by remember(message.id) { mutableStateOf(false) }
    val readMore = remember { BringIntoViewRequester() }
    var collapsedHeight by remember(message.id) { mutableIntStateOf(0) }
    val lineHeight = with(LocalDensity.current) { messageTextStyle().lineHeight.toPx() }
    val obscuredTop = with(LocalDensity.current) { LocalConversationTopInset.current.toPx() }
    val shown = !collapsible || expanded || !overflowed
    val list = LocalConversationList.current
    // Výška, kterou rozbalovaná zpráva drží, než seznam převezme přírůstek; -1 = nedrží.
    var held by remember(message.id) { mutableIntStateOf(-1) }
    LaunchedEffect(expanded) {
        if (!expanded || collapsedHeight == 0) return@LaunchedEffect
        // Až po přeměření: rozbalený text musí být v layoutu, jinak by se ukazovalo místo,
        // které ještě neexistuje.
        withFrameNanos { }
        readMore.bringIntoView(
            Rect(
                left = 0f,
                // Seznam zarovná obdélník k SVÉ hraně, a ta je pod lištou a pruhy; o jejich výšku
                // výš, jinak by místo ořezu skončilo právě pod nimi.
                top = collapsedHeight - READ_MORE_CONTEXT_LINES * lineHeight - obscuredTop,
                right = 1f,
                bottom = collapsedHeight + READ_MORE_CONTEXT_LINES * lineHeight,
            ),
        )
    }
    Box(
        Modifier
            .bringIntoViewRequester(readMore)
            .heldUntilScrolled({ held }) { grown ->
                held = -1
                // Tatáž první viditelná položka, o přírůstek dál (obsah dolů). Ne `dispatchRawDelta`:
                // ten seznam přeměří HNED, ještě s podrženou zprávou (odjel o celý přírůstek ke
                // starším zprávám), a animátor položek by posun sousedů z narůstání přehrál jako
                // přesun (sjeli by shora přes zprávu). `requestScrollToItem` se použije v dalším
                // měření spolu s narostlou zprávou a animátor u skoku vynuluje.
                list?.let { it.requestScrollToItem(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset + grown) }
            }
            .onSizeChanged { if (!expanded) collapsedHeight = it.height },
    ) {
        MessageText(
            linkColor = accent,
            maxLines = if (collapsible && !expanded) COLLAPSED_TEXT_LINES else Int.MAX_VALUE,
            /*
             * Bez výpustky: Android ji na posledním řádku nad `maxLines` dělá ZÁMĚNOU znaku, i když
             * se řádek vejde — „Řádek20" se ukázal jako „Řádek2…" a vypadal jako překlep.
             * Pokračování ohlásí „Číst dál" pod textem.
             */
            overflow = TextOverflow.Clip,
            bleedTop = if (atTop) MESSAGE_PADDING_V else QUOTE_EDGE_TIGHT,
            // S rozbalovačem pod textem pás citace na okraj bubliny nesahá.
            bleedBottom = if (shown && message.linkPreview == null && !message.isEdited) contentBottom else QUOTE_EDGE_TIGHT,
            onOverflow = if (collapsible) {
                { if (!expanded) overflowed = it }
            } else {
                null
            },
        )
    }
    if (collapsible && overflowed) {
        QuoteExpander(
            expanded = expanded,
            onClick = {
                if (!expanded && list != null && collapsedHeight > 0) held = collapsedHeight
                expanded = !expanded
            },
            expandLabel = Res.string.conversation_read_more,
            collapseLabel = Res.string.conversation_read_less,
            topPadding = MESSAGE_PADDING_V,
        )
    }
}


/** Kolik řádků kolem místa ořezu se po rozbalení ukáže — aby bylo vidět, kde čtení navazuje. */
private const val READ_MORE_CONTEXT_LINES = 2

/**
 * Seznam konverzace pro [LongText]: rozbalení mu předá přírůstek výšky, aby zpráva držela horní
 * okraj. `null` mimo seznam (kopie zprávy v nabídce).
 */
internal val LocalConversationList = compositionLocalOf<LazyListState?> { null }

/**
 * Dokud je [held] ≥ 0, hlásí rodiči nejvýš tuhle výšku a obsah nad ní ořízne. Po rozvržení snímku,
 * ve kterém obsah narostl, předá přírůstek [onRelease] — ten (po snímku) výšku pustí a posune
 * seznam. [held] se čte až při rozvržení: kdyby se četl při složení, přeměřil by posun seznam
 * dřív, než zpráva stihne narůst, a seznam by odjel o celý přírůstek ke starším zprávám.
 */
private fun Modifier.heldUntilScrolled(held: () -> Int, onRelease: (grown: Int) -> Unit): Modifier {
    var grown = 0
    var releasing = -1
    return onPlaced {
        // Jednou za podržení: zpráva se může v témže snímku umístit znovu.
        val hold = held()
        if (hold >= 0 && grown > 0 && releasing != hold) {
            releasing = hold
            onRelease(grown)
        }
    }
        // Ořez jen po dobu podržení: text kreslí pruhy citací i přes svůj okraj (`bleedTop`).
        .graphicsLayer { clip = held() >= 0 }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val hold = held()
            if (hold < 0) releasing = -1
            grown = if (hold < 0) 0 else (placeable.height - hold).coerceAtLeast(0)
            layout(placeable.width, if (grown > 0) hold else placeable.height) { placeable.place(0, 0) }
        }
}
