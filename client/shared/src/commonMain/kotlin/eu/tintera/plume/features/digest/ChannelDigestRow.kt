package eu.tintera.plume.features.digest

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.GROUP_BREAK_SPACING
import eu.tintera.plume.core.ui.WithTooltip
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.ui.asRelativeTime
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.animatedGroupItemShape
import eu.tintera.plume.core.ui.groupPress
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auto_awesome_24dp
import eu.tintera.plume.resources.chats_action_mark_read
import eu.tintera.plume.resources.chats_muted
import eu.tintera.plume.resources.digest_last_post_label
import eu.tintera.plume.resources.digest_summarizing
import eu.tintera.plume.resources.digest_summary_label
import eu.tintera.plume.resources.digest_unread
import eu.tintera.plume.resources.digest_waiting
import eu.tintera.plume.resources.done_all_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.ui.components.SectionedCard
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Kanál v přehledu jako **karta rozdělená na díly** ([SectionedCard], jako citace nad odpovědí
 * v konverzaci): horní díl je řádek kanálu (název, u ztlumeného se symbolem ztlumení jako v seznamu
 * chatů, počet nepřečtených, bez shrnutí i poslední příspěvek), spodní díl shrnutí od modelu
 * v tónové ploše přes celou šířku. Každý kanál je samostatná karta v tvaru řádku bloku, od další
 * ji dělí mezera bloku ([GROUP_BREAK_SPACING]). Ťuknutí kamkoli na kartu kanál otevře (a vyčlení
 * se celá, [animatedGroupItemShape]), fajfky vpravo ho označí jako přečtený — přehled je místo,
 * kde se kanály vyřizují.
 */
@Composable
internal fun DigestRow(
    channel: DigestChannel,
    first: Boolean,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = channel.summary
    val summarizing = stringResource(Res.string.digest_summarizing)
    val waiting = stringResource(Res.string.digest_waiting)
    val summaryContent: (@Composable () -> Unit)? = when (summary) {
        is DigestSummary.Done -> { { SummaryText(summary.text) } }
        is DigestSummary.Running -> { { if (summary.text.isBlank()) Pending(summarizing) else SummaryText(summary.text) } }
        DigestSummary.Waiting -> { { Pending(waiting) } }
        DigestSummary.NotRequested, DigestSummary.Failed, DigestSummary.None -> null
    }
    val summaryColor = MaterialTheme.colorScheme.tertiaryContainer
    var pressed by remember { mutableStateOf(false) }
    SectionedCard(
        shape = animatedGroupItemShape(first = true, last = true, selected = false, pressed = pressed),
        color = MaterialTheme.colorScheme.groupRow,
        modifier = modifier
            .padding(top = if (first) 0.dp else GROUP_BREAK_SPACING)
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .groupPress { pressed = it }
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        inner = Modifier.clickable(onClick = onClick),
    ) {
        section { DigestChannelPart(channel, showLastPost = summaryContent == null, onMarkRead = onMarkRead) }
        summaryContent?.let { section(summaryColor) { SummaryPart(it) } }
    }
}

/** Horní díl karty: avatar, hlavička, počet nepřečtených, bez shrnutí poslední příspěvek a fajfky. */
@Composable
private fun DigestChannelPart(
    channel: DigestChannel,
    showLastPost: Boolean,
    onMarkRead: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(chatId = channel.chatId, title = channel.title, avatarFileId = channel.avatarFileId, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            DigestRowHeader(channel)
            Text(
                pluralStringResource(Res.plurals.digest_unread, channel.unread, channel.unread),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (showLastPost) LastPost(channel.lastPreview?.resolve().orEmpty())
        }
        val readLabel = stringResource(Res.string.chats_action_mark_read)
        WithTooltip(readLabel) {
            IconButton(onClick = onMarkRead, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.done_all_24dp), contentDescription = readLabel)
            }
        }
    }
}

/** Název, u ztlumeného kanálu symbol ztlumení hned za ním, a čas poslední zprávy. */
@Composable
private fun DigestRowHeader(channel: DigestChannel) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                channel.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (channel.isMuted) {
                Icon(
                    painterResource(Res.drawable.notifications_off_24dp),
                    contentDescription = stringResource(Res.string.chats_muted),
                    tint = secondary,
                    modifier = Modifier.padding(start = 4.dp).size(14.dp),
                )
            }
        }
        Text(
            channel.lastTimestamp.asRelativeTime(),
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = secondary,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * Spodní díl karty: text od modelu v tónové ploše (plochu kreslí karta) se štítkem „✦ Shrnutí" — má být na první pohled
 * vidět, že to nenapsal kanál. Přes celou šířku karty (ne odsazený pod název), takže má text víc
 * místa. Díl stojí už během čekání, takže při doběhnutí textu nic neposkočí.
 */
@Composable
private fun SummaryPart(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Akcent ověřený proti ploše dílu: v paletě se zvýšeným kontrastem `tertiary`
        // na `tertiaryContainer` splývá (viz `accentOn`).
        val accent = accentOn(colors.tertiaryContainer, colors.tertiary, colors.onTertiaryContainer)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(Res.drawable.auto_awesome_24dp),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(Res.string.digest_summary_label),
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        CompositionLocalProvider(LocalContentColor provides colors.onTertiaryContainer) { content() }
    }
}

/** Celé shrnutí, bez ořezu: přehled je na čtení a řádek se rozroste, jak model píše. */
@Composable
private fun SummaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** Bez shrnutí (mimo dávku, žádný model, chyba, samé fotky): začátek posledního příspěvku, označený jako takový. */
@Composable
private fun LastPost(preview: String) {
    if (preview.isBlank()) return
    Column(Modifier.padding(top = 4.dp)) {
        Text(
            stringResource(Res.string.digest_last_post_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            preview.replace('\n', ' '),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = LAST_POST_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Pending(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LoadingIndicator(Modifier.size(20.dp), color = LocalContentColor.current)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** Náhled poslední zprávy je jen ochutnávka — celý příspěvek je o ťuknutí dál, v kanálu. */
private const val LAST_POST_MAX_LINES = 2
