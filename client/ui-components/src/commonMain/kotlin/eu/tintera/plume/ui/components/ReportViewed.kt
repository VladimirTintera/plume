package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

/**
 * Hlášení zhlédnutých zpráv z líného seznamu — JEDNO načasování pro konverzaci na telefonu,
 * televizi i hodinkách (feed kanálu a komentáře na televizi taky). Co z viditelného se hlásí,
 * rozhoduje `viewedMessageIds` z `core`; tady je jen KDY.
 *
 * [visibleKeys] jsou klíče viditelných položek (každý klient má jiný seznam, tak je dává
 * volající); klíč, který není `Long` (předěl dne, hlavička), se vynechá. Odpočet [debounceMs]
 * čeká, až se posun uklidní — jinak by při rychlém průletu odešla jedna žádost na každý snímek.
 *
 * - **Klíč, ne index.** Index do seznamu zpráv nesedí, jakmile před zprávami stojí cokoli
 *   jiného (reklama, předěl) — hlásily by se zprávy, které uživatel neviděl.
 * - **Efekt nezávisí na zprávách**, jen na [trigger]: s nimi by se restartoval při každé nové
 *   zprávě a v živém chatu se odpočet nemusel dopočítat vůbec.
 * - **[trigger] vyvolá hlášení i beze změny viditelných položek**: reakce na zprávu, která už
 *   je vidět (`unreadMarkedIds`), nebo skok, po kterém zůstalo všechno na obrazovce. Bez toho
 *   by nepřečtená reakce visela, dokud uživatel nezaroluje.
 */
@OptIn(FlowPreview::class)
@Composable
fun ReportViewed(
    visibleKeys: () -> List<Any?>,
    onViewed: (Set<Long>) -> Unit,
    trigger: () -> Any? = { null },
    debounceMs: Long = VIEWED_DEBOUNCE_MS,
) {
    val currentKeys by rememberUpdatedState(visibleKeys)
    val currentTrigger by rememberUpdatedState(trigger)
    val report by rememberUpdatedState(onViewed)
    LaunchedEffect(Unit) {
        snapshotFlow { currentKeys().filterIsInstance<Long>().toSet() to currentTrigger() }
            .debounce(debounceMs)
            .collect { (keys, _) -> if (keys.isNotEmpty()) report(keys) }
    }
}

/** Jak dlouho musí seznam stát, než se viditelné zprávy ohlásí jako zhlédnuté. */
const val VIEWED_DEBOUNCE_MS = 400L
