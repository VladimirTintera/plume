package eu.tintera.plume.features.conversation

import androidx.compose.ui.input.key.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Odroluje tak, aby položka seděla u horní hrany, nebo na středu.
 *
 * `scrollToItem` v obráceném seznamu posadí položku ke SPODNÍ hraně, protože tam je jeho začátek.
 * U skoku na nepřečtené je to přesně naopak, než je potřeba: první nepřečtená má být nahoře
 * a nepřečtené pod ní. U citace zase patří na střed, aby bylo vidět, na co navazuje. Dorovnání se
 * počítá až ze **změřeného** layoutu, protože výška bubliny se zprávu od zprávy liší.
 *
 * Počítá se s **odsazením obsahu**. Dole je pod ním vstupní pole, takže viditelná plocha začíná
 * nad ním; dřív se horní hrana brala z celé výšky viewportu a položka zajela o výšku pole pod
 * horní okraj.
 */
internal suspend fun LazyListState.scrollToAnchor(index: Int, anchor: ScrollAnchor) {
    if (anchor == ScrollAnchor.Bottom) {
        scrollToItem(0)
        return
    }
    scrollToItem(index)

    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    // Offset roste od začátku seznamu, tedy v obráceném rozvržení odspodu nahoru. Nula je horní
    // hrana spodního odsazení, `visibleHeight` spodní hrana horního.
    val visibleHeight = info.viewportEndOffset - info.afterContentPadding
    val desired = when (anchor) {
        ScrollAnchor.Top -> visibleHeight - item.size
        ScrollAnchor.Center -> (visibleHeight - item.size) / 2
        ScrollAnchor.Bottom -> 0
    }.coerceAtLeast(0)
    scrollBy((item.offset - desired).toFloat())
}

/** O kolik položek je [index] mimo viditelnou část seznamu; 0 = je vidět. */
internal fun LazyListState.itemsAwayFrom(index: Int): Int {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return Int.MAX_VALUE
    return when {
        index < visible.first().index -> visible.first().index - index
        index > visible.last().index -> index - visible.last().index
        else -> 0
    }
}

/** Jak daleko seznam při přechodu odjede, než zmizí. */
internal val JUMP_LEAVE_DISTANCE = 96.dp

/** Z jaké vzdálenosti k nalezené zprávě sjedou sousedé (nejbližší; vzdálenější z dál). */
internal val JUMP_GATHER_DISTANCE = 56.dp

/**
 * Jako [scrollToAnchor], ale seznam k položce DOJEDE — u skoku na citaci a mezi výsledky
 * hledání je jinak vidět jen okamžité přeskočení a ztratí se, kterým směrem a jak daleko zpráva je.
 *
 * Jede se jedním pohybem s průběžně opravovaným cílem ([chase]): dokud položka není vidět,
 * míří se na odhad z průměrné výšky viditelných položek, a jakmile se rozvrhne, na její
 * skutečnou polohu. Dřív se dojelo na odhad, zastavilo a dorovnalo druhou animací, nebo
 * (cíl pořád mimo obrazovku) skočilo — seznam na půl cesty stál a pak cukl. Daleko
 * ([MAX_ANIMATED_JUMP_ITEMS]) se nedojíždí: rolování přes desítky zpráv by trvalo a nic by
 * neukázalo, a navíc by skládalo všechno mezi.
 */
internal suspend fun LazyListState.animateToAnchor(
    index: Int,
    anchor: ScrollAnchor,
    /** Index cíle v AKTUÁLNÍM seznamu. Během jízdy se mohou dotáhnout stránky a index se posune. */
    currentIndex: () -> Int,
) {
    if (layoutInfo.visibleItemsInfo.isEmpty() || itemsAwayFrom(index) > MAX_ANIMATED_JUMP_ITEMS) {
        return scrollToAnchor(index, anchor)
    }
    var lost = false
    // Bez odskoku: cíl se za jízdy zpřesňuje a pružina si nese rychlost, takže i jemný bounce
    // prostorového specu (`slowSpatialSpec`, dřív tady) přejel zprávu o kus obrazovky a vracel se.
    chase(spring(stiffness = Spring.StiffnessLow)) {
        val now = currentIndex()
        if (now < 0) null.also { lost = true } else distanceTo(now, anchor) { null }
    }
    // Cíl z načteného seznamu zmizel (smazaná zpráva) — dojede se aspoň na původní místo.
    if (lost) currentIndex().takeIf { it >= 0 }?.let { scrollToAnchor(it, anchor) }
}

/**
 * O kolik je potřeba rolovat (kladně = ke starším), aby položka [index] seděla podle [anchor].
 * Rozvržená položka se měří, jinak odhad: výšky položek mezi ([sizeAt], jinak průměr viditelných).
 * Offset roste od spodní hrany nahoru (obrácený seznam), vyšší index je výš.
 */
private fun LazyListState.distanceTo(index: Int, anchor: ScrollAnchor, sizeAt: (Int) -> Int?): Float? {
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return null
    val visibleHeight = info.viewportEndOffset - info.afterContentPadding
    fun desired(size: Int) = when (anchor) {
        ScrollAnchor.Top -> visibleHeight - size
        ScrollAnchor.Center -> (visibleHeight - size) / 2
        ScrollAnchor.Bottom -> 0
    }.coerceAtLeast(0)
    visible.firstOrNull { it.index == index }?.let { return (it.offset - desired(it.size)).toFloat() }
    val spacing = info.mainAxisItemSpacing
    val average = visible.sumOf { it.size } / visible.size
    fun size(at: Int) = (sizeAt(at) ?: average) + spacing
    val first = visible.first()
    val last = visible.last()
    val offset = if (index > last.index) {
        last.offset + last.size + spacing + (last.index + 1 until index).sumOf(::size)
    } else {
        first.offset - (index + 1..first.index).sumOf(::size)
    }
    return (offset - desired(sizeAt(index) ?: average)).toFloat()
}

/**
 * Dojede pružinou tam, kam ukazuje [remaining] (zbývající vzdálenost, `null` = konec), a cíl
 * po každém snímku přepočítá. Změní-li se (odhad se zpřesnil, položka se rozvrhla, dorostl
 * obrázek), jízda pokračuje k novému cíli se zachovanou rychlostí — bez zastavení a bez skoku.
 * Skončí i tam, kde seznam dál nejde (okraj).
 */
private suspend fun LazyListState.chase(spec: AnimationSpec<Float>, remaining: () -> Float?) {
    scroll {
        val motion = AnimationState(0f)
        var travelled = 0f
        var goal = remaining() ?: return@scroll
        while (abs(goal) >= 0.5f) {
            var moved = false
            motion.animateTo(travelled + goal, spec, sequentialAnimation = true) {
                val wanted = value - travelled
                val consumed = scrollBy(wanted)
                travelled += consumed
                val left = remaining()
                when {
                    left == null || abs(consumed - wanted) > 0.5f -> cancelAnimation()
                    abs(travelled + left - targetValue) > 1f -> {
                        goal = left
                        moved = true
                        cancelAnimation()
                    }
                }
            }
            // Bez okraje se seznam posunul o celý krok, takže `motion` stojí tam co `travelled`.
            if (!moved) break
        }
    }
}

/** Nejvýš o tolik položek se na citaci / výsledek hledání dojíždí; dál se skočí. */
internal const val MAX_ANIMATED_JUMP_ITEMS = 40

/**
 * Výšky položek, které seznam už někdy rozvrhl, podle klíče.
 *
 * Položka pod spodní hranou z `layoutInfo` vypadne, i když přes ni uživatel před chvílí
 * vyroloval nahoru. Návrat dolů ([animateScrollToBottom]) z nich spočítá přesnou vzdálenost.
 */
@Composable
internal fun rememberMeasuredSizes(listState: LazyListState): Map<Any, Int> {
    val sizes = remember(listState) { HashMap<Any, Int>() }
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo }
            .collect { visible -> visible.forEach { sizes[it.key] = it.size } }
    }
    return sizes
}

/**
 * Tlačítko „dolů": dojede k nejnovější zprávě obyčejným rolováním ([chase]), NE přes
 * `animateScrollToItem`.
 *
 * `animateScrollToItem` o pár zpráv nad spodkem skončil poskočením: seznam dojel dolů, chvíli
 * stál, pak všechny bubliny kromě nejnovější vyskočily o ~330 px nahoru a sjely zpátky
 * (`animateItem`). Spouští to jeho závěrečné `snapToItem` — na pozici, kde už seznam stojí,
 * podle zdroje Compose animátor položek záměrně NEresetuje, a seznam je v lookahead scope
 * `SharedTransitionLayout`. Že přichází až po doběhnutí rolování, ukázal záznam obrazovky
 * rozložený po snímcích; poslední krok mechanismu ověřený není. Rolování (`scrollBy`) je pro
 * seznam totéž co tah prstem a nic takového nespouští.
 *
 * Vzdálenost se skládá z výšek položek pod obrazovkou ([sizeAt], viz [rememberMeasuredSizes];
 * neznámé se odhadnou) a přepočítává se po každém snímku: dřív se jelo o pevně spočítanou
 * vzdálenost a co se mezitím změnilo (dotažený náhled, obrázek, nová zpráva), dorovnal až
 * druhý pohyb — nebo skok, když nejnovější zpráva pořád nebyla vidět. Zdaleka
 * ([MAX_ANIMATED_JUMP_ITEMS]) zůstává `animateScrollToItem`: rolovat přes desítky zpráv by je
 * všechny skládalo, a zdaleka se poskočení neukazovalo.
 */
internal suspend fun LazyListState.animateScrollToBottom(sizeAt: (index: Int) -> Int?) {
    if (firstVisibleItemIndex > MAX_ANIMATED_JUMP_ITEMS) return animateScrollToItem(0)
    // Bez odskoku: za spodní hranou seznam nepokračuje, překmit by se o ni zarazil a pružina
    // by se pak vracela nahoru.
    chase(spring(stiffness = Spring.StiffnessMediumLow)) { distanceTo(0, ScrollAnchor.Bottom, sizeAt) }
}

/**
 * Widget zprávy [messageId] změnil výšku o [changePx] a chce držet HORNÍ okraj bubliny (výchozí
 * `setResizeAnchor('top')`: bublina roste dolů). Obrácený seznam drží spodní okraj sám — zpráva
 * nad kotvou seznamu (nejspodnější viditelnou) roste nahoru —, takže se seznam posune o přírůstek
 * ve stejném snímku (`dispatchRawDelta`, kladně = obsah dolů).
 *
 * Neposouvá se, když seznam stojí dole (nejnovější zpráva celá vidět: dno drží jako u každé
 * nové zprávy, jinak by rostoucí widget zajel pod vstupní pole) a když horní okraj zprávy není
 * v okně — tam není co držet a posun by pohnul jen tím, co je vidět.
 */
internal fun LazyListState.keepWidgetTop(messageId: Long, changePx: Float) {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) return
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == messageId } ?: return
    if (item.offset + item.size > info.viewportEndOffset - info.afterContentPadding) return
    dispatchRawDelta(changePx)
}
