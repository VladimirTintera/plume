package eu.tintera.plume.tv

import eu.tintera.plume.core.telegram.sendPlainText
import eu.tintera.plume.ui.model.reactionTargetId
import eu.tintera.plume.ui.model.replyQuote
import eu.tintera.plume.ui.model.albumMemberIds
import eu.tintera.plume.ui.components.LoadNearEdges
import eu.tintera.plume.ui.components.ReportViewed
import androidx.compose.runtime.Composable
import eu.tintera.plume.ui.model.toggled
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ComposedText
import eu.tintera.plume.core.telegram.StickerRepository
import eu.tintera.plume.core.telegram.composerEdit
import eu.tintera.plume.core.telegram.editToSend
import eu.tintera.plume.core.telegram.saveEdit
import eu.tintera.plume.core.url.UrlCleaner
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.LiveConversation
import eu.tintera.plume.core.telegram.MessageActions
import eu.tintera.plume.core.telegram.ReactionDetail
import eu.tintera.plume.core.telegram.afterEdit
import eu.tintera.plume.core.telegram.composedFormatsOf
import eu.tintera.plume.core.telegram.ThreadConversationRepository
import eu.tintera.plume.core.telegram.unreadMarkedIds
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
class ConversationState(
    val chatId: Long,
    private val conversations: ConversationRepository,
    chats: ChatRepository? = null,
    private val stickers: StickerRepository? = null,
) {
    private val live = LiveConversation(
        chatId = chatId,
        conversations = conversations,
        pageSize = PAGE,
        logTag = "TvConversation",
        chats = chats,
    )

    val messages: List<ChatMessage>? get() = live.messages

    /** Citované zprávy, které v načtené historii nejsou (dočtené z TDLib); `null` = zpráva neexistuje. */
    val quoted: Map<Long, ChatMessage?> get() = live.quoted

    /**
     * Smí se do chatu psát (odpovídat)? Pravidlo `canWriteTo` z `core`, jako telefon a hodinky —
     * dřív jen `writeAccess == Allowed`, bez „Přidat se" a zablokovaného protějšku.
     */
    val canWrite: Boolean get() = live.canWrite

    /**
     * Smí se v chatu posílat vlastní emoji (`canUseCustomEmoji`, jako telefon) — zpráva s nimi jde
     * upravit jen tady, jinde by je úprava zahodila ([canEdit]).
     */
    var customEmojiAllowed by mutableStateOf(false)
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
     * (`MessageTimeline.itemKeys`, tentýž jako na telefonu).
     */
    val itemKeys: Map<Long, Long> get() = live.timeline.itemKeys

    /** Klíč položky seznamu pro zprávu [id] (viz [itemKeys]). */
    fun keyOf(id: Long): Long = itemKeys[id] ?: id

    /**
     * Načtené je okno uprostřed historie (skok na zprávu), ne konec: novější zprávy se dočítají,
     * jak se fokus blíží spodku ([loadNewer]), a živé nové zprávy se do okna nepřidávají —
     * stály by za mezerou v historii.
     */
    val hasNewer: Boolean get() = live.hasNewer

    /**
     * Zpráva, na kterou má konverzace skočit (fokus a posun), s pořadím žádosti — týž cíl
     * dvakrát po sobě musí skočit znovu. Obrazovka ho spotřebuje ([consumeJump]).
     */
    var jump by mutableStateOf<JumpRequest?>(null)
        private set
    private var jumps = 0

    /**
     * Odběry a první stránka; běží, dokud je konverzace v kompozici. S [startAt] se místo konce
     * historie načte okno kolem té zprávy a konverzace na ni skočí (hledání, Rozkoukaná videa).
     */
    suspend fun run(startAt: Long? = null) = coroutineScope {
        live.subscribe(this)
        stickers?.let { repository -> launch { customEmojiAllowed = runCatching { repository.canUseCustomEmoji(chatId) }.getOrDefault(false) } }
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
        if (!live.loadAround(messageId)) {
            if (messages == null) windowFailed = true
            return
        }
        jump = JumpRequest(messageId, ++jumps)
    }

    /**
     * Ohlásí zhlédnuté zprávy z viditelných položek [visibleKeys] (klíče položek, [keyOf]);
     * volá `ReportViewed` na obrazovce, výběr je `viewedMessageIds` z `core`, jako na telefonu.
     */
    suspend fun markViewed(visibleKeys: Set<Long>) = live.markViewed(visibleKeys)

    /** Dočte novější zprávy (jen v okně uprostřed historie, [hasNewer]). */
    suspend fun loadNewer() = live.loadNewer()

    /** Dočte [PAGE] starších zpráv od nejstarší načtené; prázdná stránka = začátek chatu. */
    suspend fun loadOlder() = live.loadOlder()

    /**
     * Citace nad odpovědí [message] (`replyQuote` z ui-model, jako telefon a hodinky): z historie
     * nebo dočtená, smazaná zástupně, z jiného chatu a příběhu z `externalReply`; kořen vlákna
     * [threadRootId] ne.
     */
    fun quoteOf(message: ChatMessage, threadRootId: Long? = null): ChatMessage? =
        replyQuote(message, threadRootId, live.messages, live.quoted)

    /**
     * Pošle text jako odpověď na [replyTo] (`null` = bez citace; ve vláknu komentářů odpoví kořeni).
     * Odkazy bez sledovacích parametrů (`sendPlainText`), jako telefon ve výchozím nastavení.
     */
    suspend fun send(text: String, replyTo: Long?): Result<Unit> =
        conversations.sendPlainText(chatId, text, replyToMessageId = replyTo)
            .onSuccess {
                // Odesláno z okna uprostřed historie: seznam začne znovu od nové zprávy
                // (`MessageTimeline.withNew`) a starší se dočtou, nová nestojí za mezerou.
                live.add(it)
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
        val target = reactionMessage(message)
        val chosen = target.reactions.any { it.emoji == emoji && it.isChosen }
        applyReaction(target.id, emoji, add = !chosen)
        conversations.setReaction(chatId, target.id, emoji, add = !chosen).onFailure {
            logger.w(it) { "Reakce na zprávu ${target.id} se z televize neposlala." }
            applyReaction(target.id, emoji, add = chosen)
        }
    }

    /**
     * Zpráva, která u [message] nese reakce: u alba jeho nejstarší (`reactionTargetId`
     * z `ui-model`, tam je drží server), jinak ona sama — v aktuální podobě ze seznamu.
     */
    fun reactionMessage(message: ChatMessage): ChatMessage {
        val all = live.messages.orEmpty()
        val id = reactionTargetId(all, message.id)
        return all.firstOrNull { it.id == id } ?: message
    }

    private fun applyReaction(messageId: Long, emoji: String, add: Boolean) {
        live.change(messageId) { it.copy(reactions = it.reactions.toggled(emoji, add)) }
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
     * Uloží nový text vlastní zprávy [message] — pravidla úpravy jsou z `core`, společná
     * s telefonem: druh volání a „beze změny se nic neposílá" ([editToSend], [saveEdit]),
     * odkazy bez sledovacích parametrů ([UrlCleaner]). Prázdný popisek přílohy ho odebere.
     *
     * **Formátování zůstává**: pole na televizi je holý text, takže se formátování zprávy
     * ([composedFormatsOf]) jen posune podle rozdílu starého a nového textu (`afterEdit`, tentýž
     * výpočet jako pole na telefonu) — tučné slovo zůstane tučné, i když se za něj dopíše věta.
     */
    suspend fun edit(message: ChatMessage, text: String): Result<Unit> {
        val formats = composedFormatsOf(message.text, message.entities, customEmojiAllowed)?.afterEdit(message.text, text).orEmpty()
        val cleaned = UrlCleaner.cleanComposedText(ComposedText(text, formats))
        val kind = editToSend(message, cleaned) ?: return Result.success(Unit)
        return conversations.saveEdit(chatId, message.id, kind, cleaned, message.linkPreviewOptions)
            .onFailure { logger.w(it) { "Zpráva ${message.id} se z televize neupravila." } }
    }

    /**
     * Nabídnout úpravu? Jako na telefonu: server ji dovolí ([MessageActions.canEdit]) a zpráva jde
     * upravit textem, aniž by přišla o formátování ([composerEdit]) — i médium bez popisku (popisek
     * se tím přidá), ne anketa ani samolepka.
     */
    fun canEdit(message: ChatMessage, actions: MessageActions): Boolean =
        actions.canEdit && message.composerEdit(customEmojiAllowed) != null

    /** Smaže zprávy [ids] (album celé); [revoke] = i protějšku. Zmizí hned, potvrdí je update. */
    suspend fun delete(ids: List<Long>, revoke: Boolean): Result<Unit> =
        conversations.deleteMessages(chatId, ids, revoke)
            .onSuccess { live.delete(ids) }
            .onFailure { logger.w(it) { "Zprávy $ids se z televize nesmazaly." } }

    /**
     * Zprávy, za které stojí [message]: u alba všechny jeho načtené zprávy, jinak jen ona —
     * mazat i přeposílat se má album celé, jinak by v bublině zůstal zbytek mřížky.
     */
    fun albumIds(message: ChatMessage): List<Long> = albumMemberIds(messages.orEmpty() + message, message.id)

    /**
     * Přepošle [message] (album celé) do chatu [toChatId]. TDLib chce id vzestupně; v cíli zpráva
     * dorazí updaty jako každá jiná.
     */
    suspend fun forward(message: ChatMessage, toChatId: Long): Result<Unit> =
        conversations.forward(chatId, albumIds(message).sorted(), toChatId)
            .onFailure { logger.w(it) { "Zpráva ${message.id} se z televize nepřeposlala do $toChatId." } }

    /** Kdo na zprávu [messageId] reagoval a čím (jedna stránka od nejnovější reakce). */
    suspend fun reactionDetails(messageId: Long): Result<List<ReactionDetail>> =
        conversations.reactionDetails(chatId, reactionTargetId(live.messages.orEmpty(), messageId))
            .onFailure { logger.w(it) { "Kdo reagoval na zprávu $messageId, se na televizi nenačetlo." } }

    /** Emoji, která jdou u zprávy [messageId] dát. */
    suspend fun reactionChoices(messageId: Long): List<String> =
        conversations.availableReactions(chatId, messageId).getOrNull()?.emoji.orEmpty()
}

/**
 * Efekty seznamu zpráv [state] podle toho, co je na obrazovce — obojí sdílené s telefonem
 * a hodinkami:
 *
 * - **dočítání** u okrajů ([LoadNearEdges], [visible] = indexy viditelných položek): starší
 *   u konce seznamu (nejnovější je na televizi vždy na začátku), novější u začátku, když je
 *   načtené okno uprostřed historie ([newer] = seznam to umí);
 * - **hlášení přečtení** ([ReportViewed], [visibleKeys] = klíče viditelných položek, výběr
 *   `viewedMessageIds` z `core`). Dřív televize hlásila celou načtenou stránku: otevření chatu
 *   přečetlo až [PAGE] zpráv, které nikdo neviděl.
 */
@Composable
fun HistoryListEffects(
    state: ConversationState,
    ahead: Int,
    itemCount: Int,
    visible: () -> IntRange?,
    visibleKeys: () -> List<Any?>,
    newer: Boolean = true,
) {
    LoadNearEdges(
        ahead = ahead,
        visible = visible,
        itemCount = { itemCount },
        loaded = { state.messages?.size ?: 0 },
        onNearStart = if (newer) ({ state.loadNewer() }) else null,
        onNearEnd = { state.loadOlder() },
    )
    val scope = rememberCoroutineScope()
    ReportViewed(
        visibleKeys = visibleKeys,
        // Nepřečtená reakce u zprávy, která už je vidět, se ohlásí i bez pohybu seznamu.
        trigger = { state.messages?.let(::unreadMarkedIds) },
        onViewed = { keys -> scope.launch { state.markViewed(keys) } },
    )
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
    val chats = koinInject<ChatRepository>()
    val stickers = koinInject<StickerRepository>()
    val conversations = remember(base, threadRootId) {
        threadRootId?.let { ThreadConversationRepository(base, it) } ?: base
    }
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    // Blokování se hlídá jen v celém chatu; vlákno komentářů je diskusní skupina.
    val state = remember(chatId, threadRootId) { ConversationState(chatId, conversations, chats.takeIf { threadRootId == null }, stickers) }
    LaunchedEffect(state) { state.run(startAt) }
    // Zavření v aplikačním scope: scope kompozice je v tu chvíli už zrušený.
    DisposableEffect(chatId) { onDispose { appScope.launch { conversations.closeChat(chatId) } } }
    return state
}

