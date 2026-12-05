package eu.tintera.plume.tv

import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.storage.AutoStorageCleaner
import eu.tintera.plume.core.storage.StorageOverview
import eu.tintera.plume.core.storage.StorageOverviewState
import eu.tintera.plume.core.telegram.DEFAULT_CLEAR_CATEGORIES
import eu.tintera.plume.core.telegram.KnownImagePaths
import eu.tintera.plume.core.telegram.StorageRepository
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.settings_section_storage
import eu.tintera.plume.resources.storage_clear_body
import eu.tintera.plume.resources.storage_clear_confirm
import eu.tintera.plume.resources.storage_computing
import eu.tintera.plume.resources.storage_error_clear
import eu.tintera.plume.resources.storage_error_load
import eu.tintera.plume.resources.storage_freed
import eu.tintera.plume.resources.storage_nothing
import eu.tintera.plume.resources.tv_storage_auto
import eu.tintera.plume.resources.tv_storage_clear
import eu.tintera.plume.resources.tv_storage_clearing
import eu.tintera.plume.resources.tv_storage_downloaded
import eu.tintera.plume.resources.tv_storage_free
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Úložiště v záložce Nastavení: vlevo souhrn (stažené soubory, volné místo v televizi, automatický
 * úklid, vyčištění všeho), vpravo rozpis po druzích, databáze a chaty ([StorageBreakdown]) —
 * tentýž přehled jako na telefonu, ze společného [StorageOverview].
 *
 * - **Mazání vždy s potvrzením a velikostí** ([ClearStorageDialog]), ať jde o všechno, jeden
 *   druh, nebo jeden chat; soubory zůstávají na serveru, ale co přesně zmizí, má být vidět předem.
 * - **Přes čistič, ne rovnou přes [StorageRepository.clear]**: souběžné `optimizeStorage` TDLib
 *   ruší a automatický úklid ([AutoStorageCleaner]) může zrovna běžet.
 * - Úklid se po vyčištění projeví hned: přehled se načte znovu ([StorageOverview.load]).
 */
@Composable
fun StoragePane(modifier: Modifier = Modifier) {
    val repository = koinInject<StorageRepository>()
    val knownImagePaths = koinInject<KnownImagePaths>()
    val overview = remember(repository) { StorageOverview(repository, knownImagePaths) }
    val cleaner = koinInject<AutoStorageCleaner>()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by overview.state.collectAsState()
    // Po vyčištění se čísla přepočítají znovu.
    var round by remember { mutableIntStateOf(0) }
    var free by remember { mutableStateOf<Long?>(null) }
    var result by remember { mutableStateOf<Result<Long>?>(null) }
    var confirm by remember { mutableStateOf<ClearTarget?>(null) }
    LaunchedEffect(round) {
        free = withContext(Dispatchers.IO) { runCatching { StatFs(context.filesDir.path).availableBytes }.getOrNull() }
        overview.load()
    }
    Row(
        modifier.fillMaxSize().padding(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
    ) {
        StorageSummary(
            state = state,
            free = free,
            result = result,
            onClearAll = { target -> confirm = target },
            modifier = Modifier.fillMaxWidth(SUMMARY_FRACTION).fillMaxHeight(),
        )
        state.usage?.let { usage ->
            StorageBreakdown(
                usage = usage,
                databaseBytes = state.databaseBytes,
                enabled = !state.clearing,
                onClear = { target -> confirm = target },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    confirm?.let { target ->
        ClearStorageDialog(
            target = target,
            onConfirm = {
                confirm = null
                scope.launch {
                    val done = overview.clear { cleaner.clearNow(target.categories, target.chatId) } ?: return@launch
                    result = done
                    round++
                }
            },
            onDismiss = { confirm = null },
        )
    }
}

/** Levý sloupec: čísla, vysvětlení a vyčištění všeho. */
@Composable
private fun StorageSummary(
    state: StorageOverviewState,
    free: Long?,
    result: Result<Long>?,
    onClearAll: (ClearTarget) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.padding(bottom = SAFE_VERTICAL), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.settings_section_storage), style = MaterialTheme.typography.headlineSmall)
        val usage = state.usage
        Text(
            when {
                usage != null -> stringResource(Res.string.tv_storage_downloaded, fileSizeText(usage.filesBytes))
                state.loadFailed -> stringResource(Res.string.storage_error_load)
                else -> stringResource(Res.string.storage_computing)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        free?.let { Text(stringResource(Res.string.tv_storage_free, fileSizeText(it)), style = MaterialTheme.typography.titleMedium) }
        Text(stringResource(Res.string.storage_clear_body), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(Res.string.tv_storage_auto), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.size(4.dp))
        // Jen média ([DEFAULT_CLEAR_CATEGORIES]), proto součet jejich velikostí, ne celé zabrané místo.
        val bytes = usage?.categories?.filter { it.category in DEFAULT_CLEAR_CATEGORIES }?.sumOf { it.bytes }
        Button(
            onClick = { if (bytes != null && bytes > 0) onClearAll(ClearTarget.All(bytes)) },
            enabled = !state.clearing,
        ) {
            Icon(painterResource(Res.drawable.delete_24dp), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    state.clearing -> stringResource(Res.string.tv_storage_clearing)
                    bytes != null && bytes > 0 -> stringResource(Res.string.storage_clear_confirm, fileSizeText(bytes))
                    else -> stringResource(Res.string.tv_storage_clear)
                },
            )
        }
        result?.let { done ->
            val freed = done.getOrNull()
            Text(
                when {
                    freed == null -> stringResource(Res.string.storage_error_clear)
                    freed > 0 -> stringResource(Res.string.storage_freed, fileSizeText(freed))
                    else -> stringResource(Res.string.storage_nothing)
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** Šířka souhrnu; zbytek patří rozpisu, kde jsou dlouhé názvy chatů. */
private const val SUMMARY_FRACTION = 0.38f
