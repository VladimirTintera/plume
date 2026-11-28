package eu.tintera.plume.wear

import androidx.compose.foundation.layout.Arrangement
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.ui.model.restrictionText
import eu.tintera.plume.ui.model.votesText
import eu.tintera.plume.ui.model.subtitleText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import eu.tintera.plume.core.telegram.ChatPoll
import eu.tintera.plume.core.telegram.PollAnswer
import eu.tintera.plume.core.telegram.QuizMark
import eu.tintera.plume.core.telegram.quizMark
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.poll_percent
import eu.tintera.plume.resources.poll_results_hidden
import eu.tintera.plume.resources.poll_vote_button
import org.jetbrains.compose.resources.stringResource

/**
 * Anketa nebo kvíz v bublině. Ťuknout na odpověď je akce na pár vteřin, ke které se hodinky
 * hodí — proto hlasování, ne jen výsledky.
 *
 * - **Jedna odpověď**: ťuknutí rovnou hlasuje ([onVote]), bez potvrzení — jako na telefonu.
 * - **Víc odpovědí**: zaškrtávací tlačítka a pod nimi „Hlasovat".
 * - **Výsledky** (po hlasování nebo po skončení, [ChatPoll.showsResults]): pruh s procenty za
 *   textem odpovědi, vybraná s fajfkou; u kvízu správná v barvě `primary`, špatně vybraná v `error`.
 * - Nový stav (hlas, cizí hlasy, ukončení) přijde od TDLib jako upravená zpráva — tu konverzace
 *   už odebírá, takže se nic nepřepočítává tady.
 */
@Composable
fun MessagePoll(poll: ChatPoll, outgoing: Boolean, onVote: (List<Int>) -> Unit) {
    val onBubble = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(poll.subtitleText(nowSeconds = System.currentTimeMillis() / 1000).resolve(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(poll.question, style = MaterialTheme.typography.titleSmall, color = onBubble)
        when {
            poll.isVoting -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
            poll.canVote && poll.multipleAnswers -> MultipleChoice(poll, onVote)
            // Obrysová tlačítka: tónová výplň má barvu příchozí bubliny a tlačítka v ní zmizela
            // (ověřeno na emulátoru, stejná past jako přehrát u hlasovky).
            poll.canVote -> poll.options.forEach { option ->
                OutlinedButton(
                    onClick = { onVote(listOf(option.index)) },
                    label = { Text(option.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            poll.showsResults -> poll.options.forEach { option -> ResultRow(poll, option, onBubble) }
            else -> poll.options.forEach { option ->
                Text("• ${option.text}", style = MaterialTheme.typography.bodySmall, color = onBubble)
            }
        }
        restrictionText(poll)?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            poll.votesText().resolve(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MultipleChoice(poll: ChatPoll, onVote: (List<Int>) -> Unit) {
    var selected by remember(poll.question, poll.options.size) { mutableStateOf(emptySet<Int>()) }
    poll.options.forEach { option ->
        CheckboxButton(
            checked = option.index in selected,
            onCheckedChange = { checked -> selected = if (checked) selected + option.index else selected - option.index },
            label = { Text(option.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Button(
        onClick = { onVote(selected.sorted()) },
        enabled = selected.isNotEmpty(),
        label = { Text(stringResource(Res.string.poll_vote_button)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Odpověď s výsledkem: pruh za textem v šířce procent (kreslený `drawBehind`, ne prvek — výška
 * řádku je výška textu), procenta vpravo, vybraná s fajfkou.
 */
@Composable
private fun ResultRow(poll: ChatPoll, option: PollAnswer, onBubble: Color) {
    val mark = poll.quizMark(option)
    val barColor = when (mark) {
        QuizMark.Correct -> MaterialTheme.colorScheme.primary
        QuizMark.Wrong -> MaterialTheme.colorScheme.error
        null -> onBubble
    }.copy(alpha = 0.25f)
    val fraction = option.percentage.coerceIn(0, 100) / 100f
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .drawBehind { drawRect(barColor, size = Size(size.width * fraction, size.height)) }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (option.isChosen) "✓ ${option.text}" else option.text,
            style = MaterialTheme.typography.bodySmall,
            color = onBubble,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Text(stringResource(Res.string.poll_percent, option.percentage), style = MaterialTheme.typography.labelSmall, color = onBubble)
    }
}

/**
 * Proč hlasovat nejde (`restrictionText` z :client:ui-model, jako na telefonu), a po hlasování,
 * že výsledky přijdou až po skončení — na hodinkách bez dalšího řádku, kam by to šlo napsat.
 */
@Composable
private fun restrictionText(poll: ChatPoll): String? =
    poll.restrictionText?.let { stringResource(it) }
        ?: stringResource(Res.string.poll_results_hidden).takeIf { poll.hasVoted && !poll.canSeeResults }
