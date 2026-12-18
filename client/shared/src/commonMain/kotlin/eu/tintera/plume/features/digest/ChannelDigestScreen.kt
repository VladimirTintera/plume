package eu.tintera.plume.features.digest

import eu.tintera.plume.core.ui.ReadingListBody
import eu.tintera.plume.core.ui.BackButton
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.ui.asRelativeTime
import eu.tintera.plume.core.ui.groupRow
import eu.tintera.plume.core.ui.groupedItem
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auto_awesome_24dp
import eu.tintera.plume.resources.digest_ai_missing
import eu.tintera.plume.resources.digest_ai_note
import eu.tintera.plume.resources.digest_ai_off
import eu.tintera.plume.resources.digest_empty
import eu.tintera.plume.resources.digest_empty_title
import eu.tintera.plume.resources.digest_last_post_label
import eu.tintera.plume.resources.digest_open_settings
import eu.tintera.plume.resources.digest_subtitle
import eu.tintera.plume.resources.digest_summary_label
import eu.tintera.plume.resources.digest_summarizing
import eu.tintera.plume.resources.digest_title
import eu.tintera.plume.resources.digest_unread
import eu.tintera.plume.resources.digest_waiting
import eu.tintera.plume.resources.summarize_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * **Přehled kanálů**: ztlumené kanály s novými příspěvky za posledních 24 hodin, u každého
 * shrnutí od modelu v zařízení (celé, v bloku se štítkem), jak postupně dobíhají. Nahoře věta, že shrnutí píše model (a že se
 * může splést), nebo kde model zapnout či stáhnout. Ťuknutí na kanál ho otevře.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChannelDigestScreen(
    viewModel: ChannelDigestViewModel,
    onBack: () -> Unit,
    onOpenChannel: (chatId: Long) -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        topBar = {
            AccountTopAppBar(
                title = {
                    Column {
                        Text(stringResource(Res.string.digest_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(Res.string.digest_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    BackButton(onBack)
                },
            )
        },
    ) { padding ->
        ReadingListBody(
            padding = padding,
            items = state.channels,
            emptyIcon = Res.drawable.summarize_24dp,
            emptyTitle = stringResource(Res.string.digest_empty_title),
            emptyText = stringResource(Res.string.digest_empty),
        ) { channels ->
            item(key = "ai") { AiNote(state.ai, onOpenAiSettings) }
            itemsIndexed(channels, key = { _, channel -> channel.chatId }) { index, channel ->
                DigestRow(channel, index, channels.size, onClick = { onOpenChannel(channel.chatId) })
            }
        }
    }
}

/** Věta nad seznamem: kdo shrnutí píše, nebo co chybí, aby je psal. */
@Composable
private fun AiNote(ai: DigestAi, onOpenAiSettings: () -> Unit) {
    val text = when (ai) {
        DigestAi.Ready -> Res.string.digest_ai_note
        DigestAi.Off -> Res.string.digest_ai_off
        DigestAi.Missing -> Res.string.digest_ai_missing
        DigestAi.Unsupported -> return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(Res.drawable.auto_awesome_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                stringResource(text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (ai == DigestAi.Off || ai == DigestAi.Missing) {
            TextButton(onClick = onOpenAiSettings, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.digest_open_settings))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DigestRow(channel: DigestChannel, index: Int, count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .groupedItem(index, count, MaterialTheme.colorScheme.groupRow)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(chatId = channel.chatId, title = channel.title, avatarFileId = channel.avatarFileId, size = 48.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    channel.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    channel.lastTimestamp.asRelativeTime(),
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                pluralStringResource(Res.plurals.digest_unread, channel.unread, channel.unread),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            when (val summary = channel.summary) {
                is DigestSummary.Done -> SummaryBlock { SummaryText(summary.text) }
                is DigestSummary.Running -> SummaryBlock {
                    if (summary.text.isBlank()) Pending(stringResource(Res.string.digest_summarizing)) else SummaryText(summary.text)
                }
                DigestSummary.Waiting -> SummaryBlock { Pending(stringResource(Res.string.digest_waiting)) }
                DigestSummary.Failed, DigestSummary.None -> LastPost(channel.lastPreview?.resolve().orEmpty())
            }
        }
    }
}

/**
 * Text od modelu v tónovém bloku se štítkem „✦ Shrnutí": má být na první pohled vidět, že to
 * nenapsal kanál. Blok stojí už během čekání, takže při doběhnutí textu nic neposkočí.
 */
@Composable
private fun SummaryBlock(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .background(colors.tertiaryContainer, ShapeDefaults.Medium)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Akcent ověřený proti ploše bloku: v paletě se zvýšeným kontrastem `tertiary`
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

/** Celé shrnutí, bez ořezu: přehled je na čtení a kanálů je v něm nejvýš osm. */
@Composable
private fun SummaryText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** Bez shrnutí (žádný model, chyba, samé fotky): začátek posledního příspěvku, označený jako takový. */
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
