package eu.tintera.plume.features.conversation

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import eu.tintera.plume.core.telegram.BotCommandItem

/**
 * Příkazy botů nad vstupním polem: napovídání po napsání „/" a seznam z tlačítka u pole.
 *
 * **Nad polem, ne ve sheetu**, jako vlastní klávesnice bota (`ReplyKeyboardPanel`): napovídání
 * se mění s každým písmenem a sheet by se o klávesnici přetahoval. Ťuknutí příkaz rovnou pošle
 * — tak to dělají oficiální klienti; příkaz s argumentem se dopíše do pole ručně.
 *
 * Plave nad polem a místo nezabírá ([FloatingSuggestion]): mění se s každým písmenem
 * a konverzace pod ní nemá poskakovat.
 *
 * Strop výšky a rolování má [SuggestionList], tentýž jako u zmínek, hashtagů a zkratek.
 */
@Composable
internal fun BotCommandsPanel(
    commands: List<BotCommandItem>,
    visible: Boolean,
    onPick: (BotCommandItem) -> Unit,
    /** Mléčné sklo nad seznamem zpráv (viz [FloatingSuggestion]). */
    glass: Modifier = Modifier,
) {
    // Ve skupině může mít stejný příkaz víc botů; klíč je proto celý posílaný text.
    SuggestionList(commands, visible, key = { it.text }, glass = glass) { command ->
        ListItem(
            colors = FloatingSuggestionColors.listItem(),
            supportingContent = command.description.takeIf { it.isNotBlank() }?.let {
                { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            },
            modifier = Modifier.clickable { onPick(command) },
        ) {
            Text(
                command.text,
                style = MaterialTheme.typography.bodyLarge,
                color = FloatingSuggestionColors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

