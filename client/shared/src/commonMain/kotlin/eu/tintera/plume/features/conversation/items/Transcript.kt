package eu.tintera.plume.features.conversation.items

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ai.LiteRtModel
import eu.tintera.plume.core.telegram.OnDeviceFix
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.TranscribeOffer
import eu.tintera.plume.core.ui.asUpcomingTime
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.auto_awesome_24dp
import eu.tintera.plume.resources.transcript_fix
import eu.tintera.plume.resources.transcript_fixed_label
import eu.tintera.plume.resources.keyboard_arrow_up_24dp
import eu.tintera.plume.resources.speech_to_text_24dp
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.transcript_device_too_long
import eu.tintera.plume.resources.transcript_download_gemma
import eu.tintera.plume.resources.transcript_download_language
import eu.tintera.plume.resources.transcript_download_language_action
import eu.tintera.plume.resources.transcript_enable_ai
import eu.tintera.plume.resources.transcript_failed
import eu.tintera.plume.resources.transcript_hide
import eu.tintera.plume.resources.transcript_models_and
import eu.tintera.plume.resources.transcript_language_downloading
import eu.tintera.plume.resources.transcript_pending
import eu.tintera.plume.resources.transcript_premium_required
import eu.tintera.plume.resources.transcript_show
import eu.tintera.plume.resources.transcript_switch_gemma
import eu.tintera.plume.resources.transcript_too_long
import eu.tintera.plume.resources.transcript_trial_too_long
import eu.tintera.plume.resources.transcript_used_up
import eu.tintera.plume.resources.transcript_used_up_until
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Přepis hlasovky nebo kolečka u jedné zprávy: jestli je pod záznamem vidět, a co udělá ťuknutí
 * na tlačítko.
 *
 * Výsledek nese zpráva ([transcript]), viditelnost jen obrazovka. Přepis, který už ve zprávě je
 * (přepsal ho kdokoli dřív), je vidět hned — ťuknutím se schová.
 */
internal class TranscriptState(
    val transcript: SpeechTranscript?,
    val offer: TranscribeOffer,
    private val shownState: MutableState<Boolean>,
    private val onTranscribe: () -> Unit,
    /** Stáhnout jazyk pro rozpoznávač ([OnDeviceFix.DownloadSpeechLanguage]). */
    val onDownloadLanguage: () -> Unit = {},
    /** Oprava hotového přepisu modelem Telegramu. */
    val fix: TranscriptFix = TranscriptFix(),
) {
    val shown: Boolean get() = shownState.value

    /** Tlačítko má smysl, jen když je co ukázat, nebo když jde přepis aspoň vysvětlit. */
    val hasButton: Boolean get() = transcript != null || offer != TranscribeOffer.Hidden

    val pending: Boolean get() = transcript is SpeechTranscript.Pending

    fun toggle() {
        if (shownState.value) {
            shownState.value = false
            return
        }
        shownState.value = true
        // Přepis se pouští jen tam, kde ještě není; nepovedený jde zkusit znovu, moc dlouhý ne.
        // Nedostupný taky: bublina radí, co v telefonu zapnout, a ťuknutí po zapnutí to ověří
        // a rovnou přepíše (`ConversationPlayback.transcribe`).
        val retry = transcript == null || (transcript is SpeechTranscript.Failed && transcript.canRetry)
        val starts = offer == TranscribeOffer.Available || offer == TranscribeOffer.OnDevice || offer is TranscribeOffer.Unavailable
        if (retry && starts) onTranscribe()
    }
}

@Composable
internal fun rememberTranscriptState(
    key: Long,
    transcript: SpeechTranscript?,
    offer: TranscribeOffer,
    onTranscribe: () -> Unit,
    onDownloadLanguage: () -> Unit = {},
    fix: TranscriptFix = TranscriptFix(),
): TranscriptState {
    val shown = rememberSaveable(key) { mutableStateOf(transcript != null) }
    return TranscriptState(transcript, offer, shown, onTranscribe, onDownloadLanguage, fix)
}

/**
 * Oprava hotového přepisu modelem Telegramu (`fixRecognizedTextWithAi`): [available] = jde to
 * tady (ne v tajném chatu, ne v kopii v nabídce), [running] = oprava běží.
 */
@Immutable
internal data class TranscriptFix(
    val available: Boolean = false,
    val running: Boolean = false,
    val onFix: () -> Unit = {},
)

/**
 * Malé tonální tlačítko vedle záznamu: přepsat, během přepisu kolečko, s ukázaným přepisem šipka
 * nahoru (schová ho). [container] / [content] dodává bublina — v odchozí `primary` bublině by
 * výchozí tonální barva splynula.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TranscribeButton(
    state: TranscriptState,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    FilledTonalIconButton(
        onClick = state::toggle,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = container, contentColor = content),
        modifier = modifier.size(TRANSCRIBE_BUTTON_SIZE),
        shapes = IconButtonDefaults.shapes(),
    ) {
        when {
            state.shown && state.pending -> CircularWavyProgressIndicator(color = content, modifier = Modifier.size(20.dp))
            state.shown -> Icon(
                painterResource(Res.drawable.keyboard_arrow_up_24dp),
                contentDescription = stringResource(Res.string.transcript_hide),
            )
            else -> Icon(
                painterResource(Res.drawable.speech_to_text_24dp),
                contentDescription = stringResource(Res.string.transcript_show),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Text přepisu, nebo věta, proč přepis není. Stavové věty jsou ztlumené, aby se nečetly jako
 * slova toho, kdo mluvil.
 */
@Composable
internal fun TranscriptText(state: TranscriptState, color: Color, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = state.shown,
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = modifier,
    ) {
        TranscriptBody(state, color)
    }
}

/** Obsah [TranscriptText] bez animace — kolečko ho kreslí v kartě, která se animuje celá. */
@Composable
internal fun TranscriptBody(state: TranscriptState, color: Color, modifier: Modifier = Modifier) {
    val muted = color.copy(alpha = 0.7f)
    val (text, textColor) = when (val transcript = state.transcript) {
        is SpeechTranscript.Done -> transcript.text to color
        is SpeechTranscript.Pending ->
            transcript.partial.ifBlank { stringResource(Res.string.transcript_pending) } to
                if (transcript.partial.isBlank()) muted else color
        is SpeechTranscript.Failed -> stringResource(
            when (transcript.reason) {
                SpeechTranscript.Failed.Reason.TooLong -> Res.string.transcript_too_long
                SpeechTranscript.Failed.Reason.PremiumRequired -> Res.string.transcript_premium_required
                SpeechTranscript.Failed.Reason.Other -> Res.string.transcript_failed
            },
        ) to muted
        null -> when (val offer = state.offer) {
            is TranscribeOffer.TooLong ->
                stringResource(Res.string.transcript_trial_too_long, formatDuration(offer.maxSeconds))
            is TranscribeOffer.UsedUp -> if (offer.resetsAt > 0) {
                stringResource(Res.string.transcript_used_up_until, offer.resetsAt.asUpcomingTime())
            } else {
                stringResource(Res.string.transcript_used_up)
            }
            is TranscribeOffer.TooLongOnDevice ->
                stringResource(Res.string.transcript_device_too_long, formatDuration(offer.maxSeconds))
            is TranscribeOffer.Unavailable -> when (offer.fix) {
                OnDeviceFix.DownloadSpeechLanguage -> stringResource(Res.string.transcript_download_language)
                OnDeviceFix.SpeechLanguageDownloading -> stringResource(Res.string.transcript_language_downloading)
                OnDeviceFix.EnableAi -> transcribingModelsHint(Res.plurals.transcript_enable_ai)
                OnDeviceFix.SwitchToGemma -> transcribingModelsHint(Res.plurals.transcript_switch_gemma)
                OnDeviceFix.DownloadGemma -> transcribingModelsHint(Res.plurals.transcript_download_gemma)
                null -> stringResource(Res.string.transcript_premium_required)
            }
            // Přepis odešel a čeká se na první úpravu zprávy.
            TranscribeOffer.Available, TranscribeOffer.OnDevice, TranscribeOffer.Hidden -> stringResource(Res.string.transcript_pending)
        } to muted
    }
    val offer = state.offer
    val done = state.transcript as? SpeechTranscript.Done
    if (state.transcript == null && offer is TranscribeOffer.Unavailable && offer.fix == OnDeviceFix.DownloadSpeechLanguage) {
        // Rada „stáhni jazyk" má tlačítko přímo pod sebou: stahuje systém, do nastavení se nechodí.
        Column(modifier) {
            Text(text = text, color = textColor, style = MaterialTheme.typography.bodyMedium)
            TextButton(
                onClick = state.onDownloadLanguage,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = color),
                contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
            ) {
                Icon(painterResource(Res.drawable.download_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.transcript_download_language_action))
            }
        }
    } else if (done != null && (done.fixedByAi || state.fix.available)) {
        Column(modifier) {
            Text(text = text, color = textColor, style = MaterialTheme.typography.bodyMedium)
            TranscriptFixRow(done, state.fix, color)
        }
    } else {
        Text(text = text, color = textColor, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
    }
}

/**
 * Pod hotovým přepisem: „Opravit" (model Telegramu doplní interpunkci a opraví chyby
 * rozpoznání), během opravy indikátor, po ní ztlumený štítek, že text upravila AI — přepis
 * pak už není doslova to, co rozpoznávač slyšel, a čtenář to má vědět.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TranscriptFixRow(done: SpeechTranscript.Done, fix: TranscriptFix, color: Color) {
    if (done.fixedByAi) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Icon(
                painterResource(Res.drawable.auto_awesome_24dp),
                contentDescription = null,
                tint = color.copy(alpha = 0.7f),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(Res.string.transcript_fixed_label),
                color = color.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        return
    }
    TextButton(
        onClick = fix.onFix,
        enabled = !fix.running,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.textButtonColors(contentColor = color, disabledContentColor = color.copy(alpha = 0.7f)),
        contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
    ) {
        if (fix.running) {
            LoadingIndicator(color = color, modifier = Modifier.size(ButtonDefaults.IconSize))
        } else {
            Icon(painterResource(Res.drawable.auto_awesome_24dp), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.transcript_fix))
    }
}

private val TRANSCRIBE_BUTTON_SIZE = 32.dp


/**
 * Rada, kterým modelem jde hlasovku přepsat v zařízení, s výčtem modelů ze zvukovým vstupem
 * ([LiteRtModel.multimodal]) — přibude-li model, rada ho vyjmenuje sama. Dřív rada mluvila
 * o „telefonu" a o Gemini Nano, což na desktopu nedávalo smysl a neříkalo, CO zapnout.
 */
@Composable
private fun transcribingModelsHint(hint: PluralStringResource): String {
    val names = LiteRtModel.entries.filter { it.multimodal }.map { it.displayName }
    val list = if (names.size < 2) {
        names.joinToString()
    } else {
        stringResource(Res.string.transcript_models_and, names.dropLast(1).joinToString(", "), names.last())
    }
    return pluralStringResource(hint, names.size, list)
}
