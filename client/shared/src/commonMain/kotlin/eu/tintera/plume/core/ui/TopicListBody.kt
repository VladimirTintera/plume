package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource

/**
 * Obsah obrazovky se seznamem témat nebo vláken (Uložené zprávy, přímé zprávy kanálu) pod
 * lištou `Scaffold`u s `contentWindowInsets = WindowInsets(0)`: do načtení ([topics] `null`)
 * čekání, prázdný seznam jako [IntroEmptyState], jinak seznam bloků, který jede pod navigační
 * lištu (spodek si bere `contentPadding`).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> TopicListBody(
    padding: PaddingValues,
    topics: List<T>?,
    emptyIcon: DrawableResource,
    emptyTitle: String,
    emptyText: String,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.(List<T>) -> Unit,
) {
    when {
        topics == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        topics.isEmpty() -> IntroEmptyState(
            icon = emptyIcon,
            title = emptyTitle,
            text = emptyText,
            modifier = Modifier.padding(padding),
        )
        else -> {
            val bottom = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues()
            LazyColumn(
                state = state,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = bottom.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
                modifier = Modifier.fillMaxSize(),
            ) { content(topics) }
        }
    }
}
