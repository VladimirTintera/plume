package eu.tintera.plume.core.telegram

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Zprávy otevřeného chatu pro klienty nad `:client:core` (televize, hodinky): historie, živé
 * změny od TDLib (nové, upravené, smazané, potvrzené odeslané, reakce), ukazatel přečtení
 * protějškem, dočítání starší i novější historie, okno kolem zprávy (skok doprostřed
 * historie) a citované zprávy, které v načtené historii nejsou.
 *
 * **Pravidla zápisu do seznamu jsou v [MessageTimeline]**, společné s telefonem; tady je jen
 * čtení z TDLib a odběry. Dřív tu byla vlastní kopie pravidel a televize nad ní psala ještě
 * jednu (okno, novější stránky) — viz „Jedna časová osa zpráv" v `docs/roadmap.md`.
 *
 * Kdo ji drží (stav v kompozici na televizi, ViewModel na hodinkách), rozhoduje vlastník —
 * podle toho, jak dlouho má chat zůstat otevřený; zavírá ho taky vlastník (`closeChat`).
 * Stav je ve snapshotech Compose, takže ho obrazovka čte přímo. Volá se z jednoho vlákna
 * (hlavního), zápisy do [timeline] proto nesoupeří.
 *
 * - [onChatInfo] — údaje o chatu (práva psát).
 */
class LiveConversation(
    val chatId: Long,
    private val conversations: ConversationRepository,
    private val pageSize: Int,
    logTag: String,
    private val onChatInfo: (ChatInfo) -> Unit = {},
) {
    private val logger = Logger.withTag(logTag)

    /** Načtené zprávy a pravidla zápisu; viz [MessageTimeline]. */
    var timeline by mutableStateOf(MessageTimeline())
        private set

    /**
     * Načtené zprávy vzestupně podle id (od nejstarší, jak je kreslí televize i hodinky); `null`,
     * dokud nepřijde první stránka nebo okno. Kopie [timeline] v opačném pořadí, ať obrazovka
     * nedostává při každém čtení nový seznam.
     */
    var messages by mutableStateOf<List<ChatMessage>?>(null)
        private set

    /** První stránka historie se nenačetla. */
    var failed by mutableStateOf(false)
        private set

    /** Běží dočítání starší historie ([loadOlder]). */
    var loadingOlder by mutableStateOf(false)
        private set
    private var loadingNewer = false

    /**
     * Načtené je okno uprostřed historie (skok na zprávu), ne konec: novější zprávy se dočítají
     * ([loadNewer]) a cizí nové zprávy se do okna nepřidávají — stály by za mezerou.
     */
    val hasNewer: Boolean get() = messages != null && !timeline.reachedEnd

    /** Citované zprávy, které v načtené historii nejsou (dočtené z TDLib); `null` = zpráva neexistuje. */
    var quoted by mutableStateOf<Map<Long, ChatMessage?>>(emptyMap())
        private set

    /**
     * Do které vlastní zprávy protějšek přečetl (`lastReadOutboxMessageId`): odchozí zprávy
     * s menším nebo rovným id jsou přečtené. `null`, dokud ho neznáme — s nulou na začátku
     * ukázala každá odeslaná zpráva po otevření chatu jednu fajfku a po chvíli dvě. Jen roste:
     * update a počáteční čtení můžou dorazit v libovolném pořadí.
     */
    var lastReadOutboxId by mutableStateOf<Long?>(null)
        private set

    private fun update(next: MessageTimeline, loaded: Boolean = messages != null) {
        timeline = next
        if (loaded) messages = next.messages.asReversed().toList()
    }

    private fun advanceReadOutbox(id: Long) {
        lastReadOutboxId = maxOf(lastReadOutboxId ?: id, id)
    }

    /**
     * Ohlásí chat TDLib (`openChat`) a v [scope] spustí odběry. Odebírá se DŘÍV než historie
     * ([loadLatest]), ať se nic mezi tím neztratí.
     */
    suspend fun subscribe(scope: CoroutineScope) {
        conversations.openChat(chatId)
        scope.launch {
            conversations.newMessages(chatId).collect { message ->
                update(timeline.withNew(message))
                // Do okna v historii cizí zpráva nepatří (nepřidá se), takže se ani nečte.
                if (!message.isOutgoing && timeline.messages.any { it.id == message.id }) conversations.markRead(chatId, listOf(message.id))
            }
        }
        scope.launch { conversations.editedMessages(chatId).collect { update(timeline.withEdited(it)) } }
        scope.launch { conversations.deletedMessages(chatId).collect { update(timeline.withDeleted(it)) } }
        scope.launch {
            conversations.interactionUpdates(chatId).collect { change ->
                update(timeline.withChanged(change.messageId) { it.copy(reactions = change.reactions) })
            }
        }
        scope.launch {
            // TDLib po potvrzení zprávě změní id: dočasnou je potřeba nahradit, ne aktualizovat.
            conversations.sentMessageUpdates(chatId).collect { sent ->
                val (oldId, message) = when (sent) {
                    is SentMessageUpdate.Succeeded -> sent.oldMessageId to sent.message
                    is SentMessageUpdate.Failed -> sent.oldMessageId to sent.message
                }
                update(timeline.withSent(oldId, message))
            }
        }
        scope.launch { conversations.readOutboxUpdates(chatId).collect(::advanceReadOutbox) }
        // Ukazatel samotný napřed: `chatInfo` skládá řadu dotazů a historie by ho předběhla.
        scope.launch { conversations.lastReadOutboxMessageId(chatId).onSuccess(::advanceReadOutbox) }
        scope.launch {
            conversations.chatInfo(chatId)
                .onSuccess {
                    advanceReadOutbox(it.lastReadOutboxMessageId)
                    onChatInfo(it)
                }
                .onFailure { logger.w(it) { "Údaje chatu $chatId se nenačetly." } }
        }
        // Citace odpovědi bere zprávu z načtené historie; co v ní není, dočte jednou z TDLib.
        scope.launch {
            snapshotFlow { messages }.collect { loaded -> fetchMissingQuotes(loaded.orEmpty()) }
        }
    }

    /**
     * První stránka od nejnovější zprávy, sloučená s tím, co mezitím přišlo živě (je to stránka
     * „starších" od prázdného seznamu); načtené se hlásí jako přečtené. Nenačtená = [failed].
     */
    suspend fun loadLatest() {
        val request = timeline.olderPage()
        loadHistory(request.from)
            .onSuccess { loaded ->
                update(timeline.withOlderPage(request, loaded), loaded = true)
                if (loaded.isNotEmpty()) conversations.markRead(chatId, loaded.map { it.id })
            }
            .onFailure {
                logger.w(it) { "Historie chatu $chatId se nenačetla." }
                failed = true
            }
    }

    /**
     * Dočte stránku starších zpráv ([MessageTimeline.olderPage]); prázdná stránka = začátek chatu.
     *
     * Příznak [loadingOlder] se vrací i při zrušení (`finally`): zrušené dočítání uprostřed
     * čtení by ho jinak nechalo nastavené a starší historie by se už nikdy nedočetla.
     */
    suspend fun loadOlder() {
        if (messages == null || loadingOlder || timeline.reachedStart) return
        val request = timeline.olderPage()
        loadingOlder = true
        try {
            loadHistory(fromMessageId = request.from)
                .onSuccess { older -> update(timeline.withOlderPage(request, older)) }
                .onFailure { logger.w(it) { "Starší historie chatu $chatId se nenačetla." } }
        } finally {
            loadingOlder = false
        }
    }

    /**
     * Dočte stránku novějších zpráv za nejnovější načtenou (jen v okně uprostřed historie,
     * [hasNewer]). Nic nového = okno došlo k přítomnosti a od té chvíle se přidávají i živé nové
     * zprávy. Dočtené se hlásí jako přečtené.
     */
    suspend fun loadNewer() {
        if (!hasNewer || loadingNewer) return
        val request = timeline.newerPage() ?: return
        loadingNewer = true
        try {
            // `fromMessageId` je ve výsledku taky (záporný posun), `withNewerPage` ji odfiltruje.
            conversations.history(chatId, fromMessageId = request.from, limit = pageSize, offset = -(pageSize - 1))
                .onSuccess { page ->
                    update(timeline.withNewerPage(request, page))
                    val newer = page.filter { it.id > request.from }
                    if (newer.isNotEmpty()) conversations.markRead(chatId, newer.map { it.id })
                }
                .onFailure { logger.w(it) { "Novější historie chatu $chatId se nenačetla." } }
        } finally {
            loadingNewer = false
        }
    }

    /**
     * Nahradí načtenou historii oknem kolem zprávy [messageId] (polovina starších, polovina
     * novějších); starší i novější se pak dočítají od jeho krajů. Zpráva, která už není
     * (smazaná), v okně chybí — aspoň se ukáže okolí. Vrací, jestli se okno načetlo.
     */
    suspend fun loadAround(messageId: Long): Boolean {
        val window = conversations.history(chatId, fromMessageId = messageId, limit = pageSize, offset = -(pageSize / 2))
            .onFailure { logger.w(it) { "Okno historie chatu $chatId kolem zprávy $messageId se nenačetlo." } }
            .getOrNull() ?: return false
        update(timeline.withWindow(window), loaded = true)
        if (window.isNotEmpty()) conversations.markRead(chatId, window.map { it.id })
        return true
    }

    /**
     * Zpráva odeslaná odsud (dočasné id, výsledek odeslání), viz [MessageTimeline.withNew]:
     * z okna v historii vrátí seznam k přítomnosti, starší se pak dočtou.
     */
    fun add(message: ChatMessage) = update(timeline.withNew(message))

    /** Změní načtenou zprávu [messageId] hned v zobrazení (reakce po stisku, než ji potvrdí server). */
    fun change(messageId: Long, transform: (ChatMessage) -> ChatMessage) = update(timeline.withChanged(messageId, transform))

    /** Smazané zprávy zmizí hned, ne až s updatem od TDLib. */
    fun delete(ids: Collection<Long>) = update(timeline.withDeleted(ids))

    /** Citovaná zpráva [id]: z načtené historie, nebo dočtená. */
    fun quote(id: Long): ChatMessage? = messages?.firstOrNull { it.id == id } ?: quoted[id]

    private suspend fun fetchMissingQuotes(loaded: List<ChatMessage>) {
        val missing = loaded.mapNotNull { it.replyToMessageId }
            .filter { id -> id !in quoted && loaded.none { it.id == id } }
            .distinct()
        if (missing.isEmpty()) return
        quoted = quoted + missing.associateWith { id -> conversations.message(chatId, id).getOrNull() }
    }

    /**
     * [pageSize] zpráv starších než [fromMessageId] (0 = nejnovější). `getChatHistory` vrací TDLib
     * často jen to, co má v lokální databázi (klidně jednu zprávu), takže se dočítá od nejstarší,
     * dokud stránka není plná nebo historie neskončí.
     */
    private suspend fun loadHistory(fromMessageId: Long = 0L): Result<List<ChatMessage>> = runCatching {
        val loaded = mutableListOf<ChatMessage>()
        var from = fromMessageId
        repeat(3) {
            if (loaded.size >= pageSize) return@runCatching loaded
            val page = conversations.history(chatId, fromMessageId = from, limit = pageSize - loaded.size).getOrThrow()
                .filterNot { message -> loaded.any { it.id == message.id } }
            if (page.isEmpty()) return@runCatching loaded
            loaded += page
            from = loaded.minOf { it.id }
        }
        loaded
    }
}
