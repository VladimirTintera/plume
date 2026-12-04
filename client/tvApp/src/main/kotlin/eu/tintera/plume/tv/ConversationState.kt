package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import eu.tintera.plume.ui.model.toggled
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.LiveConversation
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.ReactionDetail
import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.core.telegram.afterEdit
import eu.tintera.plume.core.telegram.composedFormatsOf
import eu.tintera.plume.core.telegram.ThreadConversationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

private val logger = Logger.withTag("TvConversation")

/** Kolik zpráv se načte při otevření a při každém dočtení. */
private const val PAGE = 40

/**
 * Stav otevřené konverzace: zprávy od nejstarší, dočítání starší historie a živé změny od TDLib.
 *
 * **V kompozici, ne ve ViewModelu**: konverzace je na televizi jediná obrazovka nad seznamem
 * a z kompozice odchází jen zavřením. ViewModel by žil v úložišti aktivity i po zavření chatu
 * a chat by se TDLib nikdy neodhlásil (`closeChat`).
 */
class ConversationState(val chatId: Long, private val conversations: ConversationRepository) {
    private val live = LiveConversation(
        chatId = chatId,
        conversations = conversations,
        pageSize = PAGE,
        logTag = "TvConversation",
        acceptsNew = { !hasNewer },
        onConfirmed = { oldId, newId -> itemKeys = itemKeys + (newId to keyOf(oldId)) },
        onChatInfo = { canWrite = it.writeAccess == WriteAccess.Allowed },
    )

    val messages: List<ChatMessage>? get() = live.messages

    /** Citované zprávy, které v načtené historii nejsou (dočtené z TDLib); `null` = zpráva neexistuje. */
    val quoted: Map<Long, ChatMessage?> get() = live.quoted

    /** Smí se do chatu psát (odpovídat)? Kanál ne, diskusní skupina a soukromý chat ano. */
    var canWrite by mutableStateOf(false)
        private set

    /** Nenačetla se historie: první stránka, nebo okno kolem zprávy, na kterou se chat otevřel. */
    val failed: Boolean get() = live.failed || windowFailed
    private var windowFailed by mutableStateOf(false)

    /**
     * Do které vlastní zprávy protějšek přečetl; `null`, dokud ho neznáme — pak „odesláno" ani
     * „přečteno" nekreslíme (pravidlo `delivery` z `:client:ui-model`, jako telefon a hodinky).
     */
    val lastReadOutboxMessageId: Long? get() = live.lastReadOutboxId

    /**
     * Kolik zpráv se odeslalo z televize. Na změnu se fokus přesune na novou zprávu — jen na tu
     * odeslanou odsud: zpráva z telefonu téhož účtu by jinak odrolovala čtení starší historie.
     */
    var sentCount by mutableIntStateOf(0)
        private set

    /**
     * Klíč položky seznamu u potvrzených zpráv: skutečné id → dočasné, pod kterým zpráva do
     * seznamu přišla. TDLib po potvrzení odeslané zprávě ZMĚNÍ id; s klíčem podle id by položka
     * zmizela a vznikla nová, fokus z ní odskočil na starší zprávu a seznam ztratil kotvu
     * (tentýž `itemKeys` jako konverzace na telefonu).
     */
    var itemKeys by mutableStateOf<Map<Long, Long>>(emptyMap())
        private set

    /** Klíč položky seznamu pro zprávu [id] (viz [itemKeys]). */
    fun keyOf(id: Long): Long = itemKeys[id] ?: id

    /**
     * Načtené je okno uprostřed historie (skok na zprávu), ne konec: novější zprávy se dočítají,
     * jak se fokus blíží spodku ([loadNewer]), a živé nové zprávy se do okna nepřidávají —
     * stály by za mezerou v historii.
     */
    var hasNewer by mutableStateOf(false)
        private set

    /**
     * Zpráva, na kterou má konverzace skočit (fokus a posun), s pořadím žádosti — týž cíl
     * dvakrát po sobě musí skočit znovu. Obrazovka ho spotřebuje ([consumeJump]).
     */
    var jump by mutableStateOf<JumpRequest?>(null)
        private set
    private var jumps = 0

    private var loadingNewer = false

    /**
     * Odběry a první stránka; běží, dokud je konverzace v kompozici. S [startAt] se místo konce
     * historie načte okno kolem té zprávy a konverzace na ni skočí (hledání, Rozkoukaná videa).
     */
    suspend fun run(startAt: Long? = null) = coroutineScope {
        // Nové zprávy v okně uprostřed historie se nepřidávají (`acceptsNew`): stály by za
        // mezerou, přijdou s dočtením.
        live.subscribe(this)
        if (startAt != null) loadAround(startAt) else live.loadLatest()
    }

    /**
     * Skok na zprávu [messageId]: když je načtená, jen fokus; jinak se historie nahradí oknem
     * kolem ní (polovina starších, polovina novějších).
     */
    suspend fun jumpTo(messageId: Long) {
        if (messages?.any { it.id == messageId } == true) {
            jump = JumpRequest(messageId, ++jumps)
            return
        }
        loadAround(messageId)
    }

    fun consumeJump() {
        jump = null
    }

    private suspend fun loadAround(messageId: Long) {
        // Starší polovina od zprávy (ta sama je v ní) a novější polovina záporným posunem.
        val window = conversations.history(chatId, fromMessageId = messageId, limit = PAGE, offset = -(PAGE / 2))
            .onFailure { logger.w(it) { "Okno historie chatu $chatId kolem zprávy $messageId se nenačetlo." } }
            .getOrNull()
        if (window == null) {
            if (messages == null) windowFailed = true
            return
        }
        // Zpráva, která už není (smazaná), okno nemá: aspoň se ukáže okolí.
        hasNewer = true
        live.showWindow(window)
        if (window.isNotEmpty()) conversations.markRead(chatId, window.map { it.id })
        jump = JumpRequest(messageId, ++jumps)
    }

    /**
     * Dočte [PAGE] novějších zpráv za nejnovější načtenou (jen v okně uprostřed historie).
     * Nic nového = jsme u konce a od té chvíle se přidávají i živé nové zprávy.
     */
    suspend fun loadNewer() {
        val newest = messages?.lastOrNull()?.id ?: return
        if (!hasNewer || loadingNewer) return
        loadingNewer = true
        conversations.history(chatId, fromMessageId = newest, limit = PAGE, offset = -(PAGE - 1))
            .onSuccess { page ->
                val newer = page.filter { it.id > newest }
                if (newer.isEmpty()) {
                    hasNewer = false
                } else {
                    live.updateMessages { (it + newer).distinctBy { message -> message.id }.sortedBy { message -> message.id } }
                    conversations.markRead(chatId, newer.map { it.id })
                }
            }
            .onFailure { logger.w(it) { "Novější historie chatu $chatId se na televizi nenačetla." } }
        loadingNewer = false
    }

    /** Konec historie místo okna uprostřed (po odeslání zprávy z okna). */
    private suspend fun loadLatest() {
        live.loadHistory().onSuccess { loaded ->
            live.showWindow(loaded)
            hasNewer = false
        }
    }

    /** Dočte [PAGE] starších zpráv od nejstarší načtené; prázdná stránka = začátek chatu. */
    suspend fun loadOlder() = live.loadOlder()

    /** Citovaná zpráva [id]: z načtené historie, nebo dočtená. */
    fun quote(id: Long): ChatMessage? = live.quote(id)

    /** Pošle text jako odpověď na [replyTo] (`null` = bez citace; ve vláknu komentářů odpoví kořeni). */
    suspend fun send(text: String, replyTo: Long?): Result<Unit> =
        conversations.send(chatId, text, replyToMessageId = replyTo)
            .onSuccess {
                // Odesláno z okna uprostřed historie: nová zpráva patří na konec, ne za mezeru.
                if (hasNewer) loadLatest()
                live.upsert(it)
                sentCount++
            }
            .onFailure { logger.w(it) { "Zpráva do chatu $chatId se z televize neodeslala." } }
            .map { }

    /**
     * Přidá nebo odebere reakci [emoji] u [message] — hned v zobrazení (odezva na ovladač nemá
     * čekat na server), potvrdí ji update interakcí od TDLib. Nepovedená se vrátí zpátky — jen
     * u téhle zprávy: celý seznam z doby před reakcí by zahodil, co mezitím přišlo.
     */
    suspend fun toggleReaction(message: ChatMessage, emoji: String) {
        val chosen = message.reactions.any { it.emoji == emoji && it.isChosen }
        applyReaction(message.id, emoji, add = !chosen)
        conversations.setReaction(chatId, message.id, emoji, add = !chosen).onFailure {
            logger.w(it) { "Reakce na zprávu ${message.id} se z televize neposlala." }
            applyReaction(message.id, emoji, add = chosen)
        }
    }

    private fun applyReaction(messageId: Long, emoji: String, add: Boolean) {
        live.updateMessages { list -> list.map { if (it.id == messageId) it.copy(reactions = it.reactions.toggled(emoji, add)) else it } }
    }

    /**
     * Požádá server o přepis hlasovky nebo kolečka [messageId]. Výsledek přijde úpravou obsahu
     * zprávy (`editedMessages`): napřed rozpracovaný, pak text nebo chyba.
     */
    suspend fun recognizeSpeech(messageId: Long): Result<Unit> =
        conversations.recognizeSpeech(chatId, messageId)
            .onFailure { logger.w(it) { "Přepis zprávy $messageId se z televize nespustil." } }

    /** Co jde se zprávou [messageId] udělat (upravit, smazat…); `null`, když se to nepodařilo zjistit. */
    suspend fun actions(messageId: Long): MessageActions? =
        conversations.messageActions(chatId, messageId)
            .onFailure { logger.w(it) { "Akce zprávy $messageId se na televizi nenačetly." } }
            .getOrNull()

    /**
     * Uloží nový text vlastní zprávy [message]: u zprávy s médiem popisek (jiné volání než text).
     * Výsledek přijde updatem úprav (`editedMessages`).
     *
     * **Formátování zůstává**: pole na televizi je holý text, takže se formátování zprávy
     * ([composedFormatsOf]) jen posune podle rozdílu starého a nového textu (`afterEdit`, tentýž
     * výpočet jako pole na telefonu) — tučné slovo zůstane tučné, i když se za něj dopíše věta.
     * Zprávu, jejíž formátování takhle nést nejde ([canEditKeepingFormat]), televize upravit
     * nenabídne; úprava by ho tiše smazala.
     */
    suspend fun edit(message: ChatMessage, text: String): Result<Unit> {
        val formats = composedFormatsOf(message.text, message.entities)?.afterEdit(message.text, text).orEmpty()
        val result = if (message.media != null) {
            conversations.editCaption(chatId, message.id, text, formats)
        } else {
            conversations.editText(chatId, message.id, text, linkPreview = message.linkPreviewOptions, formats = formats)
        }
        return result.onFailure { logger.w(it) { "Zpráva ${message.id} se z televize neupravila." } }
    }

    /**
     * Jde formátování zprávy při úpravě zachovat. Ne u zmínky jménem, data nebo vlastního emoji:
     * ty z holého textu znovu poznat nejdou a server by je po úpravě zahodil.
     */
    fun canEditKeepingFormat(message: ChatMessage): Boolean = composedFormatsOf(message.text, message.entities) != null

    /** Smaže zprávy [ids] (album celé); [revoke] = i protějšku. Zmizí hned, potvrdí je update. */
    suspend fun delete(ids: List<Long>, revoke: Boolean): Result<Unit> =
        conversations.deleteMessages(chatId, ids, revoke)
            .onSuccess { live.updateMessages { list -> list.filterNot { it.id in ids } } }
            .onFailure { logger.w(it) { "Zprávy $ids se z televize nesmazaly." } }

    /**
     * Zprávy, za které stojí [message]: u alba všechny jeho načtené zprávy, jinak jen ona —
     * mazat i přeposílat se má album celé, jinak by v bublině zůstal zbytek mřížky.
     */
    fun albumIds(message: ChatMessage): List<Long> =
        message.mediaAlbumId.takeIf { it != 0L }
            ?.let { album -> messages?.filter { it.mediaAlbumId == album }?.map { it.id } }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(message.id)

    /**
     * Přepošle [message] (album celé) do chatu [toChatId]. TDLib chce id vzestupně; v cíli zpráva
     * dorazí updaty jako každá jiná.
     */
    suspend fun forward(message: ChatMessage, toChatId: Long): Result<Unit> =
        conversations.forward(chatId, albumIds(message).sorted(), toChatId)
            .onFailure { logger.w(it) { "Zpráva ${message.id} se z televize nepřeposlala do $toChatId." } }

    /** Kdo na zprávu [messageId] reagoval a čím (jedna stránka od nejnovější reakce). */
    suspend fun reactionDetails(messageId: Long): Result<List<ReactionDetail>> =
        conversations.reactionDetails(chatId, messageId)
            .onFailure { logger.w(it) { "Kdo reagoval na zprávu $messageId, se na televizi nenačetlo." } }

    /** Emoji, která jdou u zprávy [messageId] dát. */
    suspend fun reactionChoices(messageId: Long): List<String> =
        conversations.availableReactions(chatId, messageId).getOrNull()?.emoji.orEmpty()
}

/** Žádost o skok na zprávu [messageId]; [serial] odliší dva skoky na tutéž zprávu. */
data class JumpRequest(val messageId: Long, val serial: Int)

/**
 * [ConversationState] chatu [chatId]: odběry běží s kompozicí, chat se zavře v aplikačním scope.
 * [threadRootId] zúží konverzaci na vlákno komentářů pod tímhle příspěvkem
 * (`ThreadConversationRepository` z `core`, tentýž obal jako na telefonu).
 */
@Composable
fun rememberConversationState(chatId: Long, threadRootId: Long? = null, startAt: Long? = null): ConversationState {
    val base = koinInject<ConversationRepository>()
    val conversations = remember(base, threadRootId) {
        threadRootId?.let { ThreadConversationRepository(base, it) } ?: base
    }
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val state = remember(chatId, threadRootId) { ConversationState(chatId, conversations) }
    LaunchedEffect(state) { state.run(startAt) }
    // Zavření v aplikačním scope: scope kompozice je v tu chvíli už zrušený.
    DisposableEffect(chatId) { onDispose { appScope.launch { conversations.closeChat(chatId) } } }
    return state
}

