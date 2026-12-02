package eu.tintera.plume.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource

/**
 * Nabídka nad vláknem v seznamu (podržení [TopicListRow]: téma skupiny, téma Uložených zpráv,
 * vlákno přímých zpráv): nahoře ikona nebo avatar vlákna [icon] a jeho název, pod nimi blok
 * akcí. Nevratná akce ([MenuAction.destructive]) je v chybové barvě a patří na konec; ťuknutí
 * sheet nejdřív zavře, pak akci provede (potvrzovací dialog tak nestojí nad sheetem).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicMenuSheet(
    title: String,
    actions: List<MenuAction>,
    onDismiss: () -> Unit,
    icon: @Composable (size: Dp) -> Unit,
) {
    ModalBottomSheet(sheetState = rememberExpandedSheetState(), onDismissRequest = onDismiss) {
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 16.dp, bottom = 12.dp),
            ) {
                icon(32.dp)
                SheetTitle(title, maxLines = 1)
            }
            actions.forEachIndexed { index, action ->
                val color = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                ListItem(
                    leadingContent = action.icon?.let { icon -> { Icon(painterResource(icon), contentDescription = null) } },
                    colors = ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.groupRow,
                        headlineColor = color,
                        leadingIconColor = color,
                    ),
                    modifier = Modifier
                        .clip(groupItemShape(index, actions.size))
                        .clickable {
                            onDismiss()
                            action.onClick()
                        },
                ) { Text(action.label) }
            }
        }
    }
}
