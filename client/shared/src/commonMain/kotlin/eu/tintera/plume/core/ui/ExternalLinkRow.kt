package eu.tintera.plume.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.open_in_new_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Řádek, který vede VEN z aplikace — do prohlížeče (zdrojáky, podmínky) nebo do systémového
 * nastavení (povolení notifikací, zvuk kanálu). Ikona vpravo to říká předem, aby se nečekala
 * další obrazovka Nastavení. Leží v bloku řádků, plochu mu dává blok (proto průhledný).
 *
 * [summaryColor] jen pro stav, který je potřeba napravit (chybová barva u zakázaných
 * celoobrazovkových hovorů).
 */
@Composable
fun ExternalLinkRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: DrawableResource? = null,
    summaryColor: Color = Color.Unspecified,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        supportingContent = summary?.let { { Text(it, color = summaryColor) } },
        trailingContent = { Icon(painterResource(Res.drawable.open_in_new_24dp), contentDescription = null) },
        modifier = modifier.clickable(onClick = onClick),
    ) { Text(title) }
}
