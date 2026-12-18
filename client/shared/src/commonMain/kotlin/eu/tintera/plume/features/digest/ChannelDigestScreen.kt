package eu.tintera.plume.features.digest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.accounts.AccountTopAppBar
import eu.tintera.plume.core.ui.BackButton
import eu.tintera.plume.core.ui.GroupEmptyRow
import eu.tintera.plume.core.ui.ReadingListBody
import eu.tintera.plume.core.ui.SnackbarMessage
import eu.tintera.plume.core.ui.WithTooltip
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auto_awesome_24dp
import eu.tintera.plume.resources.check_24dp
import eu.tintera.plume.resources.digest_ai_missing
import eu.tintera.plume.resources.digest_ai_note
import eu.tintera.plume.resources.digest_ai_off
import eu.tintera.plume.resources.digest_empty
import eu.tintera.plume.resources.digest_empty_muted
import eu.tintera.plume.resources.digest_empty_title
import eu.tintera.plume.resources.digest_filter_all
import eu.tintera.plume.resources.digest_filter_muted
import eu.tintera.plume.resources.digest_mark_all_read
import eu.tintera.plume.resources.digest_open_settings
import eu.tintera.plume.resources.digest_subtitle
import eu.tintera.plume.resources.digest_summarize_more
import eu.tintera.plume.resources.digest_title
import eu.tintera.plume.resources.done_all_24dp
import eu.tintera.plume.resources.notifications_off_24dp
import eu.tintera.plume.resources.summarize_24dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * **Přehled kanálů**: kanály s nepřečtenými příspěvky, u každého shrnutí od modelu v zařízení
 * (celé, v bloku se štítkem), jak postupně dobíhají. Nahoře věta, že shrnutí píše model (a že se
 * může splést), nebo kde model zapnout či stáhnout, a čipy Vše / Ztlumené. Pod seznamem
 * „Shrnout další", v liště „Označit vše jako přečtené". Ťuknutí na kanál ho otevře.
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
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessage(state.error, snackbarHostState, viewModel::consumeError)
    val visible = state.visible
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                actions = {
                    // Přečíst jde jen to, co je vidět; prázdný přehled tlačítko nemá.
                    if (!visible.isNullOrEmpty()) {
                        val label = stringResource(Res.string.digest_mark_all_read)
                        WithTooltip(label) {
                            IconButton(onClick = viewModel::markAllRead, shapes = IconButtonDefaults.shapes()) {
                                Icon(painterResource(Res.drawable.done_all_24dp), contentDescription = label)
                            }
                        }
                    }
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
        ) {
            item(key = "ai") { AiNote(state.ai, onOpenAiSettings) }
            item(key = "filter") { FilterRow(state.mutedOnly, viewModel::setMutedOnly) }
            val shown = visible.orEmpty()
            if (shown.isEmpty()) {
                item(key = "none") {
                    GroupEmptyRow(
                        stringResource(Res.string.digest_empty_muted),
                        icon = Res.drawable.notifications_off_24dp,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            itemsIndexed(shown, key = { _, channel -> channel.chatId }) { index, channel ->
                DigestRow(
                    channel,
                    index,
                    shown.size,
                    onClick = { onOpenChannel(channel.chatId) },
                    onMarkRead = { viewModel.markRead(channel.chatId) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (state.canSummarizeMore) {
                item(key = "more") { SummarizeMore(viewModel::summarizeMore, Modifier.animateItem()) }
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

/** Čipy Vše / Ztlumené; volba se pamatuje ([ChannelDigestViewModel.setMutedOnly]). */
@Composable
private fun FilterRow(mutedOnly: Boolean, onMutedOnly: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        DigestFilterChip(Res.string.digest_filter_all, selected = !mutedOnly) { onMutedOnly(false) }
        DigestFilterChip(Res.string.digest_filter_muted, selected = mutedOnly) { onMutedOnly(true) }
    }
}

/** Čip filtru; vybraný s fajfkou — výběr nese i tvar, ne jen barva. */
@Composable
private fun DigestFilterChip(label: StringResource, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = if (selected) {
            { Icon(painterResource(Res.drawable.check_24dp), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
        shapes = FilterChipDefaults.shapes(),
    )
}

/** „Shrnout další" pod seznamem: další dávka kanálů, které zatím ukazují jen poslední příspěvek. */
@Composable
private fun SummarizeMore(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
            Icon(painterResource(Res.drawable.auto_awesome_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.digest_summarize_more))
        }
    }
}
