package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.ReportNothingToPick
import org.jetbrains.compose.resources.DrawableResource

/**
 * Obsah obrazovky se seznamem řádků bloku uprostřed v šířce pro čtení ([ContentWidth.Reading];
 * přehled kanálů): do načtení ([items] `null`) čekání, prázdný seznam jako
 * [IntroEmptyState], jinak seznam. Bez vodorovného okraje — řádky bloku (`groupedItem`) si ho
 * dávají samy. Prázdný seznam to ohlásí shellu ([ReportNothingToPick]): na široké ploše pak
 * prázdný stav dostane celou plochu místo panelu vedle placeholderu.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ReadingListBody(
    padding: PaddingValues,
    items: List<T>?,
    emptyIcon: DrawableResource,
    emptyTitle: String,
    emptyText: String,
    content: LazyListScope.(List<T>) -> Unit,
) {
    ReportNothingToPick(items?.isEmpty() == true)
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        val width = Modifier.widthIn(max = ContentWidth.Reading)
        when {
            items == null -> Box(width.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            items.isEmpty() -> IntroEmptyState(
                icon = emptyIcon,
                title = emptyTitle,
                text = emptyText,
                modifier = width.padding(top = 48.dp),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
                modifier = width.fillMaxSize(),
            ) { content(items) }
        }
    }
}
