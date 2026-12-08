package eu.tintera.plume.core.telegram

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Zprávy otevřeného chatu pro klienty nad `:client:core` (televize, hodinky): historie od
 * nejstarší, živé změny od TDLib (nové, upravené, smazané, potvrzené odeslané, reakce),
 * ukazatel přečtení protějškem, dočítání starší historie a citované zprávy, které v načtené
 * historii nejsou. Obě aplikace ji měly jako kopii, která se při každé opravě rozcházela.
 *
 * Kdo ji drží (stav v kompozici na televizi, ViewModel na hodinkách), rozhoduje vlastník —
 * podle toho, jak dlouho má chat zůstat otevřený; zavírá ho taky vlastník (`closeChat`).
 * Stav je ve snapshotech Compose, takže ho obrazovka čte přímo.
 *
 * - [acceptsNew] — přidávat živé nové zprávy (televize v okně uprostřed historie ne: stály by
 *   za mezerou).
 * - [onConfirmed] — odeslaná zpráva dostala od serveru jiné id (televize drží klíč položky).
 * - [onChatInfo] — údaje o chatu (práva psát).
 */
class LiveConversation(
    val chatId: Long,
    private val conversations: ConversationRepository,
    private val pageSize: Int,
    logTag: String,
    private val acceptsNew: () -> Boolean = { true },
    private val onConfirmed: (oldId: Long, newId: Long) -> Unit = { _, _ -> },
    private val onChatInfo: (ChatInfo) -> Unit = {},
) {
    private val logger = Logger.withTag(logTag)

    /** Načtené zprávy vzestupně podle id; `null`, dokud nepřijde první stránka. */
    var messages by mutableStateOf<List<ChatMessage>?>(null)
        private set

    /** První stránka historie se nenačetla. */
    var failed by mutableStateOf(false)
        private set

    /** Běží dočítání starší historie ([loadOlder]). */
    var loadingOlder by mutableStateOf(false)
        private set
    private var historyEnd = false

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

    /**
     * Smazané zprávy. Smazání, nová zpráva, potvrzení odeslání i stránka historie běží každé
     * zvlášť a pořadí mezi nimi neplatí: co doběhlo až po smazání, vrátilo smazanou zprávu do
     * seznamu (i smazání před první stránkou, kdy ještě nebylo z čeho mazat). Id se po smazání
     * znovu nepoužije, takže stačí si ho pamatovat a nic s ním do seznamu nepustit ([kept]).
     */
    private var deletedIds = emptySet<Long>()

    /**
     * Úpravy zpráv, které v seznamu ještě nejsou. Nová zpráva a úprava jdou různými odběry; když
     * úprava (čte zprávu znovu, je novější) doběhne první, nová zpráva by ji přepsala původním
     * textem. Nová zpráva si ji odtud vezme. Drží se jen posledních pár.
     */
    private val earlyEdits = LinkedHashMap<Long, ChatMessage>()

    private fun List<ChatMessage>.kept(): List<ChatMessage> =
        if (deletedIds.isEmpty()) this else filterNot { it.id in deletedIds }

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
                if (!acceptsNew()) return@collect
                // `updateNewMessage` je u zprávy první update; co už v seznamu je, je novější.
                if (messages?.any { it.id == message.id } != true) upsert(earlyEdits.remove(message.id) ?: message)
                if (!message.isOutgoing) conversations.markRead(chatId, listOf(message.id))
            }
        }
        scope.launch {
            conversations.editedMessages(chatId).collect { edited ->
                if (messages?.any { it.id == edited.id } == true) {
                    messages = messages?.map { if (it.id == edited.id) edited else it }
                } else {
                    earlyEdits[edited.id] = edited
                    if (earlyEdits.size > EARLY_EDITS) earlyEdits.remove(earlyEdits.keys.first())
                }
            }
        }
        scope.launch {
            conversations.deletedMessages(chatId).collect { ids ->
                deletedIds = deletedIds + ids
                messages = messages?.kept()
            }
        }
        scope.launch {
            conversations.interactionUpdates(chatId).collect { change ->
                messages = messages?.map { if (it.id == change.messageId) it.copy(reactions = change.reactions) else it }
            }
        }
        scope.launch {
            // TDLib po potvrzení zprávě změní id: dočasnou je potřeba nahradit, ne aktualizovat.
            conversations.sentMessageUpdates(chatId).collect { update ->
                val (oldId, message) = when (update) {
                    is SentMessageUpdate.Succeeded -> update.oldMessageId to update.message
                    is SentMessageUpdate.Failed -> update.oldMessageId to update.message
                }
                onConfirmed(oldId, message.id)
                messages = (messages.orEmpty().filterNot { it.id == oldId || it.id == message.id } + message).kept().sortedBy { it.id }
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
     * První stránka od nejnovější zprávy, sloučená s tím, co mezitím přišlo živě; načtené se
     * hlásí jako přečtené. Nenačtená = [failed].
     */
    suspend fun loadLatest() {
        loadHistory()
            .onSuccess { loaded ->
                messages = (loaded + messages.orEmpty()).distinctBy { it.id }.kept().sortedBy { it.id }
                if (loaded.isNotEmpty()) conversations.markRead(chatId, loaded.map { it.id })
            }
            .onFailure {
                logger.w(it) { "Historie chatu $chatId se nenačetla." }
                failed = true
            }
    }

    /**
     * Dočte stránku starších zpráv od nejstarší načtené (odeslaná, ještě nepotvrzená zpráva má
     * dočasné id, od ní se nečte); prázdná stránka = začátek chatu.
     *
     * **Potvrzená vlastní zpráva má `sendState = Sent`, ne `null`** — `null` mají jen cizí. Dokud
     * se hledala zpráva s `null`, chat, kde je celá první stránka vlastní (vlastní kanál, Uložené
     * zprávy), se za ni nikdy nedočetl: zprávu nenašel a vrátil se bez jediného volání.
     *
     * Příznak [loadingOlder] se vrací i při zrušení (`finally`): zrušené dočítání uprostřed
     * čtení by ho jinak nechalo nastavené a starší historie by se už nikdy nedočetla.
     */
    suspend fun loadOlder() {
        val oldest = messages?.firstOrNull { it.sendState.isConfirmed }?.id ?: return
        if (loadingOlder || historyEnd) return
        loadingOlder = true
        try {
            loadHistory(fromMessageId = oldest)
                .onSuccess { older ->
                    if (older.isEmpty()) historyEnd = true
                    messages = (older + messages.orEmpty()).distinctBy { it.id }.kept().sortedBy { it.id }
                }
                .onFailure { logger.w(it) { "Starší historie chatu $chatId se nenačetla." } }
        } finally {
            loadingOlder = false
        }
    }

    /**
     * Nahradí načtenou historii oknem [window] (skok doprostřed historie, návrat na konec);
     * starší historie se pak dočítá od jeho začátku.
     */
    fun showWindow(window: List<ChatMessage>) {
        historyEnd = false
        messages = window.distinctBy { it.id }.kept().sortedBy { it.id }
    }

    /** Upraví načtené zprávy na místě (reakce hned po stisku, smazané, dočtené novější). */
    fun updateMessages(transform: (List<ChatMessage>) -> List<ChatMessage>) {
        messages = messages?.let(transform)
    }

    /** Zpráva odeslaná odsud (dočasné id) nebo nově příchozí, na své místo podle id. */
    fun upsert(message: ChatMessage) {
        messages = (messages.orEmpty().filterNot { it.id == message.id } + message).kept().sortedBy { it.id }
    }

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
    suspend fun loadHistory(fromMessageId: Long = 0L): Result<List<ChatMessage>> = runCatching {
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

/** Kolik úprav zpráv, které ještě nedorazily, si [LiveConversation] pamatuje. */
private const val EARLY_EDITS = 32

/** Zpráva má id od serveru: přijatá, nebo vlastní doručená (ne odesílaná ani neodeslaná s dočasným id). */
private val SendState?.isConfirmed: Boolean get() = this == null || this == SendState.Sent
