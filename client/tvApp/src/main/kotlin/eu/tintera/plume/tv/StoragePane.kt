package eu.tintera.plume.tv

import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import eu.tintera.plume.core.telegram.DEFAULT_CLEAR_CATEGORIES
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
 * Úložiště v záložce Nastavení: kolik zabírají stažená média, kolik zbývá v televizi a ruční
 * vyčištění. Automatický úklid ([AutoStorageCleaner]) má pevné meze a při plném úložišti přišel
 * pozdě; tlačítko dává uživateli cestu ven, aniž by musel mazat data celé aplikace (odhlášení).
 *
 * - **Bez potvrzení**, jako na hodinkách: soubory zůstávají na serveru a stáhnou se znovu.
 * - **Maže tentýž výběr jako telefon** ([DEFAULT_CLEAR_CATEGORIES]: média ano, samolepky
 *   a avatary ne), a proto tlačítko ukazuje jen jejich velikost, ne celé zabrané místo.
 * - Přes čistič, ne rovnou přes [StorageRepository.clear]: souběžné `optimizeStorage` TDLib
 *   ruší a automatický úklid může zrovna běžet.
 */
@Composable
fun StoragePane(modifier: Modifier = Modifier) {
    val storage = koinInject<StorageRepository>()
    val cleaner = koinInject<AutoStorageCleaner>()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Po vyčištění se čísla přepočítají znovu.
    var round by remember { mutableIntStateOf(0) }
    var clearable by remember { mutableStateOf<Long?>(null) }
    var total by remember { mutableStateOf<Long?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var free by remember { mutableStateOf<Long?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Result<Long>?>(null) }
    LaunchedEffect(round) {
        free = withContext(Dispatchers.IO) { runCatching { StatFs(context.filesDir.path).availableBytes }.getOrNull() }
        storage.usage()
            .onSuccess { usage ->
                total = usage.filesBytes
                clearable = usage.categories.filter { it.category in DEFAULT_CLEAR_CATEGORIES }.sumOf { it.bytes }
                loadFailed = false
            }
            .onFailure { loadFailed = true }
    }
    Column(
        modifier.fillMaxSize().padding(start = SAFE_HORIZONTAL, end = SAFE_HORIZONTAL, top = 24.dp, bottom = SAFE_VERTICAL),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.settings_section_storage), style = MaterialTheme.typography.headlineSmall)
        val totalNow = total
        Text(
            when {
                totalNow != null -> stringResource(Res.string.tv_storage_downloaded, fileSizeText(totalNow))
                loadFailed -> stringResource(Res.string.storage_error_load)
                else -> stringResource(Res.string.storage_computing)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        free?.let { Text(stringResource(Res.string.tv_storage_free, fileSizeText(it)), style = MaterialTheme.typography.titleMedium) }
        val hint = Modifier.widthIn(max = 720.dp)
        Text(stringResource(Res.string.storage_clear_body), style = MaterialTheme.typography.bodyLarge, modifier = hint)
        Text(stringResource(Res.string.tv_storage_auto), style = MaterialTheme.typography.bodyLarge, modifier = hint)
        Spacer(Modifier.size(8.dp))
        val bytes = clearable
        Button(
            onClick = {
                if (clearing) return@Button
                clearing = true
                result = null
                scope.launch {
                    result = cleaner.clearNow()
                    clearing = false
                    round++
                }
            },
        ) {
            Icon(painterResource(Res.drawable.delete_24dp), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    clearing -> stringResource(Res.string.tv_storage_clearing)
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
