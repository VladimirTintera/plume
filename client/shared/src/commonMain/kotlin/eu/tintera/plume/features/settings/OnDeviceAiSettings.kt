package eu.tintera.plume.features.settings

import eu.tintera.plume.resources.ai_task_folders
import eu.tintera.plume.resources.ai_task_chat
import eu.tintera.plume.resources.ai_playground_title
import eu.tintera.plume.resources.ai_playground_row_help
import eu.tintera.plume.resources.chat_bubble_24dp
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.resources.settings_aya_8b_summary
import eu.tintera.plume.resources.settings_ai_tasks_note_aya
import eu.tintera.plume.resources.settings_ai_provider_aya
import eu.tintera.plume.resources.settings_ai_provider_aya_summary
import eu.tintera.plume.resources.settings_eurollm_9b_summary
import eu.tintera.plume.resources.settings_euromoe_summary
import eu.tintera.plume.resources.settings_ai_tasks_note_eurollm
import eu.tintera.plume.resources.settings_ai_provider_eurollm
import eu.tintera.plume.resources.settings_ai_provider_eurollm_summary
import eu.tintera.plume.resources.settings_qwen_4b_summary
import eu.tintera.plume.resources.settings_qwen_1_5b_summary
import eu.tintera.plume.resources.settings_qwen_0_6b_summary
import eu.tintera.plume.resources.ai_task_photo_description
import eu.tintera.plume.resources.ai_task_transcription
import eu.tintera.plume.resources.ai_task_search
import eu.tintera.plume.resources.ai_task_triage
import eu.tintera.plume.resources.ai_task_scam
import eu.tintera.plume.resources.ai_task_dates
import eu.tintera.plume.resources.ai_task_rewrite
import eu.tintera.plume.resources.ai_task_replies
import eu.tintera.plume.resources.ai_task_explain
import eu.tintera.plume.resources.ai_task_summary
import eu.tintera.plume.resources.settings_ai_tasks_note
import eu.tintera.plume.resources.settings_ai_tasks_note_qwen
import eu.tintera.plume.resources.settings_ai_task_not_ready
import eu.tintera.plume.resources.settings_ai_task_auto_named
import eu.tintera.plume.resources.settings_ai_task_auto
import eu.tintera.plume.resources.settings_ai_tasks
import eu.tintera.plume.resources.settings_ai_model
import eu.tintera.plume.resources.settings_ai_models
import eu.tintera.plume.core.ui.ChoiceRow
import eu.tintera.plume.core.ai.provider
import eu.tintera.plume.core.ai.handles
import eu.tintera.plume.core.ai.chooseProvider
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ai.AiModels
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import eu.tintera.plume.core.ui.GroupBreak
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.ai.AiProvider
import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.ai.core.ModelVariant
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.settings_ai_provider_apple
import eu.tintera.plume.resources.settings_ai_provider_apple_summary
import eu.tintera.plume.resources.settings_ai_provider_gemma
import eu.tintera.plume.resources.settings_ai_provider_gemma_summary
import eu.tintera.plume.resources.settings_ai_provider_qwen
import eu.tintera.plume.resources.settings_ai_provider_qwen_summary
import eu.tintera.plume.resources.settings_ai_provider_nano
import eu.tintera.plume.resources.settings_ai_provider_nano_summary
import eu.tintera.plume.resources.settings_gemma_e2b_summary
import eu.tintera.plume.resources.settings_gemma_e4b_summary
import eu.tintera.plume.resources.settings_on_device_ai
import eu.tintera.plume.resources.settings_ai_wifi_only
import eu.tintera.plume.resources.settings_ai_wifi_only_summary
import eu.tintera.plume.resources.settings_ai_mobile_data_title
import eu.tintera.plume.resources.settings_ai_mobile_data_text
import eu.tintera.plume.resources.settings_ai_mobile_data_confirm
import eu.tintera.plume.resources.settings_ai_mobile_data_wait
import eu.tintera.plume.resources.signal_cellular_alt_24dp
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.resources.settings_on_device_ai_enable
import eu.tintera.plume.resources.settings_on_device_ai_enable_summary
import eu.tintera.plume.resources.settings_reply_suggestions
import eu.tintera.plume.resources.settings_reply_suggestions_summary
import eu.tintera.plume.resources.settings_chat_triage
import eu.tintera.plume.resources.settings_background_photos
import eu.tintera.plume.resources.settings_background_photos_summary
import eu.tintera.plume.resources.settings_chat_triage_summary
import eu.tintera.plume.resources.settings_scam_warnings
import eu.tintera.plume.resources.settings_scam_warnings_summary
import eu.tintera.plume.core.ai.backgroundPhotoDescriptionsSupported
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.core.ui.TitledGroup

/**
 * Obsah sekce „AI v zařízení". Modely a co čím počítat se ukazují, jen když je volba
 * zapnutá — kdo o funkci nestojí, nemá co řešit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnDeviceAiSettings(viewModel: OnDeviceAiSettingsViewModel, onOpenPlayground: () -> Unit) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val states by viewModel.states.collectAsStateWithLifecycle()
    val automatic by viewModel.automatic.collectAsStateWithLifecycle()
    val replySuggestions by viewModel.replySuggestions.collectAsStateWithLifecycle()
    val scamWarnings by viewModel.scamWarnings.collectAsStateWithLifecycle()
    val chatTriage by viewModel.chatTriage.collectAsStateWithLifecycle()
    val backgroundPhotos by viewModel.backgroundPhotos.collectAsStateWithLifecycle()
    val canDescribePhotos by viewModel.canDescribePhotos.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    val mobileDataPrompt by viewModel.mobileDataPrompt.collectAsStateWithLifecycle()

    /*
     * Na zařízení bez AICore se celá sekce NENABÍZÍ. Dřív se vykreslila vždycky a uživatel
     * zapnul přepínač, aby se teprve pak dozvěděl „tohle zařízení model nemá" — nabídka funkce,
     * kterou nelze mít. Stejné pravidlo jako u filtrů seznamu chatů, které nemají co odfiltrovat.
     *
     * Dokud stav nedorazí (`null`), taky se nekreslí: objevení sekce ruší míň než její zmizení,
     * a je to totéž rozhodnutí jako u filtrů, které naběhnou až s načteným seznamem.
     */
    val available = availability?.takeIf { it.providers.isNotEmpty() } ?: return

    TitledGroup(Res.string.settings_on_device_ai) {
        SwitchListItem(
            headline = stringResource(Res.string.settings_on_device_ai_enable),
            checked = enabled,
            supporting = stringResource(Res.string.settings_on_device_ai_enable_summary),
            onCheckedChange = viewModel::setEnabled,
        )

        if (enabled) {
            GroupBreak()
            /*
             * Návrhy odpovědí mají vlastní vypínač, shrnutí ne. Není to nedůslednost: shrnutí
             * se otevírá vědomě ťuknutím na ikonu, kdežto návrhy se objeví samy pod rozhovorem,
             * takže o ně nemusí stát ani ten, kdo shrnutí používá rád.
             */
            VariantSwitch(
                title = Res.string.settings_reply_suggestions,
                summary = Res.string.settings_reply_suggestions_summary,
                checked = replySuggestions,
                onChange = { on -> viewModel.setReplySuggestions(on) },
            )
            // Varování před podvodem má vlastní vypínač ze stejného důvodu: model posuzuje
            // příchozí zprávy sám, bez ťuknutí.
            VariantSwitch(
                title = Res.string.settings_scam_warnings,
                summary = Res.string.settings_scam_warnings_summary,
                checked = scamWarnings,
                onChange = { on -> viewModel.setScamWarnings(on) },
            )
            // Odznak „čeká na odpověď" taky: model posuzuje nepřečtené chaty sám.
            VariantSwitch(
                title = Res.string.settings_chat_triage,
                summary = Res.string.settings_chat_triage_summary,
                checked = chatTriage,
                onChange = { on -> viewModel.setChatTriage(on) },
            )
            // Popisy fotek předem: model běží sám na pozadí (jen na nabíječce), proto vlastní
            // vypínač. Jen s modelem, který obraz bere, a jen kde je pozadí (Android).
            if (canDescribePhotos && backgroundPhotoDescriptionsSupported) {
                VariantSwitch(
                    title = Res.string.settings_background_photos,
                    summary = Res.string.settings_background_photos_summary,
                    checked = backgroundPhotos,
                    onChange = { on -> viewModel.setBackgroundPhotos(on) },
                )
            }
        }
    }
    if (!enabled) return

    /*
     * Modely. Přepínač u modelu je, jen když je z čeho vybírat — na telefonu bez AICore je
     * jediná možnost Gemma a přepínač, který nejde vypnout, by byl jen šum. Zapnout jde víc
     * modelů naráz: Nano na text a Gemmu na to, co Nano neumí (zvuk, obraz).
     */
    val choosable = available.providers.size > 1
    TitledGroup(if (choosable) Res.string.settings_ai_models else Res.string.settings_ai_model) {
        available.providers.forEachIndexed { index, provider ->
            if (index > 0) GroupBreak()
            val on = provider in models.enabled
            if (choosable) {
                VariantSwitch(
                    title = provider.title,
                    summary = provider.summary,
                    checked = on,
                    onChange = { checked -> viewModel.setModelEnabled(provider, checked) },
                    // Poslední zapnutý vypnout nejde: vypnout AI je přepínač nahoře.
                    enabled = !on || models.enabled.size > 1,
                )
            }
            val state = states[provider] ?: OnDeviceModelState.Checking
            if (on) {
                ModelOptions(provider, models, available, viewModel)
                ModelStatus(models.variant(provider), state, viewModel)
            } else if (provider.appManaged && (state is OnDeviceModelState.Ready || state == OnDeviceModelState.Paused)) {
                // Vypnutá, ale stažená Gemma pořád zabírá gigabajty — musí jít smazat i teď.
                ModelStatus(models.variant(provider), state, viewModel)
            }
        }
        /*
         * Síť pro stahování: jen u modelů, které stahuje aplikace (systémový model stahuje AICore
         * po svém), a jen kde platforma placenou síť pozná. Pod modely, ne u každého zvlášť —
         * volba platí pro všechny a u tří modelů by se opakovala třikrát.
         */
        if (viewModel.wifiOnlyOffered && available.providers.any { it.appManaged }) {
            GroupBreak()
            VariantSwitch(
                title = Res.string.settings_ai_wifi_only,
                summary = Res.string.settings_ai_wifi_only_summary,
                checked = wifiOnly,
                onChange = { on -> viewModel.setWifiOnly(on) },
            )
        }
        /*
         * Hřiště pod modely, ne v seznamu funkcí nahoře: není to funkce, která se zapíná, ale
         * místo, kde se zapnuté modely zkouší (a porovnávají přepnutím v jeho hlavičce).
         */
        GroupBreak()
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(painterResource(Res.drawable.chat_bubble_24dp), contentDescription = null) },
            supportingContent = { Text(stringResource(Res.string.ai_playground_row_help)) },
            modifier = Modifier.clickable(onClick = onOpenPlayground),
        ) { Text(stringResource(Res.string.ai_playground_title)) }
    }

    mobileDataPrompt?.let { provider ->
        val file = models.variant(provider).model
        ConfirmDialog(
            title = stringResource(Res.string.settings_ai_mobile_data_title),
            text = file?.let { stringResource(Res.string.settings_ai_mobile_data_text, it.displayName, fileSizeText(it.sizeBytes)) },
            confirmLabel = stringResource(Res.string.settings_ai_mobile_data_confirm),
            onConfirm = viewModel::downloadOverMobileData,
            // Zavření mimo tlačítka = počkat: o model uživatel řekl a čekání na Wi-Fi nic nestojí.
            onDismiss = viewModel::downloadOnWifi,
            dismissLabel = stringResource(Res.string.settings_ai_mobile_data_wait),
            icon = Res.drawable.signal_cellular_alt_24dp,
        )
    }

    /*
     * Co čím počítat — jen s víc zapnutými modely; s jedním není co přiřazovat. Řádek má jen
     * úloha, kterou zvládne víc zapnutých modelů: přepis řeči a popis fotek umí jen Gemma
     * a volba „Automaticky / Gemma" by nic nevolila. Řekne to věta pod řádky.
     */
    val enabledHere = available.providers.filter { it in models.enabled }
    if (enabledHere.size > 1) {
        TitledGroup(Res.string.settings_ai_tasks) {
            AiTask.entries.filter { task -> enabledHere.count { it.handles(task) } > 1 }.forEach { task ->
                val options = listOf<AiProvider?>(null) + enabledHere.filter { it.handles(task) }
                val chosen = models.assignment(task)
                ChoiceRow(
                    headline = stringResource(task.title),
                    options = options,
                    selected = chosen,
                    label = { option ->
                        if (option == null) {
                            automatic[task]?.let { stringResource(Res.string.settings_ai_task_auto_named, stringResource(it.title)) }
                                ?: stringResource(Res.string.settings_ai_task_auto)
                        } else {
                            // Ručně zvolený model, který ještě není připravený: funkce se bez něj
                            // nenabídne, tak ať je u řádku vidět proč.
                            val name = stringResource(option.title)
                            if (states[option] is OnDeviceModelState.Ready) name
                            else stringResource(Res.string.settings_ai_task_not_ready, name)
                        }
                    },
                    onSelect = { viewModel.assign(task, it) },
                )
            }
            // Kam jde text automaticky, říká věta jen tam, kde to platí: Nano před EuroLLM,
            // EuroLLM před Ayou, Aya před Qwenem a Qwen před Gemmou (pořadí `chooseProvider`).
            val note = when {
                AiProvider.Gemma !in enabledHere -> null
                AiProvider.GeminiNano in enabledHere -> Res.string.settings_ai_tasks_note
                AiProvider.EuroLlm in enabledHere -> Res.string.settings_ai_tasks_note_eurollm
                AiProvider.Aya in enabledHere -> Res.string.settings_ai_tasks_note_aya
                AiProvider.Qwen in enabledHere -> Res.string.settings_ai_tasks_note_qwen
                else -> null
            }
            if (note != null) {
                Text(
                    stringResource(note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
    }
}

/** Jméno modelu pro člověka; bere ho i porovnání modelů v sheetu shrnutí. */
internal val AiProvider.title: StringResource
    get() = when (this) {
        AiProvider.GeminiNano -> Res.string.settings_ai_provider_nano
        AiProvider.Gemma -> Res.string.settings_ai_provider_gemma
        AiProvider.Qwen -> Res.string.settings_ai_provider_qwen
        AiProvider.EuroLlm -> Res.string.settings_ai_provider_eurollm
        AiProvider.Aya -> Res.string.settings_ai_provider_aya
        AiProvider.Apple -> Res.string.settings_ai_provider_apple
    }

internal val AiProvider.summary: StringResource
    get() = when (this) {
        AiProvider.GeminiNano -> Res.string.settings_ai_provider_nano_summary
        AiProvider.Gemma -> Res.string.settings_ai_provider_gemma_summary
        AiProvider.Qwen -> Res.string.settings_ai_provider_qwen_summary
        AiProvider.EuroLlm -> Res.string.settings_ai_provider_eurollm_summary
        AiProvider.Aya -> Res.string.settings_ai_provider_aya_summary
        AiProvider.Apple -> Res.string.settings_ai_provider_apple_summary
    }

/** Popis velikosti u volby modelu. */
internal val LiteRtModel.summary: StringResource
    get() = when (this) {
        LiteRtModel.E2B -> Res.string.settings_gemma_e2b_summary
        LiteRtModel.E4B -> Res.string.settings_gemma_e4b_summary
        LiteRtModel.Qwen3_4B -> Res.string.settings_qwen_4b_summary
        LiteRtModel.Qwen2_5_1_5B -> Res.string.settings_qwen_1_5b_summary
        LiteRtModel.Qwen3_0_6B -> Res.string.settings_qwen_0_6b_summary
        LiteRtModel.EuroLlm9B -> Res.string.settings_eurollm_9b_summary
        LiteRtModel.EuroMoe2_6B -> Res.string.settings_euromoe_summary
        LiteRtModel.AyaExpanse8B -> Res.string.settings_aya_8b_summary
    }

/** Model stahuje a maže aplikace sama ([ModelVariant.appManaged]). */
private val AiProvider.appManaged: Boolean get() = AiModels().variant(this).appManaged

private val AiTask.title: StringResource
    get() = when (this) {
        AiTask.Summary -> Res.string.ai_task_summary
        AiTask.Explain -> Res.string.ai_task_explain
        AiTask.Replies -> Res.string.ai_task_replies
        AiTask.Rewrite -> Res.string.ai_task_rewrite
        AiTask.Dates -> Res.string.ai_task_dates
        AiTask.Scam -> Res.string.ai_task_scam
        AiTask.Triage -> Res.string.ai_task_triage
        AiTask.Search -> Res.string.ai_task_search
        AiTask.Folders -> Res.string.ai_task_folders
        AiTask.Chat -> Res.string.ai_task_chat
        AiTask.Transcription -> Res.string.ai_task_transcription
        AiTask.PhotoDescription -> Res.string.ai_task_photo_description
    }
