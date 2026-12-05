package eu.tintera.plume.features.conversation

import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import eu.tintera.plume.core.shortcuts.TextShortcut
import eu.tintera.plume.core.shortcuts.shortcutText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bolt_filled_24dp
import org.jetbrains.compose.resources.painterResource

/**
 * Vlastní textové zkratky k rozepsanému `/…` u kurzoru: název a začátek textu. Tentýž plovoucí
 * panel jako hashtagy a příkazy ([FloatingSuggestion]); ťuknutí nahradí `/…` textem zkratky
 * a nic neodešle (na rozdíl od příkazu bota).
 */
@Composable
internal fun ShortcutSuggestionsPanel(
    shortcuts: List<TextShortcut>,
    visible: Boolean,
    onPick: (TextShortcut) -> Unit,
    glass: Modifier = Modifier,
) {
    SuggestionList(shortcuts, visible, key = { it.id }, glass = glass) { shortcut ->
        ListItem(
            colors = FloatingSuggestionColors.listItem(),
            leadingContent = { Icon(painterResource(Res.drawable.bolt_filled_24dp), contentDescription = null) },
            supportingContent = {
                Text(shortcut.text.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            modifier = Modifier.clickable { onPick(shortcut) },
        ) {
            Text(shortcutText(shortcut.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

