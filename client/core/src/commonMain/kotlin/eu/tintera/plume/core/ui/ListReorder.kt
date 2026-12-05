package eu.tintera.plume.core.ui

/**
 * Seznam s položkou klíče [fromKey] přesunutou na místo položky [toKey] (ostatní se posunou) —
 * přeskládání tahem (připnuté chaty, připnutá témata Uložených zpráv). Neznámý klíč nechá seznam,
 * jak je: tah mohl skončit nad položkou, která mezitím zmizela.
 */
fun <T, K> List<T>.movedByKey(fromKey: K, toKey: K, key: (T) -> K): List<T> {
    val from = indexOfFirst { key(it) == fromKey }
    val to = indexOfFirst { key(it) == toKey }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Pořadí připnutých k odeslání (`setPinnedChats`, `setPinnedSavedMessagesTopics`). TDLib bere
 * seznam jako NOVÝ STAV připnutých: co v něm chybí, odepne, a co je navíc, připne. Mezitím se
 * ale připnuté mohly změnit jinde (jiné zařízení), takže se skládané pořadí [reordered] srovná
 * s tím, co je připnuté TEĎ ([current]): odepnuté vypadnou, nově připnuté zůstanou připnuté
 * a jdou nahoru, kam je dává i server.
 */
fun <K> pinnedOrderToSend(reordered: List<K>, current: List<K>): List<K> {
    val kept = reordered.filter { it in current }
    return current.filterNot { it in kept } + kept
}
