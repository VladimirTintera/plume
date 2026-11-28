package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ai.variantsFor
import eu.tintera.plume.core.ai.variantFor
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ui.GroupActionText
import eu.tintera.plume.core.ui.GroupAction
import eu.tintera.plume.core.ui.ActionButtonGroup
import eu.tintera.plume.core.ui.rememberExpandedSheetState
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ShapeDefaults
import eu.tintera.plume.core.ui.SheetTitle
import eu.tintera.plume.resources.rewrite_emoji_changed_text
import eu.tintera.plume.core.ai.onlyEmojiAdded
import eu.tintera.plume.core.translation.OnDeviceTranslator
import eu.tintera.plume.core.translation.deviceTranslationCode
import eu.tintera.plume.core.language.LanguageDetector
import eu.tintera.plume.core.telegram.platformLanguageCode
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import eu.tintera.plume.resources.translation_device_unsupported
import eu.tintera.plume.resources.translation_device_same
import eu.tintera.plume.resources.translation_device_download_failed
import eu.tintera.plume.resources.translation_device_download_text
import eu.tintera.plume.resources.translation_device_download
import eu.tintera.plume.resources.translation_device_downloading
import eu.tintera.plume.resources.translation_failed
import eu.tintera.plume.resources.rewrite_translate_disclaimer
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.resources.tone_rude
import eu.tintera.plume.resources.tone_irritated
import eu.tintera.plume.resources.tone_fine
import eu.tintera.plume.resources.tone_checking
import eu.tintera.plume.resources.mood_24dp
import eu.tintera.plume.resources.info_24dp
import eu.tintera.plume.core.ai.toneVerdictOf
import eu.tintera.ai.core.generateAnswer
import eu.tintera.plume.core.ai.ToneAnswer
import eu.tintera.plume.core.ai.tonePrompt
import eu.tintera.plume.core.ai.parseTone
import eu.tintera.plume.core.ai.ToneVerdict
import eu.tintera.plume.core.ai.ToneIssue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import eu.tintera.plume.core.telegram.AiTextRepository
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.rewrite_style_remove
import eu.tintera.plume.resources.rewrite_style_link_copied
import eu.tintera.plume.resources.rewrite_style_failed
import eu.tintera.plume.resources.rewrite_style_delete_title
import eu.tintera.plume.resources.rewrite_style_delete_text
import eu.tintera.plume.resources.rewrite_style_delete
import eu.tintera.plume.resources.rewrite_style_custom
import eu.tintera.plume.resources.rewrite_style_copy_link
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.CustomEmojiIcon
import eu.tintera.plume.core.ui.TextClipboard
import eu.tintera.plume.core.telegram.within
import eu.tintera.plume.core.telegram.FormatSpan
import eu.tintera.plume.core.telegram.ComposedText
import eu.tintera.plume.core.telegram.DraftChange
import eu.tintera.plume.core.telegram.DraftDiff
import eu.tintera.plume.core.telegram.TextStyleOption
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.telegram.localizedLanguageName
import eu.tintera.plume.resources.rewrite_on_device
import eu.tintera.plume.resources.rewrite_on_server
import eu.tintera.plume.resources.rewrite_server_disclaimer
import eu.tintera.plume.resources.rewrite_server_failed
import eu.tintera.plume.resources.rewrite_server_fix
import eu.tintera.plume.resources.rewrite_server_translate
import eu.tintera.plume.resources.rewrite_server_translate_to
import eu.tintera.plume.resources.rewrite_server_emoji
import org.jetbrains.compose.resources.StringResource
import eu.tintera.plume.core.ai.MAX_REWRITE_CHARS
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiException
import eu.tintera.ai.core.OnDeviceAiStatus
import eu.tintera.plume.core.ai.RewriteStyle
import eu.tintera.plume.core.ai.cleanRewrite
import eu.tintera.ai.core.isReportable
import eu.tintera.plume.core.ai.rewritePrompt
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_close
import eu.tintera.plume.resources.rewrite_disclaimer
import eu.tintera.plume.resources.rewrite_failed
import eu.tintera.plume.resources.rewrite_fix
import eu.tintera.plume.resources.rewrite_pick
import eu.tintera.plume.resources.rewrite_polite
import eu.tintera.plume.resources.rewrite_shorter
import eu.tintera.plume.resources.rewrite_title
import eu.tintera.plume.resources.rewrite_unchanged
import eu.tintera.plume.resources.rewrite_use
import eu.tintera.plume.resources.summary_model_missing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Je v poli co přepsat? Prázdné ne, dlouhé taky ne — výstup modelu má strop. */
internal fun rewritable(text: String): Boolean = text.isNotBlank() && text.length <= MAX_REWRITE_CHARS

/** Kontrola tónu konceptu ([DraftRewriteViewModel.checkTone]). */
sealed interface ToneState {
    /** Neví se (ještě neběželo, model není, nebo si model nebyl jistý) — nic se neukazuje. */
    data object Unknown : ToneState

    data object Checking : ToneState

    data class Known(val verdict: ToneVerdict) : ToneState
}

/**
 * Čím se přepisuje: modelem v zařízení ([Local]), nebo na serveru Telegramu — opravou chyb
 * ([ServerFix], `fixTextWithAi`), jeho stylem psaní ([ServerStyle]), překladem
 * ([ServerTranslate]) či doplněním emoji ([ServerEmoji]); poslední tři jsou `composeTextWithAi`.
 */
sealed interface RewriteChoice {
    data class Local(val style: RewriteStyle) : RewriteChoice

    /**
     * Překlad konceptu v telefonu (ML Kit Translation, jako „Překládat v telefonu" u zprávy) do
     * jazyka [languageCode] (kód z `TRANSLATION_LANGUAGES`). Jazykový model na to není — překlad
     * je jeho slabé místo a ML Kit je stavěný přímo na to.
     */
    data class LocalTranslate(val languageCode: String) : RewriteChoice

    data object ServerFix : RewriteChoice

    data class ServerStyle(val style: TextStyleOption) : RewriteChoice

    /** Překlad konceptu do jazyka [languageCode] (kód z `TRANSLATION_LANGUAGES`). */
    data class ServerTranslate(val languageCode: String) : RewriteChoice

    data object ServerEmoji : RewriteChoice

    /** Text odchází na server Telegramu (sheet to pod výsledkem říká). */
    val onServer: Boolean get() = this !is Local && this !is LocalTranslate
}

/** Stav přepisu rozepsané zprávy. */
sealed interface RewriteState {
    /** Nic neběží; sheet čeká na výběr stylu. */
    data object Idle : RewriteState

    /** Model píše; [text] je zatím napsaný kus (může být prázdný). */
    data class Working(val choice: RewriteChoice, val text: String) : RewriteState

    /**
     * Hotovo. [text] je očištěný výstup ([cleanRewrite]); u opravy chyb navíc [diff] — tentýž
     * text i se smazanými kusy a vyznačenými změnami (od serveru, u opravy v telefonu z [draftDiff]).
     * [formats] je formátování výsledku: server ho vrací posunuté na nový text, model v telefonu
     * píše holý text a formátování nemá.
     */
    data class Done(
        val choice: RewriteChoice,
        val text: String,
        val diff: DraftDiff? = null,
        val formats: List<FormatSpan> = emptyList(),
    ) : RewriteState {
        /** Co „Použít" vloží do pole. */
        val composed: ComposedText get() = ComposedText(text, formats)
    }

    data object ModelMissing : RewriteState

    /** Překlad v telefonu potřebuje jazykové balíčky; stáhnou se až na „Stáhnout". */
    data class NeedsDownload(val choice: RewriteChoice.LocalTranslate) : RewriteState

    /** Jazykové balíčky se stahují. */
    data class Downloading(val choice: RewriteChoice.LocalTranslate) : RewriteState

    data class Failed(val choice: RewriteChoice, val reason: UiText) : RewriteState
}

/**
 * Přepis rozepsané zprávy modelem v zařízení („kratší", „zdvořileji", „opravit překlepy").
 *
 * Samostatný ViewModel jako [ChatSummaryViewModel]: experimentální doplněk, který se dá celý
 * vyjmout. **Nic neodesílá a pole nemění sám** — výsledek jen ukáže a do pole ho vloží až
 * ťuknutí na „Použít" (viz [DraftRewriteSheet]).
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DraftRewriteViewModel(
    private val ai: OnDeviceAi,
    private val settings: AppSettings,
    private val aiText: AiTextRepository,
    /** Kopírování odkazu na vlastní styl. */
    private val clipboard: TextClipboard? = null,
    /** Překlad v telefonu; `null` = platforma ho nemá (iOS, desktop). */
    private val translator: OnDeviceTranslator? = null,
    private val languageDetector: LanguageDetector = LanguageDetector { null },
) : ViewModel() {
    private val logger = Logger.withTag("DraftRewrite")

    /** Nabízí se překlad konceptu v telefonu — nezávisle na AI v zařízení, jen podle platformy. */
    val translatesOnDevice: Boolean get() = translator != null

    /** Umí telefon překládat do / z jazyka [code] (kód z `TRANSLATION_LANGUAGES`)? */
    fun translatesTo(code: String): Boolean =
        translator?.let { t -> deviceTranslationCode(code)?.let(t::supports) } == true

    /** Styly psaní od serveru Telegramu; prázdné = nabízí se jen oprava chyb. */
    val serverStyles: StateFlow<List<TextStyleOption>> = aiText.styles

    private val _styleNotice = MutableStateFlow<UiText?>(null)

    /** Hláška ke správě vlastního stylu (odkaz zkopírován, nepovedlo se); `null` = nic. */
    val styleNotice: StateFlow<UiText?> = _styleNotice.asStateFlow()

    /** Zkopíruje odkaz na vlastní styl — ten se dá poslat, kdo ho otevře, může si ho přidat. */
    fun copyStyleLink(style: TextStyleOption) {
        viewModelScope.launch {
            aiText.styleLink(style.name).fold(
                onSuccess = { link ->
                    clipboard?.copy(link)
                    _styleNotice.value = if (clipboard?.confirmsCopy == true) null else UiText(Res.string.rewrite_style_link_copied)
                },
                onFailure = { failure ->
                    logger.w(failure) { "Odkaz na styl psaní se nepodařilo vytvořit" }
                    _styleNotice.value = failure.userMessage(Res.string.rewrite_style_failed)
                },
            )
        }
    }

    /**
     * Odebere vlastní styl z nabídky. Styl, který uživatel sám založil, jde jen SMAZAT — pro
     * všechny, kdo si ho přidali (`removeTextCompositionStyle` ho nevezme); potvrzuje to sheet.
     * Nabídka se změní sama, server pošle nový seznam stylů updatem.
     */
    fun removeStyle(style: TextStyleOption) {
        viewModelScope.launch {
            (if (style.isCreator) aiText.deleteStyle(style.name) else aiText.removeStyle(style.name))
                .onSuccess { _styleNotice.value = null }
                .onFailure { failure ->
                    logger.w(failure) { "Styl psaní se nepodařilo odebrat" }
                    _styleNotice.value = failure.userMessage(Res.string.rewrite_style_failed)
                }
        }
    }

    /** Přepis modelem v zařízení: jen se zapnutou AI a na zařízení, které model má nebo mít může. */
    val available: StateFlow<Boolean> = combine(
        settings.onDeviceAiEnabled,
        ai.variantsFor(AiTask.Rewrite, settings).flatMapLatest { variant ->
            // Pojistka jako u shrnutí: nepodařilo se zjistit = nenabízet.
            flow { emit(ai.status(variant) != OnDeviceAiStatus.Unsupported) }.catch { emit(false) }
        },
    ) { enabled, supported -> enabled && supported }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _state = MutableStateFlow<RewriteState>(RewriteState.Idle)
    val state: StateFlow<RewriteState> = _state.asStateFlow()

    private var job: Job? = null

    private val _tone = MutableStateFlow<ToneState>(ToneState.Unknown)

    /** Jak koncept vyzní ([checkTone]); běží sám po otevření sheetu. */
    val tone: StateFlow<ToneState> = _tone.asStateFlow()

    private var toneJob: Job? = null

    /**
     * Kontrola tónu konceptu („nezní to podrážděně?"). Jen klasifikace — nic nepřepisuje.
     * Model, který není připravený, se neptá a chyba znamená mlčet: kontrola je doplněk sheetu,
     * ne jeho účel. Přepis ji ruší ([rewrite]), aby se dva dotazy na model nepředbíhaly.
     */
    fun checkTone(text: String) {
        toneJob?.cancel()
        _tone.value = ToneState.Checking
        toneJob = viewModelScope.launch {
            val variant = ai.variantFor(AiTask.Rewrite, settings)
            if (ai.status(variant) != OnDeviceAiStatus.Ready) {
                _tone.value = ToneState.Unknown
                return@launch
            }
            val verdict = try {
                ai.generateAnswer(
                    variant,
                    ToneAnswer::class,
                    prompt = { structured -> tonePrompt(text, structured) },
                    fromStructured = ::toneVerdictOf,
                    fromText = ::parseTone,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.i(e) { "Tón se nepodařilo posoudit" }
                null
            }
            _tone.value = verdict?.let { ToneState.Known(it) } ?: ToneState.Unknown
        }
    }

    /**
     * Přepíše koncept [draft] volbou [choice]. Vždy z PŮVODNÍHO textu, ne z předchozího přepisu.
     * Server dostane koncept i s formátováním, model v telefonu jen text.
     */
    fun rewrite(draft: ComposedText, choice: RewriteChoice) {
        val text = draft.text
        job?.cancel()
        if (_tone.value == ToneState.Checking) {
            toneJob?.cancel()
            _tone.value = ToneState.Unknown
        }
        _state.value = RewriteState.Working(choice, "")
        job = viewModelScope.launch {
            when (choice) {
                is RewriteChoice.Local -> rewriteLocally(text, choice)
                is RewriteChoice.LocalTranslate -> translateLocally(text, choice, download = false)
                RewriteChoice.ServerFix -> aiText.fix(draft).fold(
                    onSuccess = { fixed ->
                        val result = fixed.text.trimmed()
                        _state.value = RewriteState.Done(choice, result.text, fixed.diff, result.formats)
                    },
                    onFailure = { failure -> serverFailed(choice, failure) },
                )
                is RewriteChoice.ServerStyle -> composeOnServer(choice) { aiText.compose(draft, styleName = choice.style.name) }
                is RewriteChoice.ServerTranslate ->
                    composeOnServer(choice) { aiText.compose(draft, translateTo = choice.languageCode) }
                RewriteChoice.ServerEmoji -> composeOnServer(choice) { aiText.compose(draft, addEmojis = true) }
            }
        }
    }

    /** „Stáhnout" u překladu v telefonu: balíčky a hned překlad. */
    fun downloadModels(text: String) {
        val choice = (_state.value as? RewriteState.NeedsDownload)?.choice ?: return
        job?.cancel()
        job = viewModelScope.launch { translateLocally(text, choice, download = true) }
    }

    /**
     * Překlad konceptu v telefonu, stejnou cestou jako překlad zprávy (`ConversationTranslation`):
     * jazyk rozpozná zařízení, chybějící balíčky se stáhnou až na výslovné „Stáhnout".
     *
     * **Nerozpoznaný jazyk se bere jako jazyk aplikace.** Koncept bývá krátký („Ahoj, jak se
     * máš") a rozpoznání pod prahem jistoty vrátí `null`; u zprávy by se překlad odmítl, ale
     * koncept píše uživatel a nejspíš v jazyce, ve kterém aplikaci používá. Kdyby to nesedělo,
     * výsledek uvidí dřív, než ho použije.
     */
    private suspend fun translateLocally(text: String, choice: RewriteChoice.LocalTranslate, download: Boolean) {
        val translator = translator ?: return
        val source = (languageDetector.detect(text) ?: platformLanguageCode).let(::deviceTranslationCode)
        val target = deviceTranslationCode(choice.languageCode)
        val problem = when {
            source == null || target == null || !translator.supports(source) || !translator.supports(target) ->
                Res.string.translation_device_unsupported
            source == target -> Res.string.translation_device_same
            else -> null
        }
        if (problem != null || source == null || target == null) {
            _state.value = RewriteState.Failed(choice, UiText(problem ?: Res.string.translation_failed))
            return
        }
        if (!translator.hasModels(source, target)) {
            if (!download) {
                _state.value = RewriteState.NeedsDownload(choice)
                return
            }
            _state.value = RewriteState.Downloading(choice)
            if (translator.download(source, target).isFailure) {
                _state.value = RewriteState.Failed(choice, UiText(Res.string.translation_device_download_failed))
                return
            }
        }
        _state.value = RewriteState.Working(choice, "")
        translator.translate(text, source, target).fold(
            onSuccess = { result ->
                _state.value = if (result.isBlank()) {
                    RewriteState.Failed(choice, UiText(Res.string.translation_failed))
                } else {
                    RewriteState.Done(choice, result.trim())
                }
            },
            onFailure = { failure ->
                logger.w(failure) { "Koncept se v telefonu nepodařilo přeložit" }
                _state.value = RewriteState.Failed(choice, UiText(Res.string.translation_failed))
            },
        )
    }

    /** Přepis na serveru (`composeTextWithAi`): prázdný výsledek je selhání, ne „nic se nezměnilo". */
    private suspend fun composeOnServer(choice: RewriteChoice, request: suspend () -> Result<ComposedText>) {
        request().fold(
            onSuccess = { composed ->
                // Oříznout i s formátováním: rozsahy se posunou o to, co zmizelo zepředu.
                val result = composed.trimmed()
                _state.value = if (result.text.isBlank()) {
                    RewriteState.Failed(choice, UiText(Res.string.rewrite_failed))
                } else {
                    RewriteState.Done(choice, result.text, formats = result.formats)
                }
            },
            onFailure = { failure -> serverFailed(choice, failure) },
        )
    }

    /** Selhání serveru: věta pro uživatele (`AICOMPOSE_FLOOD_PREMIUM` = došly bezplatné úpravy). */
    private fun serverFailed(choice: RewriteChoice, failure: Throwable) {
        logger.w(failure) { "Úprava textu na serveru se nepovedla" }
        _state.value = RewriteState.Failed(choice, failure.userMessage(Res.string.rewrite_server_failed))
    }

    private suspend fun rewriteLocally(text: String, choice: RewriteChoice.Local) {
        val style = choice.style
        val variant = ai.variantFor(AiTask.Rewrite, settings)
        if (ai.status(variant) != OnDeviceAiStatus.Ready) {
            _state.value = RewriteState.ModelMissing
            return
        }
        try {
            var last = ""
            ai.generate(variant, rewritePrompt(text, style)).collect { chunk ->
                last = chunk.text
                _state.value = RewriteState.Working(choice, cleanRewrite(chunk.text))
            }
            val result = cleanRewrite(last)
            _state.value = if (result.isBlank()) {
                logger.w { "Model přepisu nenapsal žádný text" }
                RewriteState.Failed(choice, UiText(Res.string.rewrite_failed))
            } else if (style == RewriteStyle.Emoji && !onlyEmojiAdded(text, result)) {
                // Pojistka: model měl jen vložit emoji, ale sáhl i na text. Takový výsledek se
                // nenabízí — v záplavě emoji by změněné slovo nikdo nepoznal.
                logger.i { "Model při přidávání emoji změnil i text — výsledek zahozen" }
                RewriteState.Failed(choice, UiText(Res.string.rewrite_emoji_changed_text))
            } else {
                // Oprava překlepů ukazuje, co se změnilo, jako oprava od serveru — rozdíl spočítá
                // aplikace ([draftDiff]); u „Kratší" a „Zdvořileji" se mění celé věty a zvýraznění
                // by bylo jen šum.
                // U emoji je zvýraznění ukáže a potvrdí, že se nic jiného nezměnilo.
                val diff = if (style == RewriteStyle.Fix || style == RewriteStyle.Emoji) {
                    draftDiff(text.trim(), result).takeIf { it.changes.isNotEmpty() }
                } else {
                    null
                }
                RewriteState.Done(choice, result, diff)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OnDeviceAiException) {
            if (e.isReportable) logger.e(e) { "Přepis se nepovedl" } else logger.w(e) { "Přepis se nepovedl" }
            _state.value = RewriteState.Failed(choice, e.userMessage())
        } catch (e: Exception) {
            logger.e(e) { "Přepis se nepovedl" }
            _state.value = RewriteState.Failed(choice, UiText(Res.string.rewrite_failed))
        }
    }

    /** Zavření sheetu: rozpracovaný přepis se zahodí. */
    fun dismiss() {
        job?.cancel()
        job = null
        toneJob?.cancel()
        toneJob = null
        _state.value = RewriteState.Idle
        _tone.value = ToneState.Unknown
        _styleNotice.value = null
    }
}

/**
 * Přepis konceptu pro obrazovku konverzace: jestli se nabízí a jestli je sheet otevřený.
 *
 * Drží ho vstupní pole (`MessageInput`), které má koncept v ruce — ne `ConversationScreen`,
 * který je v dexu na hraně (viz „Gotchas" v CLAUDE.md).
 */
@Stable
internal class DraftRewrite(
    val viewModel: DraftRewriteViewModel,
    private val available: State<Boolean>,
) {
    /** Koncept, který se přepisuje (i s formátováním); `null` = sheet zavřený. */
    var source by mutableStateOf<ComposedText?>(null)
        private set

    /** Smí text na server Telegramu? Ne v tajném chatu; nastavuje vstupní pole. */
    var serverAllowed by mutableStateOf(true)
        internal set

    /** Přepis modelem v zařízení se nabízí (zapnutá AI, podporované zařízení). */
    val localAvailable: Boolean get() = available.value

    /** Překlad v telefonu (ML Kit) — platí i bez AI v zařízení a i v tajném chatu. */
    val translateAvailable: Boolean get() = viewModel.translatesOnDevice

    /**
     * Nabídnout „Zkontrolovat a přepsat…"? Model v zařízení, nebo server — úpravy od serveru
     * tak má i telefon bez AI v zařízení. Jestli je v poli co přepsat ([rewritable]), rozhoduje
     * pole samo.
     */
    val offered: Boolean get() = available.value || serverAllowed || viewModel.translatesOnDevice

    fun open(draft: ComposedText) {
        source = draft
    }

    fun close() {
        source = null
        viewModel.dismiss()
    }
}

/**
 * Bez id chatu v klíči: ViewModel patří položce navigace konverzace (vlastní úložiště, viz
 * „Zásobník pro každou sekci"), a stav nese jen otevřený sheet, ne nic z chatu.
 */
@Composable
internal fun rememberDraftRewrite(serverAllowed: Boolean): DraftRewrite {
    val viewModel: DraftRewriteViewModel = koinViewModel(key = "draft-rewrite")
    val available = viewModel.available.collectAsStateWithLifecycle()
    return remember(viewModel) { DraftRewrite(viewModel, available) }.also { it.serverAllowed = serverAllowed }
}

/**
 * Sheet přepisu: výběr stylu, výsledek a „Použít". Styl se volí ťuknutím a přepis běží hned;
 * jiný styl přepíše znovu PŮVODNÍ text. Původní text je nahoře kvůli porovnání.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DraftRewriteSheet(rewrite: DraftRewrite, onUse: (ComposedText) -> Unit) {
    val draft = rewrite.source ?: return
    val source = draft.text
    val state by rewrite.viewModel.state.collectAsStateWithLifecycle()
    val tone by rewrite.viewModel.tone.collectAsStateWithLifecycle()
    // Tón se zjišťuje sám po otevření: je to dotaz „jak to zní", který si uživatel otevřením
    // sheetu položil. Jednou na text, ne při každém složení.
    LaunchedEffect(source) { rewrite.viewModel.checkTone(source) }
    val serverStyles by rewrite.viewModel.serverStyles.collectAsStateWithLifecycle()
    val sheetState = rememberExpandedSheetState()
    // Výběr jazyka překladu je sheet NAD tímhle, jako u překladu zprávy. Drží, KTERÝ překlad
    // se vybírá (v telefonu, nebo na serveru); `null` = výběr zavřený.
    var pickLanguageFor by remember { mutableStateOf<LanguagePick?>(null) }
    val choice = when (val s = state) {
        is RewriteState.Working -> s.choice
        is RewriteState.Done -> s.choice
        is RewriteState.Failed -> s.choice
        is RewriteState.NeedsDownload -> s.choice
        is RewriteState.Downloading -> s.choice
        else -> null
    }

    ModalBottomSheet(onDismissRequest = rewrite::close, sheetState = sheetState) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberRestoringScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        ) {
            SheetTitle(stringResource(Res.string.rewrite_title))
            Text(
                formattedDraft(draft),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 6,
            )
            ToneLine(tone)
            /*
             * Dvě řady: model v zařízení a server Telegramu. Odděleně a s nadpisem, protože se
             * liší tím podstatným — kam text odchází. Kdo AI v zařízení nemá, vidí jen server;
             * v tajném chatu jen zařízení.
             */
            val local = rewrite.localAvailable || rewrite.translateAvailable
            if (local) {
                ChoiceRow(title = Res.string.rewrite_on_device.takeIf { rewrite.serverAllowed }) {
                    if (rewrite.localAvailable) {
                        RewriteStyle.entries.forEach { option ->
                            val option = RewriteChoice.Local(option)
                            FilterChip(
                                selected = option == choice,
                                onClick = { rewrite.viewModel.rewrite(draft, option) },
                                label = { Text(stringResource(option.style.label)) },
                                shapes = FilterChipDefaults.shapes(),
                            )
                        }
                    }
                    if (rewrite.translateAvailable) {
                        TranslateChip(
                            selected = (choice as? RewriteChoice.LocalTranslate)?.languageCode,
                            onClick = { pickLanguageFor = LanguagePick.Device },
                        )
                    }
                }
            }
            if (rewrite.serverAllowed) {
                ChoiceRow(title = Res.string.rewrite_on_server.takeIf { local }) {
                    FilterChip(
                        selected = choice == RewriteChoice.ServerFix,
                        onClick = { rewrite.viewModel.rewrite(draft, RewriteChoice.ServerFix) },
                        label = { Text(stringResource(Res.string.rewrite_server_fix)) },
                        shapes = FilterChipDefaults.shapes(),
                    )
                    TranslateChip(
                        selected = (choice as? RewriteChoice.ServerTranslate)?.languageCode,
                        onClick = { pickLanguageFor = LanguagePick.Server },
                    )
                    FilterChip(
                        selected = choice == RewriteChoice.ServerEmoji,
                        onClick = { rewrite.viewModel.rewrite(draft, RewriteChoice.ServerEmoji) },
                        label = { Text(stringResource(Res.string.rewrite_server_emoji)) },
                        shapes = FilterChipDefaults.shapes(),
                    )
                    serverStyles.forEach { style ->
                        val option = RewriteChoice.ServerStyle(style)
                        FilterChip(
                            selected = option == choice,
                            onClick = { rewrite.viewModel.rewrite(draft, option) },
                            label = { Text(style.title) },
                            // Ikonu stylu (vlastní emoji) mají výchozí i vlastní styly.
                            leadingIcon = style.customEmojiId?.let { id -> { CustomEmojiIcon(id, FilterChipDefaults.IconSize) } },
                            shapes = FilterChipDefaults.shapes(),
                        )
                    }
                }
            }

            when (val s = state) {
                RewriteState.Idle -> Text(
                    stringResource(Res.string.rewrite_pick),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is RewriteState.Working -> RewriteResult(s.text, working = true)
                is RewriteState.Done -> {
                    RewriteResult(s.text, working = false, diff = s.diff, formats = s.formats)
                    if (s.text == source.trim()) {
                        Text(
                            stringResource(Res.string.rewrite_unchanged),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                RewriteState.ModelMissing -> Text(
                    stringResource(Res.string.summary_model_missing),
                    style = MaterialTheme.typography.bodyLarge,
                )
                is RewriteState.NeedsDownload -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(Res.string.translation_device_download_text),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    FilledTonalButton(onClick = { rewrite.viewModel.downloadModels(source) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.translation_device_download))
                    }
                }
                is RewriteState.Downloading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LoadingIndicator(Modifier.size(32.dp))
                    Text(stringResource(Res.string.translation_device_downloading), style = MaterialTheme.typography.bodyLarge)
                }
                is RewriteState.Failed -> {
                    Text(
                        stringResource(
                            if (s.choice is RewriteChoice.LocalTranslate || s.choice is RewriteChoice.ServerTranslate) {
                                Res.string.translation_failed
                            } else {
                                Res.string.rewrite_failed
                            },
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        s.reason.resolve(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Vybraný vlastní styl jde sdílet odkazem a odebrat z nabídky.
            ((choice as? RewriteChoice.ServerStyle)?.style)?.takeIf { it.isCustom }?.let { style ->
                CustomStyleActions(style, rewrite.viewModel)
            }

            val close = stringResource(Res.string.common_close)
            val use = stringResource(Res.string.rewrite_use)
            val done = state as? RewriteState.Done
            val canUse = done != null && done.text != source.trim()
            val onUseClick = {
                done?.let { onUse(it.composed) }
                rewrite.close()
            }
            ActionButtonGroup(
                listOf(
                    GroupAction(close, rewrite::close, compressionLimit = ButtonDefaults.TextButtonContentPadding) { modifier, source ->
                        TextButton(onClick = rewrite::close, modifier = modifier, interactionSource = source, shapes = ButtonDefaults.shapes()) { GroupActionText(close) }
                    },
                    GroupAction(use, onUseClick, enabled = canUse) { modifier, source ->
                        Button(onClick = onUseClick, modifier = modifier, enabled = canUse, interactionSource = source, shapes = ButtonDefaults.shapes()) { GroupActionText(use) }
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // Kam text šel, podle toho, čím se přepisovalo; před první volbou podle toho, co
            // sheet nabízí. Bez modelu v telefonu (jen překlad) je to věta o serveru — o modelu,
            // který nic nepřepisuje, by lhala.
            val onServer = choice?.onServer ?: !rewrite.localAvailable
            Text(
                stringResource(
                    when {
                        onServer -> Res.string.rewrite_server_disclaimer
                        choice is RewriteChoice.LocalTranslate -> Res.string.rewrite_translate_disclaimer
                        else -> Res.string.rewrite_disclaimer
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    pickLanguageFor?.let { pick ->
        val device = pick == LanguagePick.Device
        TranslationLanguageSheet(
            selected = when (val c = choice) {
                is RewriteChoice.LocalTranslate -> c.languageCode.takeIf { device }
                is RewriteChoice.ServerTranslate -> c.languageCode.takeIf { !device }
                else -> null
            }.orEmpty(),
            onPick = { code ->
                pickLanguageFor = null
                rewrite.viewModel.rewrite(
                    draft,
                    if (device) RewriteChoice.LocalTranslate(code) else RewriteChoice.ServerTranslate(code),
                )
            },
            onDismiss = { pickLanguageFor = null },
            // Telefon umí jen část jazyků serveru; co neumí, se v jeho výběru neukáže.
            available = if (device) rewrite.viewModel::translatesTo else { _ -> true },
        )
    }
}

/** Pro který překlad je otevřený výběr jazyka. */
private enum class LanguagePick { Device, Server }

/** Čip překladu: nese vybraný jazyk; ťuknutí vždy otevře výběr, i k překladu do jiného jazyka. */
@Composable
private fun TranslateChip(selected: String?, onClick: () -> Unit) {
    FilterChip(
        selected = selected != null,
        onClick = onClick,
        label = {
            Text(
                selected?.let { stringResource(Res.string.rewrite_server_translate_to, languageName(it)) }
                    ?: stringResource(Res.string.rewrite_server_translate),
            )
        },
        shapes = FilterChipDefaults.shapes(),
    )
}

/** Název jazyka v jazyce aplikace (od systému); co systém nezná, ukáže se kódem. */
private fun languageName(code: String): String = localizedLanguageName(code) ?: code

/** Řada voleb přepisu, nad ní případně nadpis (jen když jsou řady dvě). */
@Composable
private fun ChoiceRow(title: StringResource?, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        title?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/**
 * Změny z opravy na serveru přímo v textu: vložené a nahrazené na podkladu `primaryContainer`,
 * smazané přeškrtnuté chybovou barvou. Rozsahy jsou v UTF-16 jako u entit; mimo text se oříznou.
 */
@Composable
private fun diffText(diff: DraftDiff): AnnotatedString {
    val added = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    val removed = SpanStyle(
        color = MaterialTheme.colorScheme.error,
        textDecoration = TextDecoration.LineThrough,
    )
    return buildAnnotatedString {
        append(diff.text)
        diff.changes.forEach { change ->
            val start = change.offset.coerceIn(0, diff.text.length)
            val end = (change.offset + change.length).coerceIn(start, diff.text.length)
            addStyle(if (change.kind == DraftChange.Kind.Delete) removed else added, start, end)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RewriteResult(text: String, working: Boolean, diff: DraftDiff? = null, formats: List<FormatSpan> = emptyList()) {
    Surface(
        shape = ShapeDefaults.Large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            if (text.isNotEmpty()) {
                // Barva výslovně: zděděná vyšla v sheetu šedá jako původní text nad kartou
                // (ověřeno na emulátoru) a výsledek, o kterém se rozhoduje, nesmí vypadat potlačeně.
                SelectionContainer {
                    if (diff != null && diff.changes.isNotEmpty()) {
                        Text(diffText(diff), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    } else {
                        Text(
                            formattedDraft(ComposedText(text, formats)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (working) LoadingIndicator(Modifier.size(32.dp))
        }
    }
}

/**
 * Koncept i s formátováním, jak ho kreslí pole ([draftSpanStyle]) — ať je před „Použít" vidět,
 * že tučné a odkazy přepis přežily.
 */
@Composable
private fun formattedDraft(draft: ComposedText): AnnotatedString {
    val content = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    return remember(draft, content, accent) {
        buildAnnotatedString {
            append(draft.text)
            draft.formats.within(draft.text.length).forEach { span ->
                span.format.draftSpanStyle(content, accent)?.let { addStyle(it, span.start, span.end) }
            }
        }
    }
}

/**
 * Správa vybraného vlastního stylu: odkaz ke sdílení a odebrání (založený uživatelem jde jen
 * smazat, pro všechny — potvrzuje se).
 */
@Composable
private fun CustomStyleActions(style: TextStyleOption, viewModel: DraftRewriteViewModel) {
    val notice by viewModel.styleNotice.collectAsStateWithLifecycle()
    var confirmDelete by remember(style.name) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.rewrite_style_custom),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { viewModel.copyStyleLink(style) }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.rewrite_style_copy_link))
            }
            TextButton(
                onClick = { if (style.isCreator) confirmDelete = true else viewModel.removeStyle(style) },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(if (style.isCreator) Res.string.rewrite_style_delete else Res.string.rewrite_style_remove))
            }
        }
        notice?.let { text ->
            Text(text.resolve(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(Res.string.rewrite_style_delete_title, style.title),
            text = stringResource(Res.string.rewrite_style_delete_text),
            confirmLabel = stringResource(Res.string.rewrite_style_delete),
            onConfirm = {
                confirmDelete = false
                viewModel.removeStyle(style)
            },
            onDismiss = { confirmDelete = false },
            icon = Res.drawable.delete_24dp,
            destructive = true,
        )
    }
}

/**
 * Jak koncept vyzní. U problému chybovou barvou (je to varování, které jde přejít), jinak
 * klidně. Neznámý tón (model nejistý, chyba) se neukazuje vůbec — radši mlčet než hádat.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToneLine(tone: ToneState) {
    val verdict = (tone as? ToneState.Known)?.verdict
    if (tone == ToneState.Unknown) return
    val issue = (verdict as? ToneVerdict.Issue)?.issue
    val color = if (issue != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tone == ToneState.Checking) {
            LoadingIndicator(Modifier.size(24.dp))
        } else {
            Icon(
                painter = painterResource(if (issue != null) Res.drawable.info_24dp else Res.drawable.mood_24dp),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            stringResource(
                when (issue) {
                    null -> if (tone == ToneState.Checking) Res.string.tone_checking else Res.string.tone_fine
                    ToneIssue.Irritated -> Res.string.tone_irritated
                    ToneIssue.Rude -> Res.string.tone_rude
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
    }
}

private val RewriteStyle.label
    get() = when (this) {
        RewriteStyle.Shorter -> Res.string.rewrite_shorter
        RewriteStyle.Polite -> Res.string.rewrite_polite
        RewriteStyle.Fix -> Res.string.rewrite_fix
        RewriteStyle.Emoji -> Res.string.rewrite_server_emoji
    }
