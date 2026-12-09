package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.ChatSearch
import eu.tintera.plume.ui.model.ChatSearchState
import eu.tintera.plume.ui.model.showsSavedMessages
import eu.tintera.plume.ui.components.LoadNearEdges
import eu.tintera.plume.ui.components.visibleIndices
import eu.tintera.plume.ui.model.chatPreviewLine
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.components.avatarShape
import eu.tintera.plume.ui.components.ChatAvatar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.FoundMessage
import eu.tintera.plume.core.ui.asRelativeTime
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_search_empty
import eu.tintera.plume.resources.chats_search_people
import eu.tintera.plume.resources.chats_search_recent
import eu.tintera.plume.resources.chats_search_recommended
import eu.tintera.plume.resources.chats_search_section_chats
import eu.tintera.plume.resources.chats_search_section_global
import eu.tintera.plume.resources.chats_search_section_messages
import eu.tintera.plume.resources.saved_messages
import eu.tintera.plume.resources.search_24dp
import eu.tintera.plume.resources.tv_loading
import eu.tintera.plume.resources.tv_search_hint
import eu.tintera.plume.resources.tv_search_prompt
import eu.tintera.plume.resources.tv_search_start
import eu.tintera.plume.resources.tv_search_voice
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import eu.tintera.plume.ui.model.ChatPreviewData

/**
 * Stav hledání drží navigace, ne obrazovka: z výsledku se otevírá chat, seznam (a s ním
 * obrazovka hledání) odchází z kompozice a po návratu musí stát dotaz, výsledky i fokus na
 * položce, ze které uživatel odešel — bez nového dotazu na server.
 *
 * Hledání samo je [ChatSearch] z :client:ui-model, totéž jako na telefonu (hledání v seznamu
 * chatů s veřejnými chaty a zprávami, bez reklam): běží v rozsahu navigace, takže výsledky
 * otevření chatu přežijí.
 */
@Stable
class TvSearchState(val chatSearch: ChatSearch) {
    var query by mutableStateOf("")
        private set

    /** Klíč položky, ze které se naposledy otevíral chat. */
    var lastKey by mutableStateOf<String?>(null)

    /** Roste s každým stiskem tlačítka hledání na ovladači: obrazovka pak spustí hlasové zadání. */
    var voiceRequests by mutableIntStateOf(0)

    fun updateQuery(text: String) {
        query = text
        chatSearch.setQuery(text)
    }
}

/** Stav hledání v rozsahu navigace (přežije otevření chatu z výsledků). */
@Composable
fun rememberTvSearchState(): TvSearchState {
    val chats = koinInject<ChatRepository>()
    val scope = rememberCoroutineScope()
    return remember(chats) { TvSearchState(ChatSearch(chats, scope, everywhere = true)) }
}

/**
 * Hledání: pole nahoře (systémová klávesnice televize, na Google TV i s diktováním), vedle
 * tlačítko hlasového zadání, pod ním výsledky — chaty, veřejné chaty a zprávy napříč chaty
 * (další stránky u konce seznamu), řízené sdíleným [ChatSearch] jako na telefonu; `#tag` hledá
 * jen zprávy. Vpravo náhled zaostřeného chatu jako v seznamu chatů. Bez dotazu návrhy: lidé,
 * se kterými se nejčastěji píše, nedávno hledané chaty (otevření chatu z výsledků se do historie
 * zapíše, jako na telefonu) a doporučené kanály. Uložené zprávy TDLib pod jejich názvem nenajde,
 * řádek přidává [showsSavedMessages].
 *
 * Zpráva otevře svůj chat rovnou na sobě (okno historie kolem ní, `ConversationState.jumpTo`).
 */
@Composable
fun SearchPane(
    state: TvSearchState,
    takeFocus: Boolean,
    /** Zaostřený chat a jeho náhled drží seznam chatů: pozadí jde i pod záložky. */
    focusedChat: ChatSummary?,
    preview: ChatPreviewData?,
    onFocusChat: (ChatSummary) -> Unit,
    onOpen: (Long) -> Unit,
    /** Nalezená zpráva otevře svůj chat rovnou na sobě. */
    onOpenMessage: (chatId: Long, messageId: Long) -> Unit,
) {
    val chats = koinInject<ChatRepository>()
    val search = state.chatSearch
    LaunchedEffect(search) {
        search.setSuggestionsWanted(true)
        // Historie hledání se mohla změnit otevřením chatu z výsledků.
        search.refreshSuggestions()
    }
    val found by search.state.collectAsState()
    val savedMessagesId = LocalSavedMessagesChatId.current
    val savedTitle = stringResource(Res.string.saved_messages)
    val savedChat by produceState<ChatSummary?>(null, savedMessagesId) {
        value = savedMessagesId?.let { chats.summaries(listOf(it)).firstOrNull() }
    }
    val query = state.query.trim()
    val openChat = { chatId: Long ->
        search.recordFound(chatId)
        onOpen(chatId)
    }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxHeight().fillMaxWidth(SEARCH_LIST_FRACTION)) {
                ScreenSearchField(state, Modifier.padding(start = SAFE_HORIZONTAL, end = 12.dp, top = 8.dp, bottom = 12.dp))
                // Výsledky patří k dotazu, na který se hledalo; starší se pod novým neukazují.
                val current = found.query == query
                val sections = if (query.isEmpty()) {
                    suggestionSections(found)
                } else if (current) {
                    val saved = savedChat?.takeIf { showsSavedMessages(query, savedTitle) }
                    resultSections(found, saved, savedMessagesId)
                } else {
                    emptyList()
                }
                when {
                    sections.isNotEmpty() -> SearchList(
                        sections = sections,
                        state = state,
                        takeFocus = takeFocus,
                        onFocusChat = onFocusChat,
                        onOpen = openChat,
                        onOpenMessage = onOpenMessage,
                        // Další stránka zpráv u konce seznamu (zprávy jsou poslední část).
                        onNearEnd = if (query.isNotEmpty() && current) search::loadMoreMessages else null,
                    )
                    query.isEmpty() -> MessageScreen(stringResource(Res.string.tv_search_start), Res.drawable.search_24dp)
                    !current || !found.settled -> LoadingScreen(stringResource(Res.string.tv_loading))
                    else -> MessageScreen(stringResource(Res.string.chats_search_empty), Res.drawable.search_24dp)
                }
            }
            ChatPreview(
                chat = focusedChat,
                preview = preview,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 32.dp, end = SAFE_HORIZONTAL, bottom = SAFE_VERTICAL),
            )
        }
    }
}

/** Návrhy pod prázdným dotazem, v pořadí telefonu (hledané hashtagy televize nekreslí). */
@Composable
private fun suggestionSections(found: ChatSearchState): List<SearchSection> = listOfNotNull(
    section(stringResource(Res.string.chats_search_people), found.top) { SearchItem.Chat(it, "top") },
    section(stringResource(Res.string.chats_search_recent), found.recent) { SearchItem.Chat(it, "recent") },
    section(stringResource(Res.string.chats_search_recommended), found.recommended) { SearchItem.Chat(it, "recommended") },
)

/**
 * Výsledky k dotazu. Uložené zprávy ([saved]) první; pod id [savedMessagesId] je TDLib najde jen
 * podle jména účtu, takže z jejích výsledků jdou pryč (jako na telefonu).
 */
@Composable
private fun resultSections(found: ChatSearchState, saved: ChatSummary?, savedMessagesId: Long?): List<SearchSection> = listOfNotNull(
    section(stringResource(Res.string.chats_search_section_chats), listOfNotNull(saved) + found.results.filter { it.id != savedMessagesId }) {
        SearchItem.Chat(it, "chat")
    },
    section(stringResource(Res.string.chats_search_section_global), found.globalOnly) { SearchItem.Chat(it, "global") },
    section(stringResource(Res.string.chats_search_section_messages), found.messages) { SearchItem.Message(it) },
)

private fun <T> section(title: String, items: List<T>, item: (T) -> SearchItem): SearchSection? =
    items.takeIf { it.isNotEmpty() }?.let { SearchSection(title, it.map(item)) }

/**
 * Pole hledání ([SearchField]) nad stavem obrazovky. Tlačítko hledání na ovladači
 * (KEYCODE_SEARCH) rovnou spustí hlasové zadání; fokus jde na mikrofon: obrazovka, odkud se
 * přišlo, z kompozice odešla a fokus by zůstal na záložce — šipka vpravo by pak místo pole
 * přepnula složku.
 */
@Composable
private fun ScreenSearchField(state: TvSearchState, modifier: Modifier) {
    val voice = rememberVoiceInput(stringResource(Res.string.tv_search_prompt)) { state.updateQuery(it) }
    val micFocus = remember { FocusRequester() }
    LaunchedEffect(state.voiceRequests) {
        if (state.voiceRequests == 0 || voice == null) return@LaunchedEffect
        runCatching { micFocus.requestFocus() }
        voice.launch()
    }
    SearchField(
        query = state.query,
        onQuery = state::updateQuery,
        hint = stringResource(Res.string.tv_search_hint),
        voice = voice,
        voiceLabel = stringResource(Res.string.tv_search_voice),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
        micModifier = Modifier.focusRequester(micFocus),
    )
}

private class SearchSection(val title: String, val items: List<SearchItem>)

private sealed interface SearchItem {
    val key: String
    val chat: ChatSummary

    class Chat(override val chat: ChatSummary, kind: String) : SearchItem {
        override val key = "$kind:${chat.id}"
    }

    class Message(val found: FoundMessage) : SearchItem {
        override val chat: ChatSummary get() = found.chat
        override val key = "message:${found.chat.id}:${found.messageId}"
    }
}

@Composable
private fun SearchList(
    sections: List<SearchSection>,
    state: TvSearchState,
    takeFocus: Boolean,
    onFocusChat: (ChatSummary) -> Unit,
    onOpen: (Long) -> Unit,
    onOpenMessage: (chatId: Long, messageId: Long) -> Unit,
    onNearEnd: (() -> Unit)?,
) {
    val savedMessagesId = LocalSavedMessagesChatId.current
    val returnFocus = remember { FocusRequester() }
    val keys = sections.flatMap { section -> section.items.map { it.key } }
    val returnKey = state.lastKey?.takeIf { it in keys }
    // Po návratu z otevřeného chatu fokus na položku, ze které se odcházelo.
    LaunchedEffect(returnKey, takeFocus) {
        if (returnKey != null && takeFocus) runCatching { returnFocus.requestFocus() }
    }
    // Části výsledků chodí, jak doběhnou dotazy, a chaty (první část) bývají až po veřejných.
    // Seznam drží první viditelnou položku podle klíče, takže by chaty i s nadpisem zůstaly nad
    // horním okrajem (ověřeno na emulátoru). Dokud v seznamu není fokus, drží se na začátku.
    val listState = rememberLazyListState()
    var listFocused by remember { mutableStateOf(false) }
    LaunchedEffect(keys.firstOrNull()) {
        if (!listFocused && returnKey == null) listState.scrollToItem(0)
    }
    // Dočítání u konce (sdílené `LoadNearEdges`, jako v seznamu chatů a přeposlání).
    LoadNearEdges(LOAD_AHEAD, { listState.layoutInfo.visibleIndices() }, { listState.layoutInfo.totalItemsCount }, { keys.size },
        onNearEnd = onNearEnd?.let { load -> { load() } })
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = SAFE_HORIZONTAL - 12.dp, end = 12.dp, bottom = SAFE_VERTICAL + audioDockInset()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize().onFocusChanged { listFocused = it.hasFocus },
    ) {
        sections.forEach { section ->
            item(key = "header:${section.title}") {
                Text(
                    section.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(section.items, key = { it.key }) { item ->
                SearchRow(
                    item = item,
                    savedMessagesId = savedMessagesId,
                    onClick = {
                        state.lastKey = item.key
                        when (item) {
                            is SearchItem.Message -> onOpenMessage(item.chat.id, item.found.messageId)
                            is SearchItem.Chat -> onOpen(item.chat.id)
                        }
                    },
                    modifier = (if (item.key == returnKey) Modifier.focusRequester(returnFocus) else Modifier)
                        .onFocusChanged { if (it.isFocused) onFocusChat(item.chat) },
                )
            }
        }
    }
}

@Composable
private fun SearchRow(item: SearchItem, savedMessagesId: Long?, onClick: () -> Unit, modifier: Modifier) {
    val chat = item.chat
    val title = chatTitle(chat.id, chat.title)
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        leadingContent = {
            ChatAvatar(chatId = chat.id, title = title, photoFileId = chat.avatarFileId, size = SEARCH_AVATAR, savedMessages = chat.id == savedMessagesId, shape = chat.kind.avatarShape())
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = when (item) {
            is SearchItem.Message -> {
                { Text(chatPreviewLine(item.found.text.resolve(), item.found.entities), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            is SearchItem.Chat -> chat.lastMessagePreview?.let { last -> { Text(chatPreviewLine(last.resolve(), chat.lastMessagePreviewEntities), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        },
        trailingContent = (item as? SearchItem.Message)?.let { message ->
            {
                // Krátký sloupec jako v seznamu chatů a ve výsledcích hledání na telefonu.
                Text(message.found.date.asRelativeTime(), style = MaterialTheme.typography.labelMedium.tabular(), maxLines = 1)
            }
        },
    )
}

private val SEARCH_AVATAR = 40.dp

/** Podíl šířky pro pole a výsledky; zbytek je náhled zaostřeného chatu (jako v seznamu chatů). */
private const val SEARCH_LIST_FRACTION = 0.44f

/** Kolik položek před koncem výsledků se žádá o další stránku zpráv. */
private const val LOAD_AHEAD = 5
