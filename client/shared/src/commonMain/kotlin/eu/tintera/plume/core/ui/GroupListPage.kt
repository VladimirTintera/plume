package eu.tintera.plume.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Stránka z bloků řádků pod lištou `Scaffold`u (proxy, textové zkratky, složky chatů, sady
 * samolepek, pozvánky, žádosti o vstup): odsazení od okrajů a od lišty podle [padding], rozestup
 * řádků bloku a nahoře případně vysvětlující věta [help].
 */
@Composable
internal fun GroupListPage(
    padding: PaddingValues,
    help: String? = null,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(GROUP_ITEM_SPACING),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (help != null) {
            item(key = "help") {
                Text(
                    help,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
        content()
    }
}

/**
 * Řádek bloku, který do něj přidává (Nová složka, Vytvořit odkaz, Přidat proxy, Přidat zkratku):
 * plus v akcentovém kolečku a popisek v akcentu. Stojí jako první řádek bloku, [shape] je jeho
 * tvar podle místa v bloku (`groupItemShape`).
 */
@Composable
internal fun GroupAddRow(
    text: String,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
) {
    ListItem(
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { CircleRowIcon(Res.drawable.add_24dp, accent = true) },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.groupRow,
            headlineColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier.clip(shape).clickable(enabled = enabled, onClick = onClick),
    ) { Text(text) }
}

/**
 * Ikona v tónovaném kolečku na začátku řádku bloku (složky, pozvánky, proxy): akce nebo platná
 * položka v akcentu, ostatní tlumeně.
 */
@Composable
internal fun CircleRowIcon(icon: DrawableResource, accent: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
