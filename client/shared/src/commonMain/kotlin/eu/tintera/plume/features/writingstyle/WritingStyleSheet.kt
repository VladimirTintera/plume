package eu.tintera.plume.features.writingstyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.AiTextRepository
import eu.tintera.plume.core.telegram.TextStyleDetails
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.ButtonEmphasis
import eu.tintera.plume.core.ui.CustomEmojiIcon
import eu.tintera.plume.core.ui.MediumButton
import eu.tintera.plume.core.ui.MediumButtonHeight
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.writing_style_action_failed
import eu.tintera.plume.resources.writing_style_add
import eu.tintera.plume.resources.writing_style_added
import eu.tintera.plume.resources.writing_style_by
import eu.tintera.plume.resources.writing_style_example
import eu.tintera.plume.resources.writing_style_installs
import eu.tintera.plume.resources.writing_style_load_failed
import eu.tintera.plume.resources.writing_style_prompt
import eu.tintera.plume.resources.writing_style_remove
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Náhled stylu psaní z odkazu ([WritingStyleViewModel]). */
data class WritingStyleState(
    val details: TextStyleDetails? = null,
    val loading: Boolean = true,
    /** Styl se nenačetl (smazaný, špatný odkaz) — místo náhledu věta. */
    val error: UiText? = null,
    /** Běží přidání nebo odebrání — tlačítko se nesmí zmáčknout podruhé. */
    val busy: Boolean = false,
    /** Hláška pod tlačítkem (přidáno, nepovedlo se). */
    val notice: UiText? = null,
)

/**
 * Styl psaní z odkazu (`InternalLink.WritingStyle`): co dělá, příklad a „Přidat" — přidaný styl
 * pak nabízí „Zkontrolovat a přepsat…" mezi styly od Telegramu. Jestli ho uživatel už má, se
 * pozná ze seznamu stylů ([AiTextRepository.styles]), který server po přidání pošle znovu.
 */
class WritingStyleViewModel(
    private val name: String,
    private val aiText: AiTextRepository,
) : ViewModel() {
    private val logger = Logger.withTag("WritingStyle")

    private val _state = MutableStateFlow(WritingStyleState())
    val state: StateFlow<WritingStyleState> = _state.asStateFlow()

    /** Styl je mezi uživatelovými (přidaný, nebo jeho vlastní). */
    val added: StateFlow<Boolean> = aiText.styles.map { styles -> styles.any { it.name == name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            aiText.style(name).fold(
                onSuccess = { details -> _state.update { it.copy(details = details, loading = false) } },
                onFailure = { failure ->
                    logger.w(failure) { "Styl psaní z odkazu se nepodařilo načíst" }
                    _state.update { it.copy(loading = false, error = failure.userMessage(Res.string.writing_style_load_failed)) }
                },
            )
        }
    }

    fun add() = change(added = true) { aiText.addStyle(name) }

    /** Vlastní styl uživatele jde jen smazat — to náhled z odkazu nenabízí (dělá se v přepisu). */
    fun remove() = change(added = false) { aiText.removeStyle(name) }

    private fun change(added: Boolean, request: suspend () -> Result<Unit>) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, notice = null) }
        viewModelScope.launch {
            request().fold(
                onSuccess = {
                    _state.update { it.copy(busy = false, notice = if (added) UiText(Res.string.writing_style_added) else null) }
                },
                onFailure = { failure ->
                    logger.w(failure) { "Styl psaní se nepodařilo přidat nebo odebrat" }
                    _state.update { it.copy(busy = false, notice = failure.userMessage(Res.string.writing_style_action_failed)) }
                },
            )
        }
    }
}

/**
 * Sheet s náhledem stylu psaní z odkazu. Otevřený drží volající (obrazovka konverzace, hostitel
 * odkazů zvenčí), ViewModel má klíč podle jména stylu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WritingStyleSheet(name: String, onDismiss: () -> Unit) {
    val viewModel: WritingStyleViewModel = koinViewModel(key = "writing-style-$name", parameters = { parametersOf(name) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    val added by viewModel.added.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberRestoringScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            val details = state.details
            when {
                state.loading -> Box(Modifier.fillMaxWidth().height(MediumButtonHeight * 2), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
                details == null -> Text(
                    state.error?.resolve().orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> StyleDetails(details)
            }
            if (details != null) {
                MediumButton(
                    onClick = if (added) viewModel::remove else viewModel::add,
                    enabled = !state.busy && !(added && details.option.isCreator),
                    emphasis = if (added) ButtonEmphasis.Tonal else ButtonEmphasis.Filled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (added) Res.string.writing_style_remove else Res.string.writing_style_add))
                }
            }
            state.notice?.let { notice ->
                Text(notice.resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StyleDetails(details: TextStyleDetails) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        details.option.customEmojiId?.let { CustomEmojiIcon(it, STYLE_ICON) }
        Column {
            SheetTitle(details.option.title)
            val by = details.creatorName?.let { stringResource(Res.string.writing_style_by, it) }
            val installs = details.installCount.takeIf { it > 0 }
                ?.let { pluralStringResource(Res.plurals.writing_style_installs, it, it) }
            listOfNotNull(by, installs).takeIf { it.isNotEmpty() }?.let { parts ->
                Text(
                    parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (details.prompt.isNotBlank()) {
        LabeledBlock(stringResource(Res.string.writing_style_prompt), details.prompt)
    }
    details.example?.let { example ->
        LabeledBlock(stringResource(Res.string.writing_style_example), example.source, example.result)
    }
}

/** Nadpis a pod ním karta s textem; s [result] dva texty nad sebou (před a po). */
@Composable
private fun LabeledBlock(title: String, text: String, result: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = ShapeDefaults.Large, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (result != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                result?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}

private val STYLE_ICON = 40.dp

