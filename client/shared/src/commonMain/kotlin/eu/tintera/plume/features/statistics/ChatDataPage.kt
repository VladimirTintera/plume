package eu.tintera.plume.features.statistics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.features.profile.ProfileSubpageScaffold
import eu.tintera.plume.features.profile.rememberChatTitle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_try_again
import eu.tintera.plume.resources.empty_state_error_title
import eu.tintera.plume.resources.history_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Podstránka profilu nad daty chatu, která se načítají (statistiky kanálu a příspěvku,
 * statistika chatu, místa v chatu): chyba se „Zkusit znovu" ([onRetry]), čekání na data a pak
 * seznam [content] nad nimi. Všechny čtyři měly tutéž kostru jako kopii.
 *
 * Čeká se, dokud [data] nejsou, nebo jsou prázdná ([isEmpty]) a ještě se načítají ([busy]).
 * S [emptyState] se prázdný výsledek ukáže přes celou stránku; bez něj jde do [content]
 * (místa v chatu nechávají nahoře „Načíst starší" i nad prázdným seznamem).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T : Any> ChatDataPage(
    title: String,
    chatId: Long,
    onBack: () -> Unit,
    icon: DrawableResource,
    failure: UiText?,
    onRetry: () -> Unit,
    data: T?,
    modifier: Modifier = Modifier,
    isEmpty: (T) -> Boolean = { false },
    busy: Boolean = false,
    emptyState: (@Composable (Modifier) -> Unit)? = null,
    content: LazyListScope.(T) -> Unit,
) {
    ProfileSubpageScaffold(
        title = title,
        subtitle = rememberChatTitle(chatId),
        onBack = onBack,
        modifier = modifier,
    ) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        when {
            failure != null -> IntroEmptyState(
                icon = icon,
                title = stringResource(Res.string.empty_state_error_title),
                text = failure.resolve(),
                modifier = page,
                action = {
                    FilledTonalButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.common_try_again))
                    }
                },
            )
            data == null || (isEmpty(data) && busy) -> Box(page, contentAlignment = Alignment.Center) { LoadingIndicator() }
            emptyState != null && isEmpty(data) -> emptyState(page)
            else -> LazyColumn(
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                content(data)
            }
        }
    }
}

/** Texty [HistoryScanHeader]u, které se liší podle toho, co se v historii hledá. */
class HistoryScanTexts(
    val scanning: StringResource,
    val localNote: StringResource,
    val olderFailed: StringResource,
    val loadOlder: StringResource,
)

/**
 * Hlavička stránky nad prošlou historií ([ChatDataPage] statistiky chatu a míst): [summary] (z čeho je výsledek), pod ní buď že se prochází, nebo —
 * dokud historie nedošla na začátek ([reachedStart]) — že jde o zprávy v zařízení a tlačítko
 * „Načíst starší" ([onLoadOlder], povolené s [canLoadOlder]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScanHeader(
    summary: String?,
    busy: Boolean,
    reachedStart: Boolean,
    olderFailed: Boolean,
    canLoadOlder: Boolean,
    texts: HistoryScanTexts,
    onLoadOlder: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 4.dp)) {
        summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        when {
            busy -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(32.dp))
                Text(
                    stringResource(texts.scanning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            !reachedStart -> {
                Text(
                    stringResource(if (olderFailed) texts.olderFailed else texts.localNote),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (olderFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (summary != null) Modifier.padding(top = 4.dp) else Modifier,
                )
                // Tónové tlačítko s ikonou, ne TextButton: textové má vnitřní odsazení, takže jeho
                // popisek stál o kus vpravo od textu nad ním a vypadalo to jako chyba zarovnání.
                FilledTonalButton(
                    onClick = onLoadOlder,
                    shapes = ButtonDefaults.shapes(),
                    enabled = canLoadOlder,
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Icon(painterResource(Res.drawable.history_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(texts.loadOlder))
                }
            }
        }
    }
}
