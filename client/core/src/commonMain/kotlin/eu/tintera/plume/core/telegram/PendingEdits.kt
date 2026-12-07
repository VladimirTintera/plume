package eu.tintera.plume.core.telegram

/**
 * Úpravy položek, které ještě nejsou známé — použijí se hned po prvním zápisu položky
 * ([applyTo]), v pořadí, v jakém přišly.
 *
 * **Proč se úprava neznámého chatu nesmí zahodit.** Chat se do seznamu zapisuje ze SNÍMKU
 * (`UpdateNewChat`, `getChat`) a snímek známý chat nepřepíše, jen doplní neznámý — jinak by
 * starší snímek vrátil smazaný chat nebo přečtený označil za nepřečtený (viz „Akce nad chatem"
 * v `docs/poznatky/seznam-chatu.md`). Snímky mají ale různé stáří: `UpdateNewChat` přijde při
 * startu často ještě bez poslední zprávy a `UpdateChatLastMessage` za ním. Když se update
 * zpracoval dřív, než byl chat zapsaný, zahodil se — a vyhrál-li zápis ze `UpdateNewChat`,
 * zůstal chat v seznamu bez poslední zprávy a času. Dřív to schovávalo načtení z lokální
 * databáze, které známé chaty přepisovalo celé.
 *
 * Každý update, který se k chatu vztahuje, přijde po `UpdateNewChat` (to TDLib posílá jako
 * první), takže snímek + všechny úpravy v pořadí dají aktuální stav, ať doběhly kdykoli.
 * Úpravy jen nastavují hodnoty z updatu, takže jejich použití na novější snímek nic nerozbije.
 *
 * Strop [maxKeys] a [maxPerKey]: úpravy chodí i pro id, ke kterým chat nikdy nebude (dostupnost
 * uživatele bez chatu), a nesmějí se hromadit donekonečna. Nejstarší jdou pryč první. Volat
 * pod zámkem toho, kdo položky drží.
 */
internal class PendingEdits<K, V>(private val maxKeys: Int, private val maxPerKey: Int) {
    private val pending = LinkedHashMap<K, ArrayDeque<(V) -> V>>()

    fun add(key: K, transform: (V) -> V) {
        val edits = pending.getOrPut(key) { ArrayDeque() }
        edits.addLast(transform)
        if (edits.size > maxPerKey) edits.removeFirst()
        if (pending.size > maxKeys) pending.remove(pending.keys.first())
    }

    /** [value] s čekajícími úpravami pro [key]; úpravy se tím spotřebují. */
    fun applyTo(key: K, value: V): V = pending.remove(key)?.fold(value) { acc, edit -> edit(acc) } ?: value

    fun clear() = pending.clear()
}
