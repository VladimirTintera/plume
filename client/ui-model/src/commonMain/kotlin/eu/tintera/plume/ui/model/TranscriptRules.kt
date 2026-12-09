package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SpeechTranscript

/**
 * Přepis hlasovky nebo kolečka, jak ho nese zpráva (od serveru); `null` u jiných zpráv a bez
 * přepisu. Telefon, televize i hodinky — dřív si `when` nad oběma druhy záznamu psal každý sám.
 */
fun ChatMessage.speechTranscript(): SpeechTranscript? = when (val media = media) {
    is MessageMedia.VoiceNote -> media.transcript
    is MessageMedia.VideoNote -> media.transcript
    else -> null
}

/** Délka záznamu, který jde přepsat (hlasovka, kolečko); `null` u jiných zpráv. */
fun ChatMessage.speechDurationSeconds(): Int? = when (val media = media) {
    is MessageMedia.VoiceNote -> media.durationSeconds
    is MessageMedia.VideoNote -> media.durationSeconds
    else -> null
}

/**
 * Hotový přepis hlasovky nebo kolečka: od serveru ve zprávě, jinak přepsaný v zařízení ([local] —
 * ten zpráva nenese). `null`, dokud hotový není, prázdný, a u jiné zprávy.
 */
fun ChatMessage.doneTranscript(local: SpeechTranscript? = null): String? {
    if (media !is MessageMedia.VoiceNote && media !is MessageMedia.VideoNote) return null
    val done = (speechTranscript() as? SpeechTranscript.Done) ?: (local as? SpeechTranscript.Done)
    return done?.text?.takeIf { it.isNotBlank() }
}
