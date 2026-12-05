package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.GroupTitle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.DragInteraction
import eu.tintera.plume.resources.sponsored_sponsored
import eu.tintera.plume.core.telegram.SearchContent
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.chats_search_section_photos
import eu.tintera.plume.core.ui.foldDiacritics
import eu.tintera.plume.resources.profile_bookmarks
import eu.tintera.plume.resources.bookmark_filled_24dp
import androidx.compose.foundation.lazy.itemsIndexed
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.groupedItem
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.ui.components.avatarShape
import androidx.compose.runtime.SideEffect
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.resources.chats_search_empty_hint
import eu.tintera.plume.resources.search_filter_empty_hint
import eu.tintera.plume.resources.search_off_24dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.resources.chats_search_section_chats
import eu.tintera.plume.resources.chats_search_section_global
import eu.tintera.plume.resources.chats_search_section_messages
import eu.tintera.plume.resources.search_source_public
import eu.tintera.plume.resources.chats_search_show_all
import eu.tintera.plume.resources.chats_search_show_less
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_search_empty
import eu.tintera.plume.resources.saved_messages
import org.jetbrains.compose.resources.stringResource

/**
 * Obsah rozbaleného hledání. Bez dotazu návrhy (řádek nejčastějších lidí, historie hledání),
 * s dotazem sekce: chaty (Uložené zprávy podle přeloženého názvu vždy první), veřejné chaty,
 * které uživatel nesleduje, a zprávy napříč chaty.
 *
 * Chaty a veřejné výsledky jsou sbalené na pár řádků ([COLLAPSED_ROWS]) — u krátkého dotazu
 * jich je desítky a zprávy by skončily daleko pod nimi. Zprávy se stránkují, dokud se listuje.
 */
@Composable
internal fun SearchResults(
    query: String,
    search: ChatSearchState,
    savedMessagesChatId: Long?,
    clicks: SearchResultClicks,
    controls: ChatSearchControls,
    suggestionActions: SuggestionActions,
    sponsoredActions: SponsoredActions,
    localSources: LocalSearchSources,
) {
    val trimmed = query.trim()
    val onPickLatest by rememberUpdatedState(clicks.onPick)
    val onMessageClickLatest by rememberUpdatedState(clicks.onMessageClick)
    val onLoadMoreLatest by rememberUpdatedState(controls.onLoadMoreMessages)

    // Prázdný dotaz s druhem obsahu (z hledání přirozeným jazykem) hledá zprávy, ne návrhy.
    if (trimmed.isEmpty() && search.filter.content == null) {
        Suggestions(search, onPick = { onPickLatest(it, null) }, onPickTag = clicks.onPickTag, actions = suggestionActions)
        return
    }

    val savedTitle = stringResource(Res.string.saved_messages)
    val showSaved = savedMessagesChatId != null && trimmed.isNotEmpty() && savedTitle.contains(trimmed, ignoreCase = true) &&
        search.filter.period == null && search.filter.content == null &&
        (search.filter.chatKind == null || search.filter.chatKind == ChatKind.Private)
    // Výsledky patří k dotazu, na který TDLib odpovídal. Dokud nedorazí nové, ukazují se
    // staré jen pro tentýž dotaz — jinak by pod „jana" chvíli visely výsledky pro „ja".
    val current = search.query == trimmed
    val filter = search.filter
    // Druh chatu zúží i chaty; období a druh obsahu se týkají jen zpráv, takže s nimi chaty
    // nemají co ukázat.
    val chatsShown = filter.period == null && filter.content == null
    val chats = if (current && chatsShown) {
        // Výsledek z hledání přes víc účtů (se slotem) má Uložené zprávy vyřazené už z merge
        // (`mergedSearchState`); id účtu obrazovky je v ostatních účtech chat s ním.
        search.results.filter { (it.slot != null || it.id != savedMessagesChatId) && (filter.chatKind == null || it.kind == filter.chatKind) }
    } else {
        emptyList()
    }
    val global = if (current && chatsShown) search.globalOnly.filter { filter.chatKind == null || it.kind == filter.chatKind } else emptyList()
    // Reklama patří k dotazu, ne k filtru zpráv; druh chatu ji zúží jako veřejné výsledky.
    val sponsored = if (current && chatsShown) search.sponsored.filter { filter.chatKind == null || it.chat.kind == filter.chatKind } else emptyList()
    val messages = if (current) search.messages else emptyList()
    val settled = current && search.settled
    /*
     * Záložky se hledají lokálně, v textu uloženém se záložkou, bez diakritiky — jako zvýraznění.
     * Filtry ne: období a druh obsahu míří na zprávy od serveru, záložka je vlastní poznámka
     * „tohle si chci najít", a pod filtrem by se ztratila bez vysvětlení. Hashtag hledá zprávy.
     */
    val foundBookmarks = remember(localSources.bookmarks, trimmed, filter) {
        val key = foldDiacritics(trimmed).lowercase()
        if (key.isEmpty() || !filter.isEmpty || isHashtagQuery(trimmed)) {
            emptyList()
        } else {
            localSources.bookmarks.filter { foldDiacritics(it.text).lowercase().contains(key) }
        }
    }
    // Fotky podle popisu od modelu v zařízení — týmž lokálním hledáním jako záložky, nejnovější
    // popis první. Druh obsahu „Fotky" je nevypne: tam patří nejvíc.
    val foundPhotos = remember(localSources.describedPhotos, trimmed, filter) {
        val key = foldDiacritics(trimmed).lowercase()
        val onlyPhotos = filter.copy(content = null).isEmpty && (filter.content == null || filter.content == SearchContent.Photos)
        if (key.isEmpty() || !onlyPhotos || isHashtagQuery(trimmed)) {
            emptyList()
        } else {
            localSources.describedPhotos.filter { foldDiacritics(it.text).lowercase().contains(key) }.sortedByDescending { it.savedAt }
        }
    }

    /*
     * Jednou ukázaný prázdný stav vydrží i během hledání dalšího znaku. Kdyby ho mezitím
     * vystřídal indikátor, úvodní animace prázdného stavu by se pouštěla při každém znaku.
     */
    var emptyShown by remember { mutableStateOf(false) }
    val nothing = chats.isEmpty() && sponsored.isEmpty() && global.isEmpty() && messages.isEmpty() && foundBookmarks.isEmpty() && foundPhotos.isEmpty() && !showSaved
    SideEffect { emptyShown = nothing && (settled || emptyShown) }

    Column(Modifier.fillMaxSize()) {
        // Čipy nad výsledky, ne jako položka seznamu: filtr musí zůstat po ruce i odscrollovaný.
        // Hashtag hledá jen zprávy, druh chatu se tam nabízí taky; období dává smysl vždycky.
        // U hashtagu nejdřív odkud (vlastní chaty / veřejné příspěvky); veřejné příspěvky druh
        // chatu ani období neberou, takže s nimi filtry nejsou.
        if (isHashtagQuery(trimmed)) HashtagSourceToggle(filter = search.filter, onChange = controls.onFilterChange)
        if (!searchesPublicPosts(trimmed, search.filter)) {
            MessageSearchFilters(filter = search.filter, onChange = controls.onFilterChange)
        }
        if (nothing) {
            if (settled || emptyShown) {
                // Stejný prázdný stav jako placeholder detailu a prázdný archiv. Spodek je nad
                // klávesnicí a lištou (viz `resultsPadding`), jinak by se centroval pod klávesnici.
                IntroEmptyState(
                    icon = Res.drawable.search_off_24dp,
                    title = stringResource(Res.string.chats_search_empty),
                    // S filtrem je nejčastější příčina právě filtr — věta to má říct.
                    text = stringResource(if (search.filter.isEmpty) Res.string.chats_search_empty_hint else Res.string.search_filter_empty_hint),
                    containerColor = Color.Transparent,
                    modifier = Modifier.padding(bottom = resultsPadding().calculateBottomPadding()),
                )
            } else {
                // Expressive indikátor jako při načítání seznamu chatů — kroužek by tu byl jediný
                // prvek starého jazyka.
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
                    LoadingIndicator()
                }
            }
            return@Column
        }

        // Rozbalení sekcí patří k dotazu; nový dotaz je zase sbalí.
        var chatsExpanded by rememberSaveable(trimmed) { mutableStateOf(false) }
        var globalExpanded by rememberSaveable(trimmed) { mutableStateOf(false) }
        var bookmarksExpanded by rememberSaveable(trimmed) { mutableStateOf(false) }
        var photosExpanded by rememberSaveable(trimmed) { mutableStateOf(false) }
        val listState = rememberLazyListState()

        /*
         * Výsledky přicházejí po sekcích a v libovolném pořadí: zprávy bývají dřív než chaty od
         * serveru, veřejné výsledky a reklama. Seznam drží pozici podle první viditelné položky,
         * takže sekce vložené NAD ni odjely nad horní hranu — pod „games" začínal seznam až zprávami
         * a sponzorovaný chat nebyl vidět vůbec (a jeho zhlédnutí se nenahlásilo). Dokud uživatel
         * výsledky sám neposunul, drží se proto seznam u začátku.
         */
        var userScrolled by remember(trimmed) { mutableStateOf(false) }
        LaunchedEffect(listState) {
            listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) userScrolled = true }
        }
        LaunchedEffect(trimmed, chats.size, sponsored.size, global.size, showSaved) {
            if (!userScrolled && listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
        }

        // Další stránka zpráv, jakmile se listuje ke konci.
        LaunchedEffect(listState) {
            snapshotFlow {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
                last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
            }.collect { nearEnd -> if (nearEnd) onLoadMoreLatest() }
        }

        /*
         * Zhlédnutí sponzorovaného chatu se hlásí, až je řádek na obrazovce CELÝ (specifikace:
         * „when the sponsored peer is shown on screen"). Opakování hlídá ViewModel.
         */
        val onSponsoredSeenLatest by rememberUpdatedState(sponsoredActions.onSeen)
        LaunchedEffect(listState) {
            snapshotFlow {
                val info = listState.layoutInfo
                info.visibleItemsInfo.mapNotNull { item ->
                    sponsoredUniqueId(item.key)
                        ?.takeIf { item.offset >= info.viewportStartOffset && item.offset + item.size <= info.viewportEndOffset }
                }
            }.collect { seen -> seen.forEach { onSponsoredSeenLatest(it) } }
        }

        val highlight = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)

        val rowColor = MaterialTheme.colorScheme.groupRow
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = resultsPadding()) {
            val chatCount = chats.size + if (showSaved) 1 else 0
            /*
             * Nadpis chatů je tu vždycky, když jsou chaty — ne až když přibudou další sekce.
             * Seznam drží pozici podle první viditelné položky, takže nadpis vložený nad chaty
             * později odjel nad horní hranu a nebylo ho vidět.
             */
            if (chatCount > 0) {
                item(key = "chats-header") {
                    SearchSectionTitle(stringResource(Res.string.chats_search_section_chats)) {
                        ExpandToggle(chatCount, chatsExpanded) { chatsExpanded = it }
                    }
                }
            }
            val shownChats = if (chatsExpanded || global.isEmpty() && messages.isEmpty()) {
                chats
            } else {
                chats.take((COLLAPSED_ROWS - if (showSaved) 1 else 0).coerceAtLeast(0))
            }
            // Sekce je blok zaoblených řádků jako seznam chatů; Uložené zprávy jsou jeho první řádek.
            val savedRows = if (showSaved && savedMessagesChatId != null) 1 else 0
            val chatRows = shownChats.size + savedRows
            savedMessagesChatId?.takeIf { showSaved }?.let { savedId ->
                item(key = savedId) {
                    ChatResultRow(
                        chatId = savedId,
                        title = savedTitle,
                        avatarFileId = null,
                        archived = false,
                        onClick = { onPickLatest(savedId, null) },
                        modifier = Modifier.animateItem().groupedItem(0, chatRows, rowColor),
                    )
                }
            }
            // Klíč i s účtem: při hledání přes víc účtů je společná skupina mezi výsledky dvakrát.
            itemsIndexed(shownChats, key = { _, chat -> resultKey(chat) }) { index, chat ->
                ChatResultRow(
                    chatId = chat.id,
                    title = chat.title,
                    avatarFileId = chat.avatarFileId,
                    archived = chat.isArchived,
                    onClick = { onPickLatest(chat.id, chat.slot) },
                    slot = chat.slot,
                    accounts = chat.slot?.let { search.resultAccounts[it to chat.id] },
                    // Serverové výsledky přibývají za lokálními — plynule, ne skokem.
                    modifier = Modifier.animateItem().groupedItem(index + savedRows, chatRows, rowColor),
                    avatarShape = chat.kind.avatarShape(),
                    avatarColorId = chat.avatarColorId,
                    secret = chat.isSecret,
                )
            }

            /*
             * Sponzorované chaty stojí mezi vlastními a veřejnými výsledky — tam je specifikace
             * reklam chce (`my_results` → sponzorované → `results`). Nadpis „Sponzorováno" říká,
             * že jde o reklamu; sbalit ani skrýt se nedají.
             */
            if (sponsored.isNotEmpty()) {
                item(key = "sponsored-header") {
                    SearchSectionTitle(stringResource(Res.string.sponsored_sponsored))
                }
                itemsIndexed(sponsored, key = { _, ad -> sponsoredRowKey(ad.uniqueId) }) { index, ad ->
                    SponsoredResultRow(
                        ad = ad,
                        onClick = { clicks.onPickSponsored(ad) },
                        onReport = { sponsoredActions.onReport(ad) },
                        modifier = Modifier.animateItem().groupedItem(index, sponsored.size, rowColor),
                    )
                }
            }

            if (global.isNotEmpty()) {
                item(key = "global-header") {
                    SearchSectionTitle(stringResource(Res.string.chats_search_section_global)) {
                        ExpandToggle(global.size, globalExpanded) { globalExpanded = it }
                    }
                }
                val shownGlobal = if (globalExpanded) global else global.take(COLLAPSED_ROWS)
                itemsIndexed(shownGlobal, key = { _, chat -> "global-${resultKey(chat)}" }) { index, chat ->
                    ChatResultRow(
                        chatId = chat.id,
                        title = chat.title,
                        avatarFileId = chat.avatarFileId,
                        archived = false,
                        onClick = { onPickLatest(chat.id, chat.slot) },
                        slot = chat.slot,
                        modifier = Modifier.animateItem().groupedItem(index, shownGlobal.size, rowColor),
                        avatarShape = chat.kind.avatarShape(),
                        avatarColorId = chat.avatarColorId,
                        secret = chat.isSecret,
                    )
                }
            }

            if (foundBookmarks.isNotEmpty()) {
                item(key = "bookmarks-header") {
                    SearchSectionTitle(stringResource(Res.string.profile_bookmarks)) {
                        ExpandToggle(foundBookmarks.size, bookmarksExpanded) { bookmarksExpanded = it }
                    }
                }
                val shownBookmarks = if (bookmarksExpanded || messages.isEmpty()) foundBookmarks else foundBookmarks.take(COLLAPSED_ROWS)
                itemsIndexed(shownBookmarks, key = { _, bookmark -> "bookmark-${bookmark.chatId}-${bookmark.messageId}" }) { index, bookmark ->
                    val title = localSources.chatTitles[bookmark.chatId]
                    LocalResultRow(
                        title = title ?: bookmark.sender.orEmpty(),
                        // U kanálu je odesílatel tentýž jako název — dvakrát by byl šum.
                        sender = bookmark.sender?.takeIf { it != title },
                        timestamp = bookmark.timestamp,
                        text = bookmark.text,
                        icon = Res.drawable.bookmark_filled_24dp,
                        query = trimmed,
                        highlight = highlight,
                        onClick = { onMessageClickLatest(bookmark.chatId, bookmark.messageId, null, null) },
                        modifier = Modifier.animateItem().groupedItem(index, shownBookmarks.size, rowColor),
                    )
                }
            }

            if (foundPhotos.isNotEmpty()) {
                item(key = "photos-header") {
                    SearchSectionTitle(stringResource(Res.string.chats_search_section_photos)) {
                        ExpandToggle(foundPhotos.size, photosExpanded) { photosExpanded = it }
                    }
                }
                val shownPhotos = if (photosExpanded || messages.isEmpty()) foundPhotos else foundPhotos.take(COLLAPSED_ROWS)
                itemsIndexed(shownPhotos, key = { _, photo -> "photo-${photo.chatId}-${photo.messageId}" }) { index, photo ->
                    LocalResultRow(
                        title = localSources.chatTitles[photo.chatId].orEmpty(),
                        sender = null,
                        timestamp = null,
                        text = photo.text,
                        icon = Res.drawable.image_24dp,
                        query = trimmed,
                        highlight = highlight,
                        onClick = { onMessageClickLatest(photo.chatId, photo.messageId, null, null) },
                        modifier = Modifier.animateItem().groupedItem(index, shownPhotos.size, rowColor),
                    )
                }
            }

            if (messages.isNotEmpty()) {
                item(key = "messages-header") {
                    SearchSectionTitle(
                        stringResource(
                            if (searchesPublicPosts(trimmed, filter)) Res.string.search_source_public else Res.string.chats_search_section_messages,
                        ),
                    )
                }
                itemsIndexed(messages, key = { _, found -> "message-${resultKey(found.chat)}-${found.messageId}" }) { index, found ->
                    MessageResultRow(
                        found = found,
                        query = trimmed,
                        highlight = highlight,
                        onClick = { onMessageClickLatest(found.chat.id, found.messageId, found.topicId, found.chat.slot) },
                        modifier = Modifier.groupedItem(index, messages.size, rowColor),
                    )
                }
            }
            if (current && search.messagesLoading && (messages.isNotEmpty() || chatCount > 0)) {
                item(key = "messages-loading") {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        LoadingIndicator()
                    }
                }
            }
        }
    }
}

/** „Zobrazit vše" / „Zobrazit méně" v nadpisu sekce — jen když se sekce do sbalené podoby nevejde. */
@Composable
internal fun ExpandToggle(count: Int, expanded: Boolean, onChange: (Boolean) -> Unit) {
    if (count <= COLLAPSED_ROWS) return
    TextButton(onClick = { onChange(!expanded) }, shapes = ButtonDefaults.shapes()) {
        Text(stringResource(if (expanded) Res.string.chats_search_show_less else Res.string.chats_search_show_all))
    }
}

/** Odsazení seznamů v hledání: spodní systémové lišty a klávesnice. */
@Composable
internal fun resultsPadding(): PaddingValues {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    return PaddingValues(top = 8.dp, bottom = 8.dp + bottom)
}

/** Kolik řádků ukáže sbalená sekce chatů a veřejných výsledků. */
internal const val COLLAPSED_ROWS = 4

/** Kolik položek před koncem už spustí další stránku zpráv. */
private const val LOAD_MORE_THRESHOLD = 5

/**
 * Nadpis skupiny výsledků. Text lícuje s obsahem řádků v bloku jako [GroupTitle] (okraj bloku 16
 * + jeho vlastních 16), tlačítko [action] s okrajem bloku.
 */
@Composable
internal fun SearchSectionTitle(title: String, action: (@Composable RowScope.() -> Unit)? = null) {
    GroupTitle(title, Modifier.heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp), action = action)
}
