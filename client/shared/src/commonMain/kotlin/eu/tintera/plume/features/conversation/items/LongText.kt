package eu.tintera.plume.features.conversation.items

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.animate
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
 * - **Rozbalení drží horní okraj zprávy a roste plynule** ([heldUntilScrolled]). Seznam konverzace
 *   je obrácený a drží spodní hranu: zpráva by narostla NAHORU, nad rozbalovačem by v jednom snímku
 *   naskočil KONEC zprávy a řádek, u kterého se čtení zastavilo, by odjel z obrazovky. Teď zpráva
 *   podrží dosavadní výšku (rozbalený text se změří, ale ořízne) a pak ji pouští po kouscích
 *   (`slowEffectsSpec`); s každým kouskem dostane seznam tutéž první viditelnou položku o ten
 *   kousek dál (`requestScrollToItem`, obsah dolů) — v tomtéž měření. Horní okraj stojí, nové
 *   řádky se odkrývají pod místem ořezu a novější zprávy pod ní jedou dolů. Kde seznam není
 *   ([LocalConversationList], kopie v nabídce nad zprávou), rozbalí se rovnou.
 * - **Sbalení se zmenšuje plynule** ([shrunkTo]). Zpráva drží spodní hranu (rozbalovač zůstane
 *   pod prstem), text je zarovnaný nahoru a jeho konec mizí za rozbalovačem; na konci je vidět
 *   právě [COLLAPSED_TEXT_LINES] řádků, tedy totéž co ve sbalené zprávě, a přepnutí do sbalené
 *   není vidět. Po dobu zmenšování je pozastavený posun sousedů pružinou
 *   (`ItemMotion.pausePlacement`): zmenšování po snímcích by pružina dohánějila a nad zprávou by
 *   se otevírala mezera. Dřív se zpráva sbalila v jednom snímku a místo konce byl hned začátek.
 * - **Po doběhnutí se ještě požádá o zobrazení místa ořezu** (`bringIntoViewRequester`), aby byly
 *   vidět i řádky za ním; seznam dorolluje co nejméně, takže když jsou vidět, nestane se nic.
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
    // Výška, na kterou se sbalovaná zpráva právě zmenšuje; -1 = nesbaluje se.
    var shrinking by remember(message.id) { mutableIntStateOf(-1) }
    var expandedHeight by remember(message.id) { mutableIntStateOf(0) }
    val shrinkScope = rememberCoroutineScope()
    val shrinkSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    val motion = items.motion
    // Běžící rozbalování: podržená výška se mění každý snímek a uvolnění by ho spouštělo znovu.
    var expanding by remember(message.id) { mutableStateOf<Job?>(null) }
    LaunchedEffect(expanded) {
        if (!expanded || collapsedHeight == 0) return@LaunchedEffect
        // Až po doběhnutí rozbalování: dorovnání by se s posunem seznamu po snímcích přelo.
        snapshotFlow { held }.first { it < 0 }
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
                if (expanding?.isActive == true) return@heldUntilScrolled
                val from = held
                expanding = shrinkScope.launch {
                    var shown = from
                    try {
                        animate(from.toFloat(), (from + grown).toFloat(), animationSpec = shrinkSpec) { value, _ ->
                            val next = value.roundToInt()
                            if (next == shown) return@animate
                            // Tatáž první viditelná položka, o právě přibylý kousek dál (obsah dolů):
                            // seznam ho použije v tomtéž měření, ve kterém zpráva o kousek naroste,
                            // takže horní okraj stojí. Ne `dispatchRawDelta`: ten seznam přeměří HNED,
                            // ještě se starou výškou (odjel by ke starším zprávám), a animátor položek
                            // by posun sousedů z narůstání přehrál jako přesun (sjeli by shora přes
                            // zprávu). `requestScrollToItem` je skok a animátor u něj vynuluje.
                            list?.let { it.requestScrollToItem(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset + next - shown) }
                            shown = next
                            held = next
                        }
                    } finally {
                        held = -1
                    }
                }
            }
            .shrunkTo { shrinking }
            .onSizeChanged {
                if (!expanded) collapsedHeight = it.height else if (shrinking < 0) expandedHeight = it.height
            },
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
            expanded = expanded && shrinking < 0,
            onClick = {
                when {
                    // Během rozbalování či sbalování se ťuknutí nepočítá: obě drží výšku po snímcích.
                    shrinking >= 0 || expanding?.isActive == true -> Unit
                    !expanded -> {
                        if (list != null && collapsedHeight > 0) held = collapsedHeight
                        expanded = true
                    }
                    list != null && collapsedHeight in 1 until expandedHeight -> shrinkScope.launch {
                        motion.pausePlacement(true)
                        try {
                            animate(expandedHeight.toFloat(), collapsedHeight.toFloat(), animationSpec = shrinkSpec) { value, _ ->
                                shrinking = value.roundToInt()
                            }
                        } finally {
                            // Ve stejném snímku: sbalený text má právě výšku, na kterou se zmenšilo.
                            expanded = false
                            shrinking = -1
                            motion.pausePlacement(false)
                        }
                    }
                    else -> expanded = false
                }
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
 * ve kterém obsah narostl, předá přírůstek [onRelease] — ten výšku pouští po kouscích a posouvá
 * seznam (volá se i při dalších umístěních, opakované spuštění hlídá volající). [held] se čte až
 * při rozvržení a kreslení: mění se každý snímek a nic se kvůli tomu nerekomponuje.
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

/**
 * Dokud je [height] ≥ 0, hlásí rodiči tuhle výšku (nejvýš skutečnou) a obsah zarovnaný nahoru pod
 * ní ořízne — zmenšování sbalované zprávy ([LongText]). Čte se až v rozvržení a kreslení, takže
 * průběh animace nic nerekomponuje.
 */
private fun Modifier.shrunkTo(height: () -> Int): Modifier =
    graphicsLayer { clip = height() >= 0 }
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val shrunk = height()
            layout(placeable.width, if (shrunk >= 0) shrunk.coerceAtMost(placeable.height) else placeable.height) {
                placeable.place(0, 0)
            }
        }
