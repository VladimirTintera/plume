package eu.tintera.plume.features.conversation

import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MentionCandidate
import eu.tintera.plume.core.telegram.usernameMention
import eu.tintera.plume.core.ui.Avatar

/**
 * Napovídání zmínky nad vstupním polem: členové skupiny k rozepsanému `@…` u kurzoru.
 *
 * **Tentýž panel jako napovídání příkazů** ([BotCommandsPanel]) a výsledky inline bota — nad
 * polem, se stropem výšky, a plave, takže konverzace pod ním neposkakuje ([FloatingSuggestion]); mění se s každým písmenem a klávesnice musí zůstat otevřená.
 * Řádek nese tvář, jméno a `@uživatelské jméno`, když ho člen má: podle něj se pozná, jestli se
 * vloží `@jmeno`, nebo zmínka jménem.
 */
@Composable
internal fun MentionSuggestionsPanel(
    candidates: List<MentionCandidate>,
    visible: Boolean,
    onPick: (MentionCandidate) -> Unit,
    /** Mléčné sklo nad seznamem zpráv (viz [FloatingSuggestion]). */
    glass: Modifier = Modifier,
) {
    SuggestionList(candidates, visible, key = { it.userId }, glass = glass) { candidate ->
        ListItem(
            colors = FloatingSuggestionColors.listItem(),
            leadingContent = {
                Avatar(
                    chatId = candidate.userId,
                    title = candidate.name,
                    avatarFileId = candidate.avatarFileId,
                    size = AVATAR_SIZE,
                )
            },
            supportingContent = candidate.username?.let {
                { Text(usernameMention(it), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            modifier = Modifier.clickable { onPick(candidate) },
        ) {
            Text(candidate.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val AVATAR_SIZE = 40.dp
