package eu.tintera.plume.features.chats

import eu.tintera.plume.ui.model.ChatSearchState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.resources.chats_search_remove_recent
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListScope
import eu.tintera.plume.resources.history_24dp
import eu.tintera.plume.resources.chats_search_queries
import org.jetbrains.compose.resources.DrawableResource
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.groupedItem
import eu.tintera.plume.resources.chats_search_remove_top
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.ui.components.avatarShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.resources.chats_search_clear_recent
import eu.tintera.plume.resources.chats_search_people
import eu.tintera.plume.resources.chats_search_recent
import eu.tintera.plume.resources.tag_24dp
import eu.tintera.plume.resources.chats_search_tags
import eu.tintera.plume.resources.chats_search_recommended
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Suggestions(
    search: ChatSearchState,
    onPick: (Long) -> Unit,
    /** Hledaný výraz nebo hashtag z historie: vloží se do pole a hledá se znovu. */
    onPickQuery: (String) -> Unit,
    actions: SuggestionActions,
) {
    var recommendedExpanded by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = resultsPadding()) {
        if (search.top.isNotEmpty()) {
            item(key = "top-header") { SearchSectionTitle(stringResource(Res.string.chats_search_people)) }
            item(key = "top") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    items(search.top, key = { it.id }) { chat ->
                        TopChat(chat, onClick = { onPick(chat.id) }, onRemove = { actions.onRemoveTop(chat.id) })
                    }
                }
            }
        }

        // Výrazy hned pod lidmi: je jich pár, kdežto nedávných chatů bývají desítky.
        textHistory(
            key = "query",
            title = Res.string.chats_search_queries,
            icon = Res.drawable.history_24dp,
            entries = search.queries,
            onPick = onPickQuery,
            onRemove = actions.onRemoveQuery,
            onClear = actions.onClearQueries,
        )

        if (search.recent.isNotEmpty()) {
            item(key = "recent-header") {
                SearchSectionTitle(stringResource(Res.string.chats_search_recent)) {
                    TextButton(onClick = actions.onClear, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.chats_search_clear_recent)) }
                }
            }
            itemsIndexed(search.recent, key = { _, chat -> "recent-${chat.id}" }) { index, chat ->
                ChatResultRow(
                    chat = chat,
                    archived = chat.isArchived,
                    onClick = { onPick(chat.id) },
                    modifier = Modifier.animateItem().groupedItem(index, search.recent.size, MaterialTheme.colorScheme.groupRow),
                    onRemove = { actions.onRemoveRecent(chat.id) },
                )
            }
        }

        textHistory(
            key = "tag",
            title = Res.string.chats_search_tags,
            icon = Res.drawable.tag_24dp,
            entries = search.tags,
            onPick = onPickQuery,
            onRemove = actions.onRemoveTag,
            onClear = actions.onClearTags,
        )

        if (search.recommended.isNotEmpty()) {
            item(key = "recommended-header") {
                SearchSectionTitle(stringResource(Res.string.chats_search_recommended)) {
                    ExpandToggle(search.recommended.size, recommendedExpanded) { recommendedExpanded = it }
                }
            }
            val shown = if (recommendedExpanded) search.recommended else search.recommended.take(COLLAPSED_ROWS)
            itemsIndexed(shown, key = { _, chat -> "recommended-${chat.id}" }) { index, chat ->
                ChatResultRow(
                    chat = chat,
                    archived = false,
                    onClick = { onPick(chat.id) },
                    modifier = Modifier.animateItem().groupedItem(index, shown.size, MaterialTheme.colorScheme.groupRow),
                )
            }
        }
    }
}

/**
 * Sekce historie textů (hledané výrazy, hashtagy): nadpis s „Vymazat" a řádky s ikonou a křížkem.
 * Ťuknutí na řádek vloží text do pole. Bez položek nic.
 */
private fun LazyListScope.textHistory(
    key: String,
    title: StringResource,
    icon: DrawableResource,
    entries: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (entries.isEmpty()) return
    item(key = "$key-header") {
        SearchSectionTitle(stringResource(title)) {
            TextButton(onClick = onClear, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.chats_search_clear_recent)) }
        }
    }
    itemsIndexed(entries, key = { _, entry -> "$key-$entry" }) { index, entry ->
        ListItem(
            leadingContent = { Icon(painterResource(icon), contentDescription = null) },
            trailingContent = {
                IconButton(onClick = { onRemove(entry) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.chats_search_remove_recent))
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.animateItem()
                .groupedItem(index, entries.size, MaterialTheme.colorScheme.groupRow)
                .clickable { onPick(entry) },
        ) { Text(entry, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/**
 * Nejčastější člověk: avatar a pod ním křestní jméno, jako řádek „lidí" v oficiálních klientech.
 * Podržení nabídne „Odebrat z návrhů" — Telegram ho tam vrátí, až si spolu zase budou psát často.
 */
@Composable
private fun TopChat(chat: ChatSummary, onClick: () -> Unit, onRemove: () -> Unit) {
    val title = chatTitle(chat.id, chat.title)
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .width(TOP_CHAT_WIDTH)
                .clip(MaterialTheme.shapes.medium)
                // Odezvu na podržení dělá `combinedClickable` sám.
                .contextClickable(onClick = onClick, onLongClick = { menuOpen = true })
                .padding(vertical = 8.dp),
        ) {
            Avatar(
                chatId = chat.avatarColorId,
                title = chat.title,
                avatarFileId = chat.avatarFileId,
                size = 52.dp,
                isSavedMessages = isSavedMessages(chat.id),
                shape = chat.kind.avatarShape(),
            )
            Text(
                // Jen první slovo — celé jméno se pod avatar nevejde a useknuté nic neřekne.
                title.substringBefore(' '),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ExpressiveMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            groups = listOf(
                listOf(
                    MenuAction(stringResource(Res.string.chats_search_remove_top), Res.drawable.close_24dp) {
                        menuOpen = false
                        onRemove()
                    },
                ),
            ),
        )
    }
}

/** Úklid návrhů pod prázdným dotazem; jeden objekt místo tří parametrů hledání. */
class SuggestionActions(
    val onClear: () -> Unit,
    val onRemoveRecent: (chatId: Long) -> Unit,
    val onRemoveTop: (chatId: Long) -> Unit,
    val onRemoveTag: (tag: String) -> Unit = {},
    val onClearTags: () -> Unit = {},
    val onRemoveQuery: (query: String) -> Unit = {},
    val onClearQueries: () -> Unit = {},
)

private val TOP_CHAT_WIDTH = 76.dp
