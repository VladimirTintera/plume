package eu.tintera.plume.features.forum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatInfo
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ChatNotificationOption
import eu.tintera.plume.core.telegram.ChatNotificationPrefs
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.ForumRepository
import eu.tintera.plume.core.telegram.ForumTopic
import eu.tintera.plume.core.telegram.ForumTopicsOffset
import eu.tintera.plume.core.telegram.InviteLinkRepository
import eu.tintera.plume.core.telegram.PendingJoinRequests
import eu.tintera.plume.core.telegram.NotificationSettingsRepository
import eu.tintera.plume.core.telegram.NO_TOPIC_EMOJI
import eu.tintera.plume.core.telegram.TOPIC_COLORS
import eu.tintera.plume.core.telegram.TopicFilter
import eu.tintera.plume.core.telegram.TopicRights
import eu.tintera.plume.core.telegram.TopicStateFilter
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.telegram.withPage
import eu.tintera.plume.core.telegram.withTopic
import eu.tintera.plume.core.telegram.withoutTopic
import eu.tintera.plume.core.telegram.moved
import eu.tintera.plume.core.telegram.pinnedTopics
import eu.tintera.plume.core.telegram.sortedTopics
import eu.tintera.plume.core.ui.TextClipboard
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.forum_topic_action_failed
import eu.tintera.plume.resources.forum_topic_create_failed
import eu.tintera.plume.resources.forum_topic_link_copied
import eu.tintera.plume.resources.forum_topic_link_failed
import eu.tintera.plume.resources.forum_topics_load_failed
import eu.tintera.plume.resources.forum_view_mode_failed
import eu.tintera.plume.resources.settings_notif_error
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.transformLatest
import org.jetbrains.compose.resources.StringResource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration

data class ForumTopicsState(
    /** Hlavička: název a fotka skupiny. */
    val info: ChatInfo? = null,
    val topics: List<ForumTopic> = emptyList(),
    /** První stránka ještě nedorazila. */
    val loading: Boolean = true,
    /** Kde pokračuje další stránka; `null` = všechno načtené. */
    val next: ForumTopicsOffset? = null,
    val error: UiText? = null,
    /** Co smí přihlášený účet s tématy; dokud nedorazí, nic se nenabízí. */
    val rights: TopicRights = TopicRights(),
    /** Obecné téma, i skryté — správce ho může vrátit (`null` = zatím nenačtené). */
    val general: ForumTopic? = null,
    /** Výsledky hledání podle názvu a filtru; `null` = nehledá se ani nefiltruje. */
    val searchResults: List<ForumTopic>? = null,
    /** Zúžení seznamu stavem a ikonou ([TopicFilter]); výsledky jsou v [searchResults]. */
    val filter: TopicFilter = TopicFilter(),
    /** Ikony nejčastější ve skupině, nabídka filtru (`getForumTopicPopularIcons`); prázdné = žádné. */
    val popularIcons: List<Long> = emptyList(),
    /** Otevřený formulář tématu; `null` = zavřený. */
    val editor: TopicEditor? = null,
    /**
     * Vlastní emoji, která smí jako ikonu tématu použít každý ([ForumRepository.defaultIcons]);
     * načtou se s prvním otevřeným formulářem. Prázdné = zatím nenačtené, nebo nejsou.
     */
    val topicIcons: List<Long> = emptyList(),
    /** Běží akce nad tématem — tlačítka se nesmí zmáčknout podruhé. */
    val busy: Boolean = false,
    /** Jednorázová hláška pro snackbar. */
    val notice: UiText? = null,
    /** Právě založené téma — obrazovka ho otevře a událost vynuluje. */
    val createdTopicId: Int? = null,
    /** Téma s otevřeným sheetem upozornění; `null` = zavřený. */
    val notificationsFor: ForumTopic? = null,
    /** Upozornění tématu v otevřeném sheetu; `null`, dokud se nenačtou. */
    val topicNotifications: ChatNotificationPrefs? = null,
    /**
     * Rozpracované pořadí připnutých témat (režim uspořádání); `null` = seznam jako obvykle.
     * Je to koncept: na server jde až „Hotovo", tah nic neodesílá.
     */
    val reorder: List<ForumTopic>? = null,
    /** Pořadí připnutých témat (id, nahoře první) — z první stránky a po uložení nového pořadí. */
    val pinnedOrder: List<Int> = emptyList(),
)

/**
 * Formulář tématu: nové ([topicId] `null`, s barvou a ikonou), nebo úprava existujícího (název
 * a ikona; barvu `editForumTopic` měnit neumí, u obecného tématu ani ikonu).
 */
data class TopicEditor(
    val topicId: Int? = null,
    val name: String = "",
    val color: Int = TOPIC_COLORS.first(),
    /** Vlastní emoji ikony; `null` = bublina v barvě s písmenem. */
    val customEmojiId: Long? = null,
    /** Ikona při otevření úpravy — na server jde, jen když se změnila. */
    val originalEmojiId: Long? = null,
    val isGeneral: Boolean = false,
) {
    val isNew: Boolean get() = topicId == null
    val canSave: Boolean get() = name.isNotBlank()
    val canChangeIcon: Boolean get() = !isGeneral

    /** Co poslat do [ForumRepository.edit]: nová ikona, nebo `null` = nechat. */
    val iconEdit: Long? get() = when {
        isNew || customEmojiId == originalEmojiId -> null
        else -> customEmojiId ?: NO_TOPIC_EMOJI
    }
}

/**
 * Seznam témat skupiny s tématy.
 *
 * Témata se načítají po stránkách a každá změna (nová zpráva, přečtení, přejmenování, uzavření)
 * přečte ZNOVU jen to jedno téma ([ForumRepository.topicChanges]) — stejný vzor jako připnuté
 * zprávy. Změna tématu, které ještě není načtené, ho přidá: nové téma nebo zpráva v tématu
 * z hluboka seznamu ho posune nahoru a má tam být vidět hned.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ForumTopicsViewModel(
    val chatId: Long,
    private val forums: ForumRepository,
    private val conversations: ConversationRepository,
    private val notifications: NotificationSettingsRepository,
    /** Jen kvůli volbě „Zobrazit jako zprávy", kterou drží chat (`toggleChatViewAsTopics`). */
    private val chats: ChatRepository,
    /** Jen kvůli pruhu s čekajícími žádostmi o vstup — skupina s tématy nemá jednu konverzaci. */
    inviteLinks: InviteLinkRepository,
    private val clipboard: TextClipboard,
) : ViewModel() {

    private val logger = Logger.withTag("ForumTopics")

    private val _state = MutableStateFlow(ForumTopicsState())
    val state: StateFlow<ForumTopicsState> = _state.asStateFlow()

    /**
     * Čekající žádosti o vstup, jako nad konverzací. Skupina s tématy se otevírá tímhle
     * seznamem, takže bez pruhu tady by o žádostech správce věděl až po otevření tématu.
     */
    val joinRequests: StateFlow<PendingJoinRequests?> = inviteLinks.pendingJoinRequests(chatId)
        .map { requests -> requests.takeIf { it.count > 0 } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val pageLock = Mutex()

    /**
     * Témata, o kterých TDLib řekl, že jsou smazaná ([ForumRepository.topic] `null`). Stránka je
     * snímek z doby dotazu: téma smazané, zatímco se načítala, by s ní do seznamu vrátila.
     */
    private val deletedTopics = mutableSetOf<Int>()
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(TopicFilter())
    private var notificationsJob: Job? = null

    init {
        viewModelScope.launch { conversations.chatInfo(chatId).onSuccess { info -> _state.update { it.copy(info = info) } } }
        // První stránka až na `null` — to odběr změn stojí a změna mezi nimi se neztratí.
        viewModelScope.launch {
            forums.topicChanges(chatId).collect { topicId -> if (topicId == null) loadMore() else refresh(topicId) }
        }
        viewModelScope.launch { forums.rightsUpdates(chatId).collect { rights -> _state.update { it.copy(rights = rights) } } }
        // Hledá server; rozepsaný dotaz další znak zahodí, takže pomalá odpověď na „ko"
        // nepřepíše výsledky pro „kotlin" (stejně jako hledání chatů). Filtr hledá hned.
        viewModelScope.launch {
            combine(query, filter, ::Pair).transformLatest { (text, chosen) ->
                if (text.isBlank() && !chosen.isActive) {
                    emit(null)
                } else {
                    if (text.isNotBlank()) delay(SEARCH_DELAY_MS)
                    emit(forums.search(chatId, text.trim(), chosen).getOrNull() ?: emptyList())
                }
            }.collect { results -> _state.update { it.copy(searchResults = results?.filterNot { topic -> topic.id in deletedTopics }) } }
        }
        // Nabídka filtru podle ikony; skupina bez vlastních ikon (nebo chat s botem) ji nemá.
        viewModelScope.launch { forums.popularIcons(chatId).onSuccess { icons -> _state.update { it.copy(popularIcons = icons) } } }
    }

    fun search(text: String) {
        query.value = text
    }

    /** Čip stavu (otevřená / uzavřená); vybraný ťuknutím vypne. */
    fun toggleStateFilter(chosen: TopicStateFilter) = setFilter(filter.value.toggled(chosen))

    /** Čip ikony; vybraný ťuknutím vypne. */
    fun toggleIconFilter(customEmojiId: Long) = setFilter(filter.value.toggledIcon(customEmojiId))

    private fun setFilter(chosen: TopicFilter) {
        filter.value = chosen
        _state.update { it.copy(filter = chosen) }
    }

    /** Další stránka témat; volá ji seznam, když se blíží ke konci. */
    fun loadMore() {
        viewModelScope.launch {
            pageLock.withLock {
                val current = _state.value
                if (!current.loading && current.next == null) return@withLock
                forums.topics(chatId, current.next)
                    .onSuccess { page ->
                        _state.update {
                            it.copy(
                                // Pořadí připnutých dává jen první stránka; další už připnutá nemají.
                                pinnedOrder = if (current.next == null) page.pinnedOrder else it.pinnedOrder,
                                topics = it.topics.withPage(
                                    page.topics.filterNot { topic -> topic.id in deletedTopics },
                                    if (current.next == null) page.pinnedOrder else it.pinnedOrder,
                                ),
                                next = page.next,
                                loading = false,
                                error = null,
                                // Obecné téma mohl mezitím přepsat čerstvější update (`refresh`); stránka je starší snímek.
                                general = it.general ?: page.general,
                            )
                        }
                    }
                    .onFailure { failure ->
                        logger.w(failure) { "Témata chatu $chatId nejde načíst." }
                        _state.update { it.copy(loading = false, next = null, error = failure.userMessage(Res.string.forum_topics_load_failed)) }
                    }
            }
        }
    }

    fun openCreate() {
        _state.update { it.copy(editor = TopicEditor()) }
        loadIcons()
    }

    fun openEdit(topic: ForumTopic) {
        _state.update {
            it.copy(
                editor = TopicEditor(
                    topicId = topic.id,
                    name = topic.name,
                    color = topic.icon.color,
                    customEmojiId = topic.icon.customEmojiId,
                    originalEmojiId = topic.icon.customEmojiId,
                    isGeneral = topic.isGeneral,
                ),
            )
        }
        if (!topic.isGeneral) loadIcons()
    }

    /**
     * Výchozí ikony témat jednou za ViewModel. Selhání nevadí — formulář pak nabídne jen barvu,
     * jako dřív, a zkusí to znovu s dalším otevřením.
     */
    private fun loadIcons() {
        if (_state.value.topicIcons.isNotEmpty()) return
        viewModelScope.launch {
            forums.defaultIcons()
                .onSuccess { icons -> _state.update { it.copy(topicIcons = icons) } }
                .onFailure { logger.w(it) { "Výchozí ikony témat se nepodařilo načíst." } }
        }
    }

    /** Odkaz na téma do schránky; hláška jen tam, kde zkopírování nepotvrdí systém. */
    fun copyLink(topic: ForumTopic) {
        viewModelScope.launch {
            forums.link(chatId, topic.id)
                .onSuccess { link ->
                    clipboard.copy(link)
                    if (!clipboard.confirmsCopy) _state.update { it.copy(notice = UiText(Res.string.forum_topic_link_copied)) }
                }
                .onFailure { failure ->
                    logger.w(failure) { "Odkaz na téma ${topic.id} ve skupině $chatId se nepodařilo vytvořit." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.forum_topic_link_failed)) }
                }
        }
    }

    fun updateEditor(editor: TopicEditor) = _state.update { it.copy(editor = editor) }

    fun closeEditor() = _state.update { it.copy(editor = null) }

    fun saveEditor() {
        val editor = _state.value.editor?.takeIf { it.canSave } ?: return
        act(if (editor.isNew) Res.string.forum_topic_create_failed else Res.string.forum_topic_action_failed) {
            val topicId = editor.topicId
            if (topicId == null) {
                val created = forums.create(chatId, editor.name, editor.color, editor.customEmojiId)
                created.getOrNull()?.let { id ->
                    refresh(id)
                    // Nové téma se otevře, jako u oficiálních klientů — zakládá se, aby se do něj psalo.
                    _state.update { it.copy(editor = null, createdTopicId = id) }
                }
                created.map { }
            } else {
                forums.edit(chatId, topicId, editor.name, editor.iconEdit).also { result ->
                    if (result.isSuccess) {
                        _state.update { it.copy(editor = null) }
                        refresh(topicId)
                    }
                }
            }
        }
    }

    fun createdTopicOpened() = _state.update { it.copy(createdTopicId = null) }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    fun setPinned(topic: ForumTopic, pinned: Boolean) = act(Res.string.forum_topic_action_failed) {
        forums.setPinned(chatId, topic.id, pinned).also { if (it.isSuccess) refresh(topic.id) }
    }

    fun setClosed(topic: ForumTopic, closed: Boolean) = act(Res.string.forum_topic_action_failed) {
        forums.setClosed(chatId, topic.id, closed).also { if (it.isSuccess) refresh(topic.id) }
    }

    /** Rychlé ztlumení z nabídky: napořád, nebo zpátky zapnout. Podrobnosti jsou v sheetu. */
    fun setMuted(topic: ForumTopic, muted: Boolean) = act(Res.string.forum_topic_action_failed) {
        notifications.setTopicMute(chatId, topic.id, if (muted) null else Duration.ZERO)
            .also { if (it.isSuccess) refresh(topic.id) }
    }

    /**
     * Sheet upozornění tématu. Hodnoty jsou živé (změní je i skupina nebo jiné zařízení),
     * takže se odebírají, dokud je sheet otevřený.
     */
    fun openNotifications(topic: ForumTopic) {
        notificationsJob?.cancel()
        _state.update { it.copy(notificationsFor = topic, topicNotifications = null) }
        notificationsJob = viewModelScope.launch {
            notifications.topicSettings(chatId, topic.id).collect { prefs ->
                _state.update { it.copy(topicNotifications = prefs) }
            }
        }
    }

    /** Upozornění jednoho tématu živě — pro výběr zvuku, který zůstává otevřený po zavření sheetu. */
    fun topicSettings(topicId: Int): Flow<ChatNotificationPrefs?> = notifications.topicSettings(chatId, topicId)

    fun closeNotifications() {
        notificationsJob?.cancel()
        notificationsJob = null
        _state.update { it.copy(notificationsFor = null, topicNotifications = null) }
    }

    /** Doba ztlumení z sheetu (`null` = navždy); sheet se zavře — rozhodnuto. */
    fun muteTopic(duration: Duration?) = notificationsAction(close = true) { topicId ->
        notifications.setTopicMute(chatId, topicId, duration)
    }

    fun unmuteTopic() = notificationsAction(close = true) { topicId ->
        notifications.setTopicMute(chatId, topicId, Duration.ZERO)
    }

    /** Přepínač v sheetu; stav se nepřepisuje lokálně, potvrzení přijde updatem tématu. */
    fun setTopicOption(option: ChatNotificationOption, value: Boolean) = notificationsAction(close = false) { topicId ->
        notifications.setTopicOption(chatId, topicId, option, value)
    }

    fun resetTopicNotifications() = notificationsAction(close = false) { topicId ->
        notifications.resetTopic(chatId, topicId)
    }

    private fun notificationsAction(close: Boolean, action: suspend (topicId: Int) -> Result<Unit>) {
        val topicId = _state.value.notificationsFor?.id ?: return
        if (close) closeNotifications()
        viewModelScope.launch {
            action(topicId)
                .onSuccess { refresh(topicId) }
                .onFailure { failure ->
                    logger.w(failure) { "Upozornění tématu $topicId ve skupině $chatId se nepodařilo změnit." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.settings_notif_error)) }
                }
        }
    }

    /** Režim uspořádání připnutých témat; začíná pořadím, které seznam ukazuje. */
    fun startReorder() {
        val pinned = _state.value.let { it.topics.pinnedTopics(it.pinnedOrder) }
        if (pinned.size < 2) return
        _state.update { it.copy(reorder = pinned) }
    }

    fun moveInReorder(fromId: Int, toId: Int) =
        _state.update { state -> state.copy(reorder = state.reorder?.moved(fromId, toId)) }

    fun cancelReorder() = _state.update { it.copy(reorder = null) }

    /**
     * Odešle nové pořadí jedním voláním (`setPinnedForumTopics`). Beze změny se nic neposílá.
     * Po úspěchu seznam převezme nové pořadí sám ([ForumTopicsState.pinnedOrder]): `order` od TDLib
     * se tím nezmění a nové čtení témat by nic nepřeskládalo.
     * Když uložení selže, režim zůstane otevřený, ať se dá zkusit znovu.
     */
    fun saveReorder() {
        val order = _state.value.reorder ?: return
        val ids = order.map { it.id }
        if (ids == _state.value.let { it.topics.pinnedTopics(it.pinnedOrder) }.map { it.id }) {
            cancelReorder()
            return
        }
        act(Res.string.forum_topic_action_failed) {
            forums.setPinnedOrder(chatId, ids).also { result ->
                if (result.isSuccess) {
                    _state.update { it.copy(reorder = null, pinnedOrder = ids, topics = it.topics.sortedTopics(ids)) }
                }
            }
        }
    }

    fun delete(topic: ForumTopic) = act(Res.string.forum_topic_action_failed) {
        forums.delete(chatId, topic.id).also { result ->
            if (result.isSuccess) {
                _state.update { state ->
                    state.copy(
                        topics = state.topics.withoutTopic(topic.id),
                        searchResults = state.searchResults?.withoutTopic(topic.id),
                    )
                }
            }
        }
    }

    /**
     * Skupina jako jeden proud zpráv. Volba se ukládá na serveru, takže se skupina tak otevře
     * i příště a na ostatních zařízeních; [onDone] převede obrazovku, až ji TDLib přijme (zapíše
     * ji lokálně a na server ji pošle sám). Navigace až po odpovědi — se seznamem témat zmizí
     * i tenhle ViewModel a jeho korutiny.
     */
    fun viewAsMessages(onDone: () -> Unit) {
        viewModelScope.launch {
            chats.setViewAsTopics(chatId, viewAsTopics = false)
                .onSuccess { onDone() }
                .onFailure { failure ->
                    logger.w(failure) { "Přepnutí skupiny $chatId na zobrazení jako zprávy selhalo." }
                    _state.update { it.copy(notice = failure.userMessage(Res.string.forum_view_mode_failed)) }
                }
        }
    }

    fun setGeneralHidden(hidden: Boolean) {
        val general = _state.value.general ?: return
        act(Res.string.forum_topic_action_failed) {
            forums.setGeneralHidden(chatId, hidden).also { if (it.isSuccess) refresh(general.id) }
        }
    }

    private fun act(failed: StringResource, action: suspend () -> Result<Unit>) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            action().onFailure { failure ->
                logger.w(failure) { "Akce nad tématem ve skupině $chatId selhala." }
                _state.update { it.copy(notice = failure.userMessage(failed)) }
            }
            _state.update { it.copy(busy = false) }
        }
    }

    private suspend fun refresh(topicId: Int) {
        forums.topic(chatId, topicId)
            .onSuccess { topic ->
                if (topic == null) {
                    deletedTopics += topicId
                    _state.update { state ->
                        state.copy(
                            topics = state.topics.withoutTopic(topicId),
                            searchResults = state.searchResults?.withoutTopic(topicId),
                        )
                    }
                    return@onSuccess
                }
                _state.update {
                    it.copy(
                        topics = it.topics.withTopic(topic, it.pinnedOrder),
                        general = if (topic.isGeneral) topic else it.general,
                        searchResults = it.searchResults?.map { found -> if (found.id == topic.id) topic else found },
                    )
                }
            }
            // Jiná chyba (síť, práva) o smazání nic neříká — téma zůstane, jak bylo, dřív zmizelo.
            .onFailure { logger.w(it) { "Téma $topicId chatu $chatId nejde dočíst." } }
    }
}

private const val SEARCH_DELAY_MS = 300L
