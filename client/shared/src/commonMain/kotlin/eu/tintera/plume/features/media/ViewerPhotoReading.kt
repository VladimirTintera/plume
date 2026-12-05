package eu.tintera.plume.features.media

import eu.tintera.plume.core.ai.imageDescriptionPrompt
import eu.tintera.plume.core.ai.variantsFor
import eu.tintera.plume.core.ai.variantFor
import eu.tintera.plume.core.ai.AiTask
import eu.tintera.plume.core.ocr.TextRecognizer
import eu.tintera.plume.core.ui.TextClipboard
import co.touchlab.kermit.Logger
import eu.tintera.ai.core.OnDeviceAi
import eu.tintera.ai.core.OnDeviceAiException
import eu.tintera.plume.core.ai.emptyOutputMessage
import eu.tintera.ai.core.isReportable
import eu.tintera.plume.core.ai.userMessage
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.platformLanguageCode
import eu.tintera.plume.core.telegram.userMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_describe_failed
import eu.tintera.plume.resources.media_text_copied
import eu.tintera.plume.resources.media_text_failed
import eu.tintera.plume.resources.media_text_none
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * Čtení fotky v prohlížeči: text z fotky (rozpoznání, výběr řádků, kopírování) a popis fotky
 * modelem v telefonu. Oba panely leží na témže místě, takže nový zavře ten druhý.
 *
 * Část [MediaViewerViewModel] — ten na ni deleguje.
 */
internal class ViewerPhotoReading(
    private val chatId: Long,
    /** Fotky jsou ze zpráv (ne profilovky, příběh ani médium ankety či článku) — jen ty mají id zprávy. */
    private val fromMessages: Boolean,
    private val state: MutableStateFlow<MediaViewerState>,
    private val scope: CoroutineScope,
    private val downloads: ViewerDownloads,
    private val textRecognizer: TextRecognizer?,
    private val clipboard: TextClipboard?,
    private val onDeviceAi: OnDeviceAi?,
    private val settings: AppSettings?,
    private val photoDescriptions: PhotoDescriptions?,
    private val logger: Logger,
) {
    /** Běžící popis fotky ([describePhoto]); zavření panelu nebo odlistování ho zruší. */
    private var describeJob: Job? = null

    /**
     * Text z fotky [messageId]: rozpozná ho v ostré verzi a zvýrazní na fotce
     * ([MediaViewerState.recognizedText]). Druhé ťuknutí zvýraznění schová.
     *
     * Ostrá verze proto, že ve zmenšenině z bubliny drobné písmo nepřečte ani model. Stahování
     * točí na místě tlačítka jako u uložení ([MediaTask.Text]).
     */
    fun recognizeText(messageId: Long) {
        val recognizer = textRecognizer ?: return
        if (state.value.recognizedText?.messageId == messageId) {
            closeRecognizedText()
            return
        }
        scope.launch {
            val file = downloads.prepare(messageId, MediaTask.Text, failure = Res.string.media_text_failed) ?: return@launch
            val text = recognizer.recognize(file.path)
            when {
                text == null -> finish(messageId, Res.string.media_text_failed)
                text.isEmpty -> finish(messageId, Res.string.media_text_none)
                else -> {
                    finish(messageId, null)
                    // Oba panely leží na témže místě dole; nový nahradí starý.
                    closePhotoDescription()
                    state.update { it.copy(recognizedText = PhotoText(messageId, text)) }
                }
            }
        }
    }

    fun closeRecognizedText() {
        state.update { it.copy(recognizedText = null) }
    }

    /** Vybere řádek [index] rozpoznaného textu, nebo výběr zruší, když už vybraný byl. */
    fun toggleTextLine(index: Int) {
        state.update { current ->
            val photoText = current.recognizedText ?: return@update current
            val selected = if (index in photoText.selected) photoText.selected - index else photoText.selected + index
            current.copy(recognizedText = photoText.copy(selected = selected))
        }
    }

    fun clearTextSelection() {
        state.update { current -> current.copy(recognizedText = current.recognizedText?.copy(selected = emptySet())) }
    }

    /** Vybrané řádky, nebo celý rozpoznaný text, do schránky; potvrzení snackbarem, kde ho nedá systém. */
    fun copyRecognizedText() {
        val text = state.value.recognizedText?.shownText ?: return
        val clipboard = clipboard ?: return
        scope.launch { clipboard.copy(text) }
        if (!clipboard.confirmsCopy) state.update { it.copy(notice = UiText(Res.string.media_text_copied)) }
    }

    /**
     * Nabízet popis fotky? Jen se zapnutou AI v zařízení a modelem, který obraz bere (dnes Gemma 4,
     * `OnDeviceAi.canDescribeImage`). Sleduje se, protože model se může dostahovat, zatímco je
     * prohlížeč otevřený.
     */
    fun watchPhotoDescription() {
        val ai = onDeviceAi ?: return
        val settings = settings ?: return
        scope.launch {
            combine(settings.onDeviceAiEnabled, ai.variantsFor(AiTask.PhotoDescription, settings)) { enabled, variant ->
                enabled && runCatching { ai.canDescribeImage(variant) }.getOrDefault(false)
            }.collect { can -> state.update { it.copy(canDescribePhoto = can) } }
        }
    }

    /**
     * Popis fotky [messageId] modelem v telefonu ([MediaViewerState.photoDescription]) — pro
     * toho, kdo fotku nevidí, nebo kdo chce vědět, co na ní je. Druhé ťuknutí panel zavře.
     *
     * Ostrá verze jako u textu z fotky; stahování točí na místě ⋮ ([MediaTask.Describe]), psaní
     * modelu už ukazuje panel. Fotka telefon neopouští.
     */
    fun describePhoto(messageId: Long) {
        val ai = onDeviceAi ?: return
        val settings = settings ?: return
        if (state.value.photoDescription?.messageId == messageId) {
            closePhotoDescription()
            return
        }
        describeJob?.cancel()
        // Fotka zprávy, ne profilovka, příběh ani médium ankety či článku — jen ta má id zprávy.
        val ofMessage = fromMessages
        // Jednou popsaná fotka se ukáže hned: model by psal tentýž popis znovu a pálil baterii.
        photoDescriptions?.takeIf { ofMessage }?.get(chatId, messageId)?.let { stored ->
            closeRecognizedText()
            state.update { it.copy(photoDescription = PhotoDescription(messageId, text = stored, done = true)) }
            return
        }
        describeJob = scope.launch {
            val file = downloads.prepare(messageId, MediaTask.Describe, failure = Res.string.media_describe_failed) ?: return@launch
            finish(messageId, null)
            closeRecognizedText()
            state.update { it.copy(photoDescription = PhotoDescription(messageId)) }
            try {
                var text = ""
                ai.describeImage(ai.variantFor(AiTask.PhotoDescription, settings), file.path, imageDescriptionPrompt(platformLanguageCode)).collect { generated ->
                    text = generated.text
                    updateDescription(messageId) { it.copy(text = text) }
                }
                updateDescription(messageId) {
                    if (text.isBlank()) it.copy(error = emptyOutputMessage) else it.copy(text = text.trim(), done = true)
                }
                if (text.isNotBlank() && ofMessage) photoDescriptions?.set(chatId, messageId, text.trim())
            } catch (e: OnDeviceAiException) {
                if (e.isReportable) logger.e(e) { "Popis fotky se nepovedl" } else logger.w(e) { "Popis fotky se nepovedl" }
                updateDescription(messageId) { it.copy(error = e.userMessage()) }
            }
        }
    }

    private inline fun updateDescription(messageId: Long, crossinline change: (PhotoDescription) -> PhotoDescription) {
        state.update { current ->
            val description = current.photoDescription?.takeIf { it.messageId == messageId } ?: return@update current
            current.copy(photoDescription = change(description))
        }
    }

    fun closePhotoDescription() {
        describeJob?.cancel()
        describeJob = null
        // Zrušené stahování po sobě tlačítko uklidí samo (`ViewerDownloads.prepare`).
        state.update { it.copy(photoDescription = null) }
    }

    /** Hotový popis do schránky; potvrzení snackbarem, kde ho nedá systém. */
    fun copyPhotoDescription() {
        val text = state.value.photoDescription?.takeIf { it.done }?.text ?: return
        val clipboard = clipboard ?: return
        scope.launch { clipboard.copy(text) }
        if (!clipboard.confirmsCopy) state.update { it.copy(notice = UiText(Res.string.media_text_copied)) }
    }

    private fun finish(messageId: Long, notice: StringResource?) = downloads.finish(messageId, notice?.let { UiText(it) })
}
