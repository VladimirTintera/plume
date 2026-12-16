package eu.tintera.plume.ui.model

/**
 * Kam si hledání ukládá naposledy hledané výrazy ([ChatSearch], sekce „Hledané výrazy" pod
 * prázdným dotazem). **Jen v zařízení** — Telegram historii dotazů nevede (TDLib si pamatuje
 * jen nalezené chaty a hashtagy z veřejných příspěvků) a mezi zařízeními se nepřenáší.
 *
 * Úložiště jen drží seznam; co do něj patří a v jakém pořadí, rozhoduje [withQuery] ve
 * společné vrstvě, ať se telefon, televize a hodinky neliší. Platforma bez úložiště historii
 * nepředá a sekce se neukáže.
 */
interface SearchQueryHistory {
    /** Uložené výrazy, nejnovější první. */
    suspend fun queries(): List<String>

    /** Zapíše celý seznam; vrátí se, až je zapsaný (návrhy se hned potom čtou znovu). */
    suspend fun setQueries(queries: List<String>)
}

/** Kolik výrazů se pamatuje; starší vypadnou. */
const val MAX_SEARCH_QUERIES = 6

/**
 * Historie po hledání [query]: výraz jde na začátek, stejný výraz bez ohledu na velikost písmen
 * a mezery kolem se nezdvojí (zůstane nová podoba), nejstarší nad [MAX_SEARCH_QUERIES] vypadnou.
 *
 * Nezapisuje se prázdný dotaz ani hashtag — hledané hashtagy vede Telegram sám (sekce
 * „Hledané hashtagy", `getSearchedForTags`) a stejný tag by byl ve dvou sekcích.
 */
fun withQuery(history: List<String>, query: String): List<String> {
    val trimmed = query.trim()
    if (!rememberable(trimmed)) return history
    return (listOf(trimmed) + history.filterNot { it.equals(trimmed, ignoreCase = true) }).take(MAX_SEARCH_QUERIES)
}

/** Historie bez výrazu [query] (křížek u řádku). */
fun withoutQuery(history: List<String>, query: String): List<String> =
    history.filterNot { it.equals(query.trim(), ignoreCase = true) }

private fun rememberable(query: String): Boolean = query.isNotEmpty() && !isHashtagQuery(query)
