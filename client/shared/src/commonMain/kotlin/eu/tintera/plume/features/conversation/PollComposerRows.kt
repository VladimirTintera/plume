package eu.tintera.plume.features.conversation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.POLL_ANSWER_MAX
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.groupItemShape
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_box_filled_24dp
import eu.tintera.plume.resources.check_box_outline_blank_24dp
import eu.tintera.plume.resources.check_circle_filled_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.poll_compose_answer
import eu.tintera.plume.resources.poll_compose_mark_correct
import eu.tintera.plume.resources.poll_compose_remove_answer
import eu.tintera.plume.resources.radio_button_unchecked_24dp
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.core.telegram.PollDraftMedia
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.ui.GroupTextField

/** Řádek s hodnotou vpravo; ťuknutí otevře výběr. */
@Composable
internal fun ValueRow(label: String, value: String, shape: Shape, onClick: () -> Unit, valueIsError: Boolean = false) {
    Surface(shape = shape, color = MaterialTheme.colorScheme.groupRow, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (valueIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * Pole odpovědi. V kvízu vlevo kolečko (jedna správná) nebo zaškrtávátko (víc správných), kterým
 * se označuje správná odpověď; vpravo křížek na odebrání.
 */
@Composable
internal fun AnswerField(
    index: Int,
    value: String,
    count: Int,
    quiz: Boolean,
    multiple: Boolean,
    correct: Boolean,
    removable: Boolean,
    media: PollDraftMedia?,
    onChooseMedia: (PollMediaKind) -> Unit,
    onRemoveMedia: () -> Unit,
    onValueChange: (String) -> Unit,
    onToggleCorrect: () -> Unit,
    onRemove: () -> Unit,
) {
    val markLabel = stringResource(Res.string.poll_compose_mark_correct)
    GroupTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(Res.string.poll_compose_answer, index + 1),
        max = POLL_ANSWER_MAX,
        shape = groupItemShape(index, count),
        singleLine = true,
        leading = if (quiz) {
            {
                IconButton(
                    onClick = onToggleCorrect,
                    enabled = value.isNotBlank(),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(
                        painter = painterResource(
                            when {
                                correct && multiple -> Res.drawable.check_box_filled_24dp
                                correct -> Res.drawable.check_circle_filled_24dp
                                multiple -> Res.drawable.check_box_outline_blank_24dp
                                else -> Res.drawable.radio_button_unchecked_24dp
                            },
                        ),
                        contentDescription = markLabel,
                        tint = if (correct) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            null
        },
        // Příloha jen u odpovědi s textem: prázdné pole se neposílá a příloha by se s ním ztratila.
        trailing = if (removable || value.isNotBlank()) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (value.isNotBlank()) {
                        MediaSlot(media = media, kinds = PollMediaKind.entries, onChoose = onChooseMedia, onRemove = onRemoveMedia)
                    }
                    if (removable) {
                        IconButton(onClick = onRemove, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                painterResource(Res.drawable.close_24dp),
                                contentDescription = stringResource(Res.string.poll_compose_remove_answer),
                            )
                        }
                    }
                }
            }
        } else {
            null
        },
    )
}
