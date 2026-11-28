package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.audio.RecordedVoice
import eu.tintera.plume.core.audio.VoiceKey
import eu.tintera.plume.core.audio.decodeWaveform
import eu.tintera.plume.core.telegram.OutgoingVideoNote
import eu.tintera.plume.core.audio.resampleWaveform
import eu.tintera.plume.core.ui.UiText

/**
 * Hlasovka zastavená k poslechu před odesláním (zamčené nahrávání → ■).
 *
 * [voice] je `null`, dokud se nahrávka dokončuje: na iOS se po zastavení teprve kóduje do Opusu
 * a bez tohohle mezistavu by karta na tu chvíli ukázala textové pole — jako by nahrávka zmizela.
 *
 * [canContinue]: na hlasovku jde navázat dalším nahráváním (M4A ze staršího Androidu ne).
 *
 * [canTranscribe]: soubor jde přepsat serverem (`recognizeSpeechInFile`: Ogg/Opus do 1 MB, ne
 * v tajném chatu); jestli to účet smí (Premium, zkušební přepisy), rozhoduje obrazovka.
 * [transcript] je přepis, když o něj uživatel požádal.
 */
class VoicePreview(
    val voice: RecordedVoice?,
    val canContinue: Boolean = false,
    val canTranscribe: Boolean = false,
    val transcript: VoicePreviewTranscript? = null,
) {
    /** Sloupce waveformu pro pruh náhledu; počítá se jednou, ne při každém snímku přehrávání. */
    val bars: List<Float> = voice?.let { resampleWaveform(decodeWaveform(it.waveform), VOICE_PREVIEW_BARS) }.orEmpty()

    fun withTranscript(transcript: VoicePreviewTranscript?) = VoicePreview(voice, canContinue, canTranscribe, transcript)
}

/** Přepis náhledu hlasovky: rozpracovaný (text, jak přichází), hotový, nebo proč se nepovedl. */
sealed interface VoicePreviewTranscript {
    data class Pending(val partial: String) : VoicePreviewTranscript

    data class Done(val text: String) : VoicePreviewTranscript

    data class Failed(val message: UiText) : VoicePreviewTranscript
}

/**
 * Klíč, pod kterým [eu.tintera.plume.core.audio.VoicePlayer] hraje náhled. Zpráva to není,
 * takže id je záporné — skutečné id zprávy je vždycky kladné. **Po dohrání se od něj nesmí
 * řetězit další neposlechnutá** ([isVoicePreview]): „další po −1" by byla nejstarší hlasovka v chatu.
 */
internal fun voicePreviewKey(slot: AccountSlot, chatId: Long) = VoiceKey(slot, chatId, VOICE_PREVIEW_MESSAGE_ID)

internal val VoiceKey.isVoicePreview: Boolean get() = messageId == VOICE_PREVIEW_MESSAGE_ID

private const val VOICE_PREVIEW_MESSAGE_ID = -1L

internal const val VOICE_PREVIEW_BARS = 48

/**
 * Kolečko zastavené k přehrání před odesláním (zamčené nahrávání → ■).
 *
 * [note] je `null`, dokud se nahrávka dokončuje a připravuje: zmenšení na Androidu i ořez na iOS
 * trvá vteřiny a kruh by jinak na tu chvíli zmizel, jako by nahrávka propadla.
 *
 * [recorded] je táž nahrávka, jak ji vrátil nahrávač (délka v ms a úrovně hlasitosti) — na ni
 * navazuje „nahrávat dál". [note] přidává jen to, co se čte ze souboru; cesta je tatáž.
 */
class VideoNotePreview(
    val note: OutgoingVideoNote?,
    val recorded: RecordedVoice? = null,
    val canContinue: Boolean = false,
)
