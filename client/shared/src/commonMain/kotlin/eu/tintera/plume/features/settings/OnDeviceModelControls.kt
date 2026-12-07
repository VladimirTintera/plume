package eu.tintera.plume.features.settings

import eu.tintera.plume.core.ui.highlightAnchor
import eu.tintera.plume.resources.settings_gemma_under_load
import eu.tintera.plume.resources.settings_qwen_under_load
import eu.tintera.plume.resources.settings_eurollm_under_load
import eu.tintera.plume.resources.settings_aya_license
import eu.tintera.plume.resources.settings_aya_under_load
import eu.tintera.plume.core.ai.provider
import eu.tintera.plume.core.ai.AiModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.ai.core.ModelVariant
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.settings_on_device_ai_delete
import eu.tintera.plume.resources.settings_on_device_ai_not_enough_space
import eu.tintera.plume.resources.settings_on_device_ai_checking
import eu.tintera.plume.resources.settings_on_device_ai_download
import eu.tintera.plume.resources.settings_on_device_ai_waiting_for_wifi
import eu.tintera.plume.resources.settings_on_device_ai_download_progress
import eu.tintera.plume.resources.settings_on_device_ai_downloadable_named
import eu.tintera.plume.resources.settings_on_device_ai_discard_part
import eu.tintera.plume.resources.settings_on_device_ai_paused
import eu.tintera.plume.resources.settings_on_device_ai_resume
import eu.tintera.plume.resources.settings_on_device_ai_stop
import eu.tintera.plume.resources.settings_on_device_ai_waiting_for_network
import eu.tintera.plume.resources.settings_on_device_ai_download_failed
import eu.tintera.plume.resources.settings_on_device_ai_runtime_failed
import eu.tintera.plume.resources.settings_on_device_ai_runtime_failed_code
import eu.tintera.plume.resources.settings_on_device_ai_downloadable
import eu.tintera.plume.resources.settings_on_device_ai_downloading
import eu.tintera.plume.resources.settings_on_device_ai_fast
import eu.tintera.plume.resources.settings_on_device_ai_fast_summary
import eu.tintera.plume.resources.settings_on_device_ai_preview
import eu.tintera.plume.resources.settings_on_device_ai_preview_summary
import eu.tintera.plume.resources.settings_on_device_ai_token_limit
import eu.tintera.plume.resources.settings_on_device_ai_ready
import eu.tintera.plume.resources.settings_on_device_ai_ready_unnamed
import eu.tintera.plume.resources.settings_on_device_ai_unsupported
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.ui.SwitchListItem

/** Volby zapnutého modelu: preview a rychlá varianta u Nano, velikost u Gemmy. */
@Composable
internal fun ModelOptions(
    provider: AiProvider,
    models: AiModels,
    available: AiAvailability,
    viewModel: OnDeviceAiSettingsViewModel,
) {
    when (provider) {
        AiProvider.GeminiNano -> {
            VariantSwitch(
                title = Res.string.settings_on_device_ai_preview,
                summary = Res.string.settings_on_device_ai_preview_summary,
                checked = models.preview,
                onChange = { on -> viewModel.setPreview(on) },
            )
            VariantSwitch(
                title = Res.string.settings_on_device_ai_fast,
                summary = Res.string.settings_on_device_ai_fast_summary,
                checked = models.fast,
                onChange = { on -> viewModel.setFast(on) },
            )
        }
        // Větší model se nabídne jen tam, kde na něj stačí paměť.
        AiProvider.Gemma -> {
            SizeChoices(available.sizes(provider), models.gemma, viewModel::setSize)
            /*
             * Pod úsporným režimem a přehřátím Gemma sama nic nepočítá (`proactiveVariant`).
             * Bez téhle věty by uživatel s jedinou Gemmou nepoznal, proč návrhy a varování
             * zmizely — vypadalo by to jako rozbitý model.
             */
            if (viewModel.tracksLoad) {
                Text(
                    stringResource(Res.string.settings_gemma_under_load),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        // Velikosti jako u Gemmy; malé jsou pro telefony, na které Gemma nestačí.
        AiProvider.Qwen -> {
            SizeChoices(available.sizes(provider), models.qwen, viewModel::setSize)
            if (viewModel.tracksLoad) {
                Text(
                    stringResource(Res.string.settings_qwen_under_load),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        // Velikosti jako u Qwenu: 9B pro telefony s 16 GB, EuroMoE pro ostatní.
        AiProvider.EuroLlm -> {
            SizeChoices(available.sizes(provider), models.euroLlm, viewModel::setSize)
            if (viewModel.tracksLoad) {
                Text(
                    stringResource(Res.string.settings_eurollm_under_load),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        /*
         * Jediná velikost, tedy bez volby. Licence je nekomerční a přijímá ji ten, kdo model
         * stahuje — proto je tady, nad tlačítkem „Stáhnout model", ne v nápovědě.
         */
        AiProvider.Aya -> {
            Text(
                stringResource(Res.string.settings_aya_license),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            if (viewModel.tracksLoad) {
                Text(
                    stringResource(Res.string.settings_aya_under_load),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        // Systémový model bez voleb: verzi i stahování řídí iOS.
        AiProvider.Apple -> Unit
    }
}

/** Stav jednoho modelu, průběh stahování a tlačítka (stáhnout, zastavit, smazat). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ModelStatus(variant: ModelVariant, model: OnDeviceModelState, viewModel: OnDeviceAiSettingsViewModel) {
    val provider = variant.provider
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        val status = when (model) {
            OnDeviceModelState.Checking -> stringResource(Res.string.settings_on_device_ai_checking)
            OnDeviceModelState.Unsupported -> stringResource(Res.string.settings_on_device_ai_unsupported)
            /*
             * U modelu, který stahuje aplikace, se jmenuje CO a KOLIK. „Zabere gigabajty"
             * stačí u systémového modelu, jehož velikost nám nikdo neřekne; tady ji víme
             * a pod 2,4 GB se uživatel podepisuje, ne pod „nějaké gigabajty".
             */
            OnDeviceModelState.Downloadable -> variant.model?.let { file ->
                stringResource(
                    Res.string.settings_on_device_ai_downloadable_named,
                    file.displayName,
                    fileSizeText(file.sizeBytes),
                )
            } ?: run {
                stringResource(Res.string.settings_on_device_ai_downloadable)
            }
            is OnDeviceModelState.Downloading -> if (model.progress?.waitingForNetwork == true) {
                stringResource(
                    if (model.progress?.wifiOnly == true) Res.string.settings_on_device_ai_waiting_for_wifi
                    else Res.string.settings_on_device_ai_waiting_for_network,
                )
            } else {
                stringResource(Res.string.settings_on_device_ai_downloading)
            }
            OnDeviceModelState.DownloadFailed -> stringResource(Res.string.settings_on_device_ai_download_failed)
            /*
             * Jiná věta než u stahování modelu: tady chybí kus aplikace, ne model, a kód od Play
             * (APP_NOT_OWNED -15 i u aplikace z Play) je to, podle čeho se dá chyba dohledat.
             */
            is OnDeviceModelState.RuntimeInstallFailed -> model.code
                ?.let { stringResource(Res.string.settings_on_device_ai_runtime_failed_code, it) }
                ?: stringResource(Res.string.settings_on_device_ai_runtime_failed)
            OnDeviceModelState.Paused -> stringResource(Res.string.settings_on_device_ai_paused)
            OnDeviceModelState.NotEnoughSpace -> stringResource(Res.string.settings_on_device_ai_not_enough_space)
            is OnDeviceModelState.Ready -> model.name
                ?.let { stringResource(Res.string.settings_on_device_ai_ready, it) }
                ?: stringResource(Res.string.settings_on_device_ai_ready_unnamed)
        }
        Text(
            status,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        /*
         * Kolik už je staženo: u gigabajtů trvá stahování minuty a samotná vlnka neřekne,
         * jestli to bude za chvíli, nebo za čtvrt hodiny.
         */
        val progress = (model as? OnDeviceModelState.Downloading)?.progress
        val total = progress?.totalBytes
        if (progress != null && total != null && total > 0) {
            Text(
                stringResource(
                    Res.string.settings_on_device_ai_download_progress,
                    fileSizeText(progress.downloadedBytes),
                    fileSizeText(total),
                ),
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        (model as? OnDeviceModelState.Ready)?.tokenLimit?.let { limit ->
            Text(
                stringResource(Res.string.settings_on_device_ai_token_limit, limit.grouped()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when (model) {
            is OnDeviceModelState.Downloading -> {
                val fraction = model.progress?.fraction
                if (fraction != null) {
                    LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                }
                /*
                 * Stahování Gemmy běží ve WorkManageru a přežije i zabití aplikace, takže
                 * bez tlačítka by ho nešlo zastavit vůbec. Systémový model stahuje AICore
                 * a ten zastavit nedovolí.
                 */
                if (variant.appManaged) {
                    OutlinedButton(onClick = { viewModel.stopDownload(provider) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.settings_on_device_ai_stop))
                    }
                }
            }
            OnDeviceModelState.Downloadable, OnDeviceModelState.DownloadFailed, OnDeviceModelState.NotEnoughSpace,
            OnDeviceModelState.Paused, is OnDeviceModelState.RuntimeInstallFailed ->
                FilledTonalButton(onClick = { viewModel.download(provider) }, shapes = ButtonDefaults.shapes()) {
                    // Stažený kus se nezahazuje, takže po selhání i zastavení tlačítko slibuje navázání.
                    val resumes = variant.appManaged &&
                        (model == OnDeviceModelState.DownloadFailed || model == OnDeviceModelState.Paused ||
                            model is OnDeviceModelState.RuntimeInstallFailed)
                    Text(
                        stringResource(
                            if (resumes) Res.string.settings_on_device_ai_resume
                            else Res.string.settings_on_device_ai_download,
                        ),
                    )
                }
            /*
             * Smazat jde jen model, který si stáhla aplikace. Systémový (AICore) patří
             * telefonu a sdílí ho s ostatními aplikacemi; gigabajty Gemmy zabírají místo
             * jen kvůli nám, a kdo funkci přestane používat, musí mít jak je vrátit.
             */
            /*
             * Obrysové, ne textové tlačítko: `TextButton` nemá plochu a jeho vnitřní
             * odsazení odsunulo popisek od textu nad ním. Obrys lícuje s hranou jako
             * „Stáhnout model" na témže místě a vedle tónovaného tlačítka ustupuje.
             */
            is OnDeviceModelState.Ready -> if (variant.appManaged) {
                OutlinedButton(onClick = { viewModel.delete(provider) }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.settings_on_device_ai_delete))
                }
            }
            else -> Unit
        }
        /*
         * Zčásti stažený model jsou klidně gigabajty, a bez tohohle by šly z telefonu
         * dostat jen dokončením stahování a smazáním hotového modelu.
         */
        if (model == OnDeviceModelState.Paused && variant.appManaged) {
            OutlinedButton(onClick = { viewModel.delete(provider) }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.settings_on_device_ai_discard_part))
            }
        }
    }
}

@Composable
internal fun VariantSwitch(
    title: StringResource,
    summary: StringResource,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    SwitchListItem(
        checked = checked,
        onCheckedChange = onChange,
        headlineContent = { Text(stringResource(title)) },
        modifier = Modifier.highlightAnchor(stringResource(title)),
        supportingContent = { Text(stringResource(summary)) },
        enabled = enabled,
    )
}

/** Velikosti jednoho modelu, jen když je z čeho vybírat. */
@Composable
private fun SizeChoices(sizes: List<LiteRtModel>, selected: LiteRtModel, onSelect: (LiteRtModel) -> Unit) {
    if (sizes.size < 2) return
    sizes.forEach { size ->
        ModelChoiceRow(
            title = size.displayName,
            summary = stringResource(size.summary, fileSizeText(size.sizeBytes)),
            selected = selected == size,
            onSelect = { onSelect(size) },
        )
    }
}

/** Jedna volba z několika (velikost modelu). Klikání nese celý řádek, jako u motivu. */
@Composable
private fun ModelChoiceRow(title: String, summary: String, selected: Boolean, onSelect: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        supportingContent = { Text(summary) },
        trailingContent = { RadioButton(selected = selected, onClick = null) },
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) { Text(title) }
}
