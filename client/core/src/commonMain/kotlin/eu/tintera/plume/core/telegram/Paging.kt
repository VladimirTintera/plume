package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlResult

/**
 * Stránkovací smyčky nad TDLib — jednou pro všechna repository (`docs/poznatky/konverzace-pohyb.md`,
 * „Stránkování v core"). Dřív si je každé psalo samo a rozcházely se ve stropech (20, 20, 50
 * kol) i v tom, co je konec: jedna smyčka hledání neměla pojistku proti pokračování, které se
 * nehne.
 */

/** Chyba TDLib z jednoho kola: kód a hláška (do logu, ne uživateli). */
internal data class TdlFailure(val code: Int, val message: String)

/** Chyba z odpovědi TDLib, nebo `null`, když prošla. */
internal fun TdlResult<*>.failureOrNull(): TdlFailure? = (this as? TdlResult.Failure)?.let { TdlFailure(it.code, it.message) }

/**
 * Volá [round] („načti další kus": `loadSavedMessagesTopics`, `loadDirectMessagesChatTopics`,
 * `loadActiveStories`…), dokud TDLib neodpoví 404 = všechno načtené. Data takové volání
 * nevrací, jen řekne TDLib, ať pošle další kus updaty; TDLib si pamatuje, kde skončil.
 *
 * Úspěch i po [maxRounds] kolech (pojistka proti věčné smyčce, kdyby 404 nepřišlo); jiná chyba
 * než 404 je selhání.
 */
internal suspend fun loadUntilExhausted(maxRounds: Int = MAX_LOAD_ROUNDS, round: suspend () -> TdlFailure?): Result<Unit> {
    repeat(maxRounds) {
        val failure = round() ?: return@repeat
        return if (failure.code == NOT_FOUND) Result.success(Unit) else Result.failure(IllegalStateException(failure.message))
    }
    return Result.success(Unit)
}

/** Jedna stránka hledání: zprávy a odkud pokračovat (`nextFromMessageId`, nula = konec). */
internal data class SearchPage<T>(val items: List<T>, val next: Long)

/** Co stránkování přineslo: posbírané položky a chyba, na které skončilo (`null` = došlo na konec). */
internal data class Paged<T>(val items: List<T>, val failure: Throwable? = null)

/**
 * Stránkuje hledání po `nextFromMessageId` (`searchChatMessages` s filtrem: připnuté, změny fotky
 * skupiny…) od nejnovější. Konec je, když:
 * - pokračování je nula (dál nic není),
 * - stránka je prázdná, nebo pokračování se nehnulo (`next == from`) — jinak by se dotaz točil
 *   donekonečna; dřív to hlídalo jen hledání fotek skupiny, připnuté ne,
 * - došel strop stránek [maxPages] nebo položek [maxItems].
 * Chyba stránky stránkování ukončí; co se do té doby posbíralo, zůstane ([Paged.failure]).
 */
internal suspend fun <T> searchPages(
    maxPages: Int,
    maxItems: Int = Int.MAX_VALUE,
    page: suspend (from: Long) -> Result<SearchPage<T>>,
): Paged<T> {
    val items = mutableListOf<T>()
    var from = 0L
    repeat(maxPages) {
        val result = page(from).getOrElse { return Paged(items, it) }
        items += result.items
        if (result.next == 0L || result.items.isEmpty() || result.next == from || items.size >= maxItems) return Paged(items)
        from = result.next
    }
    return Paged(items)
}

/** Kde průchod historií skončil: nejstarší prošlá zpráva a jestli došel na začátek chatu. */
internal data class HistoryWalkEnd(val oldestMessageId: Long?, val reachedEnd: Boolean)

/**
 * Prochází historii od [fromMessageId] ke starším po stránkách ([page] vrací zprávy od zprávy
 * `from`), dokud nemá [maxMessages] zpráv. Každou novou stránku dostane [onPage]; [idOf] je id
 * zprávy. Jedno pravidlo pro počty po dnech v kalendáři i pro procházení médií:
 * - **co už bylo, se nepočítá znovu** — stránka začíná zprávou `from` (nebo za ní) a TDLib smí
 *   vrátit méně, než se chtělo;
 * - **prázdná stránka**: lokální databáze ([onlyLocal]) řekne „nic" hned a napořád, ze serveru se
 *   zkusí ještě jednou ([EMPTY_PAGE_ATTEMPTS]), než se vezme jako začátek chatu;
 * - [skipFrom]: zprávu [fromMessageId] samotnou nepočítat (navazuje se na předchozí úsek);
 *   [counted] — kolik zpráv už se počítá dopředu (přečtená zvlášť).
 */
internal suspend fun <M> walkOlderHistory(
    fromMessageId: Long,
    skipFrom: Boolean,
    onlyLocal: Boolean,
    maxMessages: Int,
    counted: Int = 0,
    idOf: (M) -> Long,
    page: suspend (from: Long) -> List<M>,
    onPage: suspend (List<M>) -> Unit,
): HistoryWalkEnd {
    var from = fromMessageId
    val seen = HashSet<Long>().apply { if (fromMessageId != 0L && skipFrom) add(fromMessageId) }
    var walked = counted
    var oldest: Long? = null
    var idle = 0
    while (walked < maxMessages) {
        val fresh = page(from).filter { seen.add(idOf(it)) }
        if (fresh.isEmpty()) {
            if (onlyLocal || ++idle >= EMPTY_PAGE_ATTEMPTS) return HistoryWalkEnd(oldest, reachedEnd = true)
            continue
        }
        idle = 0
        walked += fresh.size
        onPage(fresh)
        val last = fresh.minOf(idOf)
        oldest = last
        from = last
    }
    return HistoryWalkEnd(oldest, reachedEnd = false)
}

/** Kolik kol „načti další kus" nejvýš — pojistka, kdyby TDLib 404 nikdy nevrátil. */
internal const val MAX_LOAD_ROUNDS = 50

/** Kolikrát zkusit prázdnou stránku ze serveru, než se vezme jako začátek chatu. */
internal const val EMPTY_PAGE_ATTEMPTS = 2

private const val NOT_FOUND = 404
