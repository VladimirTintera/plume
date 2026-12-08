package eu.tintera.plume.video

import eu.tintera.plume.core.video.MIN_RESUME_AUDIO_DURATION_MS
import eu.tintera.plume.core.video.withPosition
import kotlin.time.Clock

/**
 * Zapíše pozici v dlouhé zvukové nahrávce (podcast, přednáška, audiokniha), nebo ji zapomene
 * (začátek, konec, nahrávka kratší než [MIN_RESUME_AUDIO_DURATION_MS]) — telefon (`VoicePlayer`)
 * i televize (`TvAudioPlayer`). Seznam je společný s videem, klíč je trvalé id souboru, takže
 * pozice z telefonu platí i na televizi. Odkud pak pokračovat, říká `audioStart` z `core`.
 * Televize si dřív pozici zvuku nepamatovala vůbec.
 */
fun VideoPositionList.recordAudio(key: String, positionMs: Long, durationMs: Long) {
    val now = Clock.System.now().toEpochMilliseconds()
    update { it.withPosition(key, positionMs, durationMs, MIN_RESUME_AUDIO_DURATION_MS, source = null, at = now) }
}
