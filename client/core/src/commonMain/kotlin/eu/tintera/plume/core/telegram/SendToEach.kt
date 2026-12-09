package eu.tintera.plume.core.telegram

/**
 * Pošle totéž do víc chatů ([targets]) a vrátí ty, kam to nedorazilo, v pořadí výběru.
 *
 * - **Postupně, ne souběžně**: pořadí zpráv v cílech zůstane dané a server nedostane deset
 *   přeposlání naráz.
 * - **Selhání jednoho cíle ostatní nezastaví** — co odešlo, odešlo. Volající podle vráceného
 *   seznamu nechá vybrané jen cíle, kam zpráva nedorazila, a opakování je nepošle podruhé tam,
 *   kde už je.
 *
 * Přeposlání na telefonu (s komentářem a příběhem) i na televizi; dřív měl každý vlastní smyčku.
 */
suspend fun <T> sendToEach(targets: Iterable<T>, send: suspend (T) -> Result<*>): List<T> {
    val failed = mutableListOf<T>()
    for (target in targets) if (send(target).isFailure) failed += target
    return failed
}
