package eu.tintera.plume.features.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.profile_story_albums_all
import org.jetbrains.compose.resources.stringResource

/**
 * Řada čipů nad mřížkou záložky profilu: „Vše" a za ním [items] (alba příběhů, sbírky dárků).
 * Vybraný je ten s id [selected]; `null` = Vše.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> AllOrOneChips(
    items: List<T>,
    selected: Int?,
    id: (T) -> Int,
    onSelect: (Int?) -> Unit,
    label: @Composable (T) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        item(key = "all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(Res.string.profile_story_albums_all)) },
                shapes = FilterChipDefaults.shapes(),
            )
        }
        items(items, key = id) { item ->
            FilterChip(
                selected = selected == id(item),
                onClick = { onSelect(id(item)) },
                label = { label(item) },
                shapes = FilterChipDefaults.shapes(),
            )
        }
    }
}
