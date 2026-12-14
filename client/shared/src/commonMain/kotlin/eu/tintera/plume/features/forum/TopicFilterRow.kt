package eu.tintera.plume.features.forum

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.TopicFilter
import eu.tintera.plume.core.telegram.TopicStateFilter
import eu.tintera.plume.core.ui.CustomEmojiImage
import eu.tintera.plume.core.ui.SearchPill
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chats_search_clear
import eu.tintera.plume.resources.forum_topics_filter
import eu.tintera.plume.resources.forum_topics_filter_closed
import eu.tintera.plume.resources.forum_topics_filter_icon
import eu.tintera.plume.resources.forum_topics_filter_open
import eu.tintera.plume.resources.forum_topics_search
import org.jetbrains.compose.resources.stringResource

/**
 * Hledání podle názvu jako první položka seznamu, ne v liště: odjede s obsahem a u pár témat
 * nepřekáží. Hledá server (`getForumTopics` s dotazem), takže najde i téma, které ještě není
 * načtené. Pod ním filtr ([TopicFilterRow]) — ten v chatu s botem není: TDLib tam chce ikonu 0
 * a oba přepínače vypnuté.
 */
internal fun LazyListScope.topicSearchItems(state: ForumTopicsState, viewModel: ForumTopicsViewModel) {
    item(key = "search") {
        SearchPill(
            initialQuery = "",
            onQueryChange = viewModel::search,
            placeholder = stringResource(Res.string.forum_topics_search),
            clearDescription = stringResource(Res.string.chats_search_clear),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
    }
    if (!state.rights.inBotChat) {
        item(key = "filters") {
            TopicFilterRow(
                filter = state.filter,
                icons = state.popularIcons,
                onState = viewModel::toggleStateFilter,
                onIcon = viewModel::toggleIconFilter,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }
}

/**
 * Zúžení seznamu témat (TDLib 1.8.71): otevřená / uzavřená a ikony, které skupina používá
 * nejčastěji ([icons]). Jeden stav a jedna ikona naráz, ťuknutí na vybraný čip ho vypne — jako
 * filtr štítků v seznamu chatů. Vodorovně roluje, když se ikony nevejdou.
 */
@Composable
internal fun TopicFilterRow(
    filter: TopicFilter,
    icons: List<Long>,
    onState: (TopicStateFilter) -> Unit,
    onIcon: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.forum_topics_filter)
    val iconDescription = stringResource(Res.string.forum_topics_filter_icon)
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(TopicStateFilter.Open to Res.string.forum_topics_filter_open, TopicStateFilter.Closed to Res.string.forum_topics_filter_closed)
            .forEach { (state, label) ->
                FilterChip(
                    selected = filter.state == state,
                    onClick = { onState(state) },
                    label = { Text(stringResource(label)) },
                    shapes = FilterChipDefaults.shapes(),
                )
            }
        icons.forEach { id ->
            FilterChip(
                selected = filter.iconCustomEmojiId == id,
                onClick = { onIcon(id) },
                label = { CustomEmojiImage(id = id, fallback = "", modifier = Modifier.size(ICON_SIZE)) },
                shapes = FilterChipDefaults.shapes(),
                modifier = Modifier.semantics { contentDescription = iconDescription },
            )
        }
    }
}

private val ICON_SIZE = 20.dp
