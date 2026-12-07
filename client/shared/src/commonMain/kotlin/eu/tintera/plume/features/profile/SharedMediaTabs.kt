package eu.tintera.plume.features.profile

import eu.tintera.plume.resources.profile_calendar
import eu.tintera.plume.resources.event_24dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import org.jetbrains.compose.resources.pluralStringResource
import eu.tintera.plume.resources.invite_subscribers
import eu.tintera.plume.resources.invite_members
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.telegram.RelatedChat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.SearchPill
import eu.tintera.plume.resources.chats_search_clear
import eu.tintera.plume.resources.chats_search_empty
import eu.tintera.plume.resources.chats_search_empty_hint
import eu.tintera.plume.resources.search_off_24dp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_bot_monthly_users
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Společné skupiny nebo podobné kanály: řádky jako členové — avatar, název a počet členů.
 * Ťuknutí otevře chat ([onOpen]).
 */
@Composable
internal fun RelatedChatsList(
    chats: List<RelatedChat>,
    contentPadding: PaddingValues,
    onOpen: (chatId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        modifier = modifier.fillMaxSize(),
    ) {
        itemsIndexed(chats, key = { _, chat -> chat.chatId }) { index, chat ->
            ListItem(
                supportingContent = chat.memberCount?.let { count ->
                    {
                        Text(
                            pluralStringResource(
                                when {
                                    chat.isBot -> Res.plurals.profile_bot_monthly_users
                                    chat.isChannel -> Res.plurals.invite_subscribers
                                    else -> Res.plurals.invite_members
                                },
                                count,
                                count.grouped(),
                            ),
                        )
                    }
                },
                leadingContent = {
                    Avatar(chatId = chat.chatId, title = chat.title, avatarFileId = chat.photoFileId, size = MEMBER_AVATAR_SIZE)
                },
                colors = rowColors(),
                modifier = Modifier
                    .animateItem()
                    .clip(groupItemShape(index, chats.size))
                    .clickable { onOpen(chat.chatId) },
            ) { Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Pole hledání nad záložkou sdíleného obsahu; [query] je jen výchozí text, dál ho drží pole samo. */
internal class SharedSearch(val query: String, val placeholder: String, val onQueryChange: (String) -> Unit)

/**
 * Záložka sdíleného obsahu s hledáním nad seznamem.
 *
 * **Pole hledání NEODJÍŽDÍ se seznamem**, stejně jako u členů: kdo v záložce hledá, hledá proto,
 * že listování nestačí. [nothingFound] ukáže prázdný stav místo seznamu — jen k dotazu, na který
 * server odpověděl, jinak by při psaní dalšího znaku problikával.
 */
@Composable
internal fun SharedTabFrame(
    search: SharedSearch?,
    nothingFound: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** Kalendář médií po dnech (jen záložka Média); `null` = tlačítko není. */
    onOpenCalendar: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    Column(modifier.fillMaxSize()) {
        if (onOpenCalendar != null) {
            // Stojí tam, kde jiné záložky mají pole hledání: média se hledají podle data.
            FilledTonalButton(
                onClick = onOpenCalendar,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                    bottom = 8.dp,
                ),
            ) {
                Icon(
                    painterResource(Res.drawable.event_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.profile_calendar))
            }
        }
        if (search != null) {
            SearchPill(
                initialQuery = search.query,
                onQueryChange = search.onQueryChange,
                placeholder = search.placeholder,
                clearDescription = stringResource(Res.string.chats_search_clear),
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                ),
            )
        }
        if (nothingFound) {
            IntroEmptyState(
                icon = Res.drawable.search_off_24dp,
                title = stringResource(Res.string.chats_search_empty),
                text = stringResource(Res.string.chats_search_empty_hint),
                containerColor = Color.Transparent,
                modifier = Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
            )
        } else {
            content()
        }
    }
}

/** Řádky záložek jsou světlé bloky na tónované stránce, jako chaty v seznamu. */
@Composable
internal fun rowColors() = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.groupRow)

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun TabLoading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

/** Ztmavení obalu pod tlačítkem přehrání. */
internal val MEMBER_AVATAR_SIZE = 40.dp
