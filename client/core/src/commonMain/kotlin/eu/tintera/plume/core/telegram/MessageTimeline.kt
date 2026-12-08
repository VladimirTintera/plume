package eu.tintera.plume.core.telegram

/**
 * Načtené zprávy otevřeného chatu a pravidla, jak do nich zapisovat — JEDNA sada pro všechny
 * klienty (telefon, desktop, iOS, televize, hodinky). Neměnná hodnota: každý zápis vrátí novou.
 *
 * Telefon (`ConversationState` ve `shared`) a televize s hodinkami (`LiveConversation`) měly
 * každý vlastní kopii a každá oprava se psala dvakrát, pokaždé jinak (smazaná zpráva vrácená
 * pozdním updatem, pozdní nová zpráva přes úpravu), nebo chyba vznikla jen v jedné kopii
 * (dočítání od vlastních zpráv). Jak to drží pohromadě: „Jedna časová osa zpráv"
 * v `docs/poznatky/konverzace-zobrazeni.md`.
 *
 * Proč pravidla vypadají, jak vypadají: odběry od TDLib (nová zpráva, úprava, smazání,
 * potvrzení odeslání) běží každý zvlášť a pořadí mezi nimi NEPLATÍ; stránka historie je snímek
 * z doby dotazu. Každý zápis proto počítá s tím, že ho jiný předběhl.
 *
 * - [messages] — od NEJNOVĚJŠÍ po nejstarší.
 * - [itemKeys] — klíč položky seznamu pro zprávy, kterým TDLib po odeslání změnil id (nové id →
 *   dočasné). Bez něj by potvrzení doručení znamenalo pro líný seznam jinou položku a bublina by
 *   problikla. Ostatní zprávy tu nejsou a klíčem je jim id ([keyOf]).
 * - [deletedIds] — smazané zprávy; nic, co doběhne později, je nevrátí. Id se po smazání znovu
 *   nepoužije, takže stačí si ho pamatovat.
 * - [earlyEdits] — úpravy zpráv, které v seznamu ještě nejsou ([withEdited]).
 * - [reachedStart] — načteno až k nejstarší zprávě chatu (prázdná stránka do minulosti).
 * - [reachedEnd] — načtené okno sahá k NEJNOVĚJŠÍ zprávě. Po skoku do historie ne: cizí nové
 *   zprávy se pak nepřidávají, za oknem by vznikla díra.
 * - [window] — pořadí načteného okna; zvedá se, když se [messages] VYMĚNÍ celé (skok, návrat
 *   k přítomnosti), ne při stránkování. Obrazovka podle něj zakládá nový stav seznamu.
 */
data class MessageTimeline(
    val messages: List<ChatMessage> = emptyList(),
    val itemKeys: Map<Long, Long> = emptyMap(),
    val deletedIds: Set<Long> = emptySet(),
    val earlyEdits: Map<Long, ChatMessage> = emptyMap(),
    val reachedStart: Boolean = false,
    val reachedEnd: Boolean = true,
    val window: Int = 0,
) {
    /** Stabilní klíč položky zprávy; přežije změnu id po odeslání. */
    fun keyOf(message: ChatMessage): Long = itemKeys[message.id] ?: message.id

    /**
     * Dotaz na starší stránku: od nejstarší načtené zprávy s id od serveru, 0 = od nejnovější.
     *
     * **Vlastní doručená zpráva má `sendState = Sent`, ne `null`** — `null` mají jen cizí.
     * `LiveConversation` hledal zprávu s `null`, a chat, kde byla celá první stránka vlastní
     * (vlastní kanál, Uložené zprávy), se tak za ni nikdy nedočetl.
     */
    fun olderPage(): PageRequest = PageRequest(window, messages.lastOrNull { it.sendState.isConfirmed }?.id ?: 0L)

    /** Dotaz na novější stránku (okno v historii); `null` = není od čeho. */
    fun newerPage(): PageRequest? = messages.firstOrNull()?.id?.let { PageRequest(window, it) }

    /**
     * Zpráva z odběru nových zpráv, nebo rozepsaná zpráva z výsledku odeslání.
     *
     * - **Rozepsanou zprávu, kterou už nahradilo potvrzení odeslání, zahodí.** Potvrzení může
     *   předběhnout samotnou zprávu; vrácená dočasná verze by měla tentýž klíč položky jako ta
     *   potvrzená a líný seznam by spadl („Key … was already used"). Proto kontrola proti
     *   HODNOTÁM [itemKeys], tedy dočasným id potvrzených zpráv.
     * - **Co už v seznamu je, nepřepíše.** `updateNewMessage` je u zprávy PRVNÍ update, takže
     *   zpráva s tímtéž id v seznamu je novější (úprava, stránka historie).
     * - **Úpravu, která přišla dřív než zpráva sama, převezme** ([earlyEdits]).
     * - **V okně uprostřed historie** se cizí zpráva zahodí (dorazí se stránkováním). Vlastní
     *   ODESÍLANÁ znamená, že uživatel chce být dole: seznam začne znovu od ní (nové [window]).
     */
    fun withNew(message: ChatMessage): MessageTimeline {
        if (message.id in itemKeys.values) return this
        val latest = earlyEdits[message.id] ?: message
        val edits = earlyEdits - message.id
        return when {
            reachedEnd -> if (messages.any { it.id == message.id }) this else copy(messages = merged(listOf(latest)), earlyEdits = edits)
            message.isOutgoing && message.sendState == SendState.Sending -> copy(
                messages = merged(listOf(latest), base = emptyList()),
                earlyEdits = edits,
                reachedStart = false,
                reachedEnd = true,
                window = window + 1,
            )
            else -> this
        }
    }

    /**
     * Upravená (nebo jinak znovu přečtená) zpráva. Je-li v seznamu, nahradí ji.
     *
     * Není-li, NEVKLÁDÁ se: zpráva mimo načtené okno by v seznamu udělala díru a dočítání by
     * pokračovalo od ní. Pamatuje se jen pro případ, že jde o novou zprávu, jejíž update ještě
     * nedorazil (posledních [EARLY_EDITS]).
     */
    fun withEdited(message: ChatMessage): MessageTimeline = when {
        message.id in deletedIds -> this
        messages.any { it.id == message.id } -> copy(messages = merged(listOf(message)))
        else -> copy(earlyEdits = (earlyEdits - message.id + (message.id to message)).latest(EARLY_EDITS))
    }

    /** Změní načtenou zprávu [messageId] (reakce, počty, nepřečtené značky); jinou nechá. */
    fun withChanged(messageId: Long, transform: (ChatMessage) -> ChatMessage): MessageTimeline =
        copy(messages = messages.map { if (it.id == messageId) transform(it) else it })

    /**
     * Potvrzení (nebo selhání) odeslání. TDLib zprávě ZMĚNÍ id, takže ji nestačí aktualizovat —
     * původní se musí odebrat, jinak by tam byla dvakrát. Klíč položky zůstává PŮVODNÍ
     * ([itemKeys]).
     */
    fun withSent(oldId: Long, message: ChatMessage): MessageTimeline = copy(
        messages = merged(listOf(message), base = messages.filterNot { it.id == oldId }),
        itemKeys = itemKeys - oldId + (message.id to (itemKeys[oldId] ?: oldId)),
    )

    /** Smazané zprávy zmizí a už se nevrátí ([deletedIds]). */
    fun withDeleted(ids: Collection<Long>): MessageTimeline {
        val removed = ids.toSet()
        return copy(
            messages = messages.filterNot { it.id in removed },
            itemKeys = itemKeys - removed,
            deletedIds = deletedIds + removed,
            earlyEdits = earlyEdits - removed,
        )
    }

    /**
     * Okno kolem zprávy (skok do historie). Nahradí, co bylo načtené — mezi starým a novým
     * oknem by jinak zůstala díra. O obou koncích se neví nic, zjistí se stránkováním.
     */
    fun withWindow(page: List<ChatMessage>): MessageTimeline =
        copy(messages = merged(page, base = emptyList()), reachedStart = false, reachedEnd = false, window = window + 1)

    /**
     * Nejnovější stránka místo čehokoli načteného (otevření chatu, návrat z okna k přítomnosti).
     * Prázdná stránka = prázdný chat.
     */
    fun withLatest(page: List<ChatMessage>): MessageTimeline =
        copy(messages = merged(page, base = emptyList()), reachedStart = page.isEmpty(), reachedEnd = true, window = window + 1)

    /**
     * Prázdný seznam od přítomnosti v novém okně: návrat z okna v historii k nejnovějším zprávám
     * (tlačítko „dolů" na telefonu), než dorazí první stránka. Dostránkovat se k přítomnosti
     * by znamenalo načíst všechno mezi.
     */
    fun cleared(): MessageTimeline = copy(messages = emptyList(), reachedStart = false, reachedEnd = true, window = window + 1)

    /**
     * Stránka novějších zpráv na dotaz [request] ([newerPage]). Stránka bez novějších zpráv
     * znamená, že okno došlo k přítomnosti.
     *
     * **Zahodí se jen stránka ze VYMĚNĚNÉHO okna** (skok jinam, odeslání z okna; [window]) —
     * jinak by se do nového seznamu vmíchala stránka ze starého. Dřív se to poznávalo podle id
     * krajní zprávy, a to bylo málo: potvrzení odeslání zprávě id změní. Po odeslání z okna
     * zbyla v seznamu jen odesílaná zpráva, starší stránka se četla od ní, server mezitím
     * zprávu potvrdil — stránka se zahodila a obrazovka, která dočítání nespustila znovu,
     * zůstala s jedinou zprávou (ověřeno na emulátoru, i před sjednocením).
     */
    fun withNewerPage(request: PageRequest, page: List<ChatMessage>): MessageTimeline {
        if (reachedEnd || request.window != window) return this
        val newer = page.filter { it.id > request.from }
        return copy(messages = merged(newer), reachedEnd = newer.isEmpty())
    }

    /**
     * Stránka starších zpráv na dotaz [request] ([olderPage]); stejná pojistka jako
     * [withNewerPage]. Prázdná stránka = začátek chatu: TDLib žádný příznak nedává.
     */
    fun withOlderPage(request: PageRequest, page: List<ChatMessage>): MessageTimeline {
        if (request.window != window) return this
        return copy(messages = merged(page), reachedStart = page.isEmpty())
    }

    /**
     * [incoming] sloučené do [base] (výchozí jsou načtené zprávy) bez smazaných. **Každý zápis
     * do seznamu jde tudy**: co doběhlo až po smazání, by jinak smazanou zprávu vrátilo.
     * Novější verze téže zprávy přebíjí starší, řazení od nejnovější.
     */
    private fun merged(incoming: List<ChatMessage>, base: List<ChatMessage> = messages): List<ChatMessage> {
        val kept = if (deletedIds.isEmpty()) incoming else incoming.filterNot { it.id in deletedIds }
        if (kept.isEmpty()) return base
        val byId = LinkedHashMap<Long, ChatMessage>(base.size + kept.size)
        base.forEach { byId[it.id] = it }
        kept.forEach { byId[it.id] = it }
        return byId.values.sortedByDescending { it.id }
    }
}

/**
 * Dotaz na stránku historie: od zprávy [from] (0 = od nejnovější), v okně [window]. Odpověď na
 * dotaz z jiného okna se zahodí ([MessageTimeline.withOlderPage]).
 */
data class PageRequest(val window: Int, val from: Long)

/** Zpráva má id od serveru: cizí, nebo vlastní doručená (ne odesílaná ani neodeslaná s dočasným id). */
internal val SendState?.isConfirmed: Boolean get() = this == null || this == SendState.Sent

/** Posledních [count] záznamů (mapa drží pořadí vložení). */
private fun <K, V> Map<K, V>.latest(count: Int): Map<K, V> =
    if (size <= count) this else entries.drop(size - count).associate { it.key to it.value }

/** Kolik úprav zpráv, které ještě nedorazily, si časová osa pamatuje. */
private const val EARLY_EDITS = 32
