package eu.tintera.plume.features.chatexport

import eu.tintera.plume.features.profile.ProfileSubpageScaffold
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.files.MediaSharer
import eu.tintera.plume.core.files.rememberSaveAs
import eu.tintera.plume.core.files.saveAsSupported
import eu.tintera.plume.core.ui.ChoiceRow
import eu.tintera.plume.core.ui.DayRangeDialog
import eu.tintera.plume.core.ui.GroupedColumn
import eu.tintera.plume.core.ui.asDate
import eu.tintera.plume.core.ui.IntroEmptyState
import eu.tintera.plume.core.ui.MediumButton
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.features.profile.rememberChatTitle
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.chat_export_again
import eu.tintera.plume.resources.chat_export_blocked_title
import eu.tintera.plume.resources.chat_export_done_title
import eu.tintera.plume.resources.chat_export_intro
import eu.tintera.plume.resources.chat_export_messages
import eu.tintera.plume.resources.chat_export_packing
import eu.tintera.plume.resources.chat_export_pair
import eu.tintera.plume.resources.chat_export_period
import eu.tintera.plume.resources.chat_export_period_all
import eu.tintera.plume.resources.chat_export_period_days
import eu.tintera.plume.resources.chat_export_period_pick
import eu.tintera.plume.resources.chat_export_photos
import eu.tintera.plume.resources.chat_export_photos_count
import eu.tintera.plume.resources.chat_export_photos_hint
import eu.tintera.plume.resources.chat_export_protected
import eu.tintera.plume.resources.chat_export_save
import eu.tintera.plume.resources.chat_export_save_failed
import eu.tintera.plume.resources.chat_export_saved
import eu.tintera.plume.resources.chat_export_secret
import eu.tintera.plume.resources.chat_export_share
import eu.tintera.plume.resources.chat_export_skipped
import eu.tintera.plume.resources.chat_export_start
import eu.tintera.plume.resources.chat_export_title
import eu.tintera.plume.resources.chat_export_walking
import eu.tintera.plume.resources.clear_history_period_range
import eu.tintera.plume.resources.common_cancel
import eu.tintera.plume.resources.menu_select
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.lock_24dp
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * **Export chatu**: vysvětlení, volba fotek a tlačítko; pak průběh se zrušením a nakonec
 * „Uložit" („Uložit jako…" na Androidu a desktopu, na iOS sdílení — tam „Uložit do Souborů"
 * nabízí právě ono). Odchod z obrazovky běžící export zruší (ViewModel zanikne).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatExportScreen(
    viewModel: ChatExportViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saveAs = rememberSaveAs()
    val sharer = koinInject<MediaSharer>()
    val save: (ExportResult) -> Unit = { result ->
        if (saveAs != null) {
            saveAs.launch(result.path, result.fileName) { saved ->
                if (saved == null) return@launch
                scope.launch { snackbar.showSnackbar(getString(if (saved) Res.string.chat_export_saved else Res.string.chat_export_save_failed)) }
            }
        } else {
            scope.launch {
                if (!sharer.share(result.path, result.fileName)) snackbar.showSnackbar(getString(Res.string.chat_export_save_failed))
            }
        }
    }
    ProfileSubpageScaffold(
        title = stringResource(Res.string.chat_export_title),
        subtitle = rememberChatTitle(viewModel.chatId),
        onBack = onBack,
        modifier = modifier,
        snackbarHostState = snackbar,
    ) { padding ->
        val block = state.block
        when {
            !state.infoLoaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            block != null -> IntroEmptyState(
                icon = Res.drawable.lock_24dp,
                title = stringResource(Res.string.chat_export_blocked_title),
                text = stringResource(if (block == ExportBlock.ProtectedContent) Res.string.chat_export_protected else Res.string.chat_export_secret),
                modifier = Modifier.fillMaxSize().padding(padding),
            )
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .widthIn(max = ContentWidth.Form)
                        .fillMaxWidth()
                        .verticalScroll(rememberRestoringScrollState())
                        .padding(padding)
                        .padding(16.dp),
                ) {
                    ExportContent(state, viewModel, save)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExportContent(state: ChatExportState, viewModel: ChatExportViewModel, save: (ExportResult) -> Unit) {
    val running = state.phase == ExportPhase.Walking || state.phase == ExportPhase.Packing
    Text(
        stringResource(Res.string.chat_export_intro),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    GroupedColumn {
        SwitchListItem(
            headline = stringResource(Res.string.chat_export_photos),
            checked = state.includePhotos,
            supporting = stringResource(Res.string.chat_export_photos_hint),
            enabled = !running,
            onCheckedChange = viewModel::setIncludePhotos,
        )
        PeriodRow(state.range, enabled = !running, onRange = viewModel::setRange)
    }
    when (state.phase) {
        ExportPhase.Ready, ExportPhase.Failed -> {
            state.failure?.let { failure ->
                Text(
                    failure.resolve(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            MediumButton(onClick = viewModel::start, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.chat_export_start))
            }
        }
        ExportPhase.Walking, ExportPhase.Packing -> Progress(state, viewModel::cancel)
        ExportPhase.Done -> state.result?.let { result -> Done(state, result, save, viewModel::start) }
    }
    if (state.skipped > 0) {
        Text(
            pluralStringResource(Res.plurals.chat_export_skipped, state.skipped, state.skipped),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Progress(state: ChatExportState, onCancel: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        LoadingIndicator()
        Text(
            stringResource(if (state.phase == ExportPhase.Packing) Res.string.chat_export_packing else Res.string.chat_export_walking),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            counts(state),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_cancel)) }
    }
}

@Composable
private fun Done(state: ChatExportState, result: ExportResult, save: (ExportResult) -> Unit, onAgain: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.chat_export_done_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            stringResource(Res.string.chat_export_pair, result.fileName, fileSizeText(result.sizeBytes)) + "\n" + counts(state),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        MediumButton(onClick = { save(result) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(if (saveAsSupported) Res.string.chat_export_save else Res.string.chat_export_share))
        }
        TextButton(onClick = onAgain, shapes = ButtonDefaults.shapes(), modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(Res.string.chat_export_again))
        }
    }
}

private enum class ExportPeriod { Whole, Days }

/**
 * Období exportu: celá historie, nebo vybrané dny ([DayRangeDialog]). Volba dnů otevře kalendář
 * pokaždé, i když už dny vybrané jsou — tak se rozsah mění; zavřený kalendář nic nezmění.
 */
@Composable
private fun PeriodRow(range: ExportRange?, enabled: Boolean, onRange: (ExportRange?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val zone = remember { TimeZone.currentSystemDefault() }
    ChoiceRow(
        headline = stringResource(Res.string.chat_export_period),
        options = ExportPeriod.entries,
        selected = if (range == null) ExportPeriod.Whole else ExportPeriod.Days,
        label = { option ->
            when {
                option == ExportPeriod.Whole -> stringResource(Res.string.chat_export_period_all)
                range == null -> stringResource(Res.string.chat_export_period_days)
                // Jediný den jedním datem, ne „9. prosince – 9. prosince".
                range.first == range.last -> range.first.atStartOfDayIn(zone).epochSeconds.toInt().asDate()
                else -> stringResource(
                    Res.string.clear_history_period_range,
                    range.first.atStartOfDayIn(zone).epochSeconds.toInt().asDate(),
                    range.last.atStartOfDayIn(zone).epochSeconds.toInt().asDate(),
                )
            }
        },
        onSelect = { option -> if (option == ExportPeriod.Whole) onRange(null) else picking = true },
        enabled = enabled,
    )
    if (picking) {
        DayRangeDialog(
            title = stringResource(Res.string.chat_export_period_pick),
            confirmLabel = stringResource(Res.string.menu_select),
            onPick = { first, last ->
                picking = false
                onRange(ExportRange(first, last))
            },
            onDismiss = { picking = false },
        )
    }
}

/** „1 234 zpráv · 56 fotek" (fotky jen když nějaké jsou). */
@Composable
private fun counts(state: ChatExportState): String {
    val messages = pluralStringResource(Res.plurals.chat_export_messages, state.messages, state.messages)
    if (state.photos == 0) return messages
    return stringResource(Res.string.chat_export_pair, messages, pluralStringResource(Res.plurals.chat_export_photos_count, state.photos, state.photos))
}

/** Ikona položky v nabídce ⋮ konverzace. */
internal val ChatExportIcon = Res.drawable.download_24dp
