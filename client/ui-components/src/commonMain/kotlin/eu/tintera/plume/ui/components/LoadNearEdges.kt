package eu.tintera.plume.ui.components

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

/**
 * Dočítání líného seznamu u okraje — JEDNO pravidlo pro konverzaci na telefonu, televizi
 * i hodinkách (a feed kanálu a komentáře na televizi). Každý klient má jiný seznam (obrácený
 * `LazyColumn`, mřížka karet, `TransformingLazyColumn`), takže pozici dává volající: [visible]
 * jsou indexy viditelných položek, [itemCount] počet položek. Který okraj je „starší", ví taky
 * volající — [onNearStart] je okraj u indexu 0, [onNearEnd] u posledního.
 *
 * **Znovu se vyhodnocuje i se změnou [loaded]** (počet načtených zpráv), ne jen s pohybem
 * seznamu. Všechny tři klienty měly vlastní kopii a všechny spouštěly dočítání jen změnou
 * pozice: stránka, ze které nevznikla nová položka (feed kanálu vynechá servisní zprávy),
 * nebo zahozená stránka nechaly fokus či prst u okraje a nic dalšího se nenačetlo — feed
 * kanálu na televizi tak zůstal useknutý. Teď každá dočtená stránka okraj vyhodnotí znovu
 * a čte se dál, dokud seznam od okraje neodjede nebo historie neskončí.
 *
 * Nepovedené čtení [loaded] nezmění, takže se neopakuje dokola; zkusí se znovu s dalším
 * pohybem. Načítání volá volající (dočítá jen to, co ještě jde — konec historie, okno
 * u přítomnosti); volání čekají na sebe, další se vyhodnotí až po doběhnutí předchozího.
 */
@Composable
fun LoadNearEdges(
    ahead: Int,
    visible: () -> IntRange?,
    itemCount: () -> Int,
    loaded: () -> Int,
    onNearStart: (suspend () -> Unit)? = null,
    onNearEnd: (suspend () -> Unit)? = null,
) {
    val currentVisible by rememberUpdatedState(visible)
    val currentCount by rememberUpdatedState(itemCount)
    val currentLoaded by rememberUpdatedState(loaded)
    val start by rememberUpdatedState(onNearStart)
    val end by rememberUpdatedState(onNearEnd)
    LaunchedEffect(Unit) {
        snapshotFlow { nearEdges(currentVisible(), currentCount(), ahead) to currentLoaded() }
            .collect { (near, _) ->
                if (near.start) start?.invoke()
                if (near.end) end?.invoke()
            }
    }
}

/** Je seznam u okraje? [start] u indexu 0, [end] u posledního. */
data class NearEdges(val start: Boolean, val end: Boolean)

/**
 * Leží viditelné položky [visible] do [ahead] položek od začátku nebo od konce seznamu
 * o [itemCount] položkách? Nic viditelného (seznam se ještě nesložil) = ani jeden okraj.
 */
fun nearEdges(visible: IntRange?, itemCount: Int, ahead: Int): NearEdges {
    if (visible == null || visible.isEmpty() || itemCount == 0) return NearEdges(start = false, end = false)
    return NearEdges(start = visible.first < ahead, end = visible.last >= itemCount - ahead)
}

/** Indexy viditelných položek seznamu pro [LoadNearEdges]; `null`, dokud se nesložil. */
fun LazyListLayoutInfo.visibleIndices(): IntRange? =
    visibleItemsInfo.takeIf { it.isNotEmpty() }?.let { it.first().index..it.last().index }

/** Indexy viditelných karet mřížky pro [LoadNearEdges]; `null`, dokud se nesložila. */
fun LazyGridLayoutInfo.visibleIndices(): IntRange? =
    visibleItemsInfo.takeIf { it.isNotEmpty() }?.let { it.first().index..it.last().index }
