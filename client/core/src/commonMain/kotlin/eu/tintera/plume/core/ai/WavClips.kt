package eu.tintera.plume.core.ai

/**
 * Zvuk pro model v zařízení (Gemma): WAV, [SAMPLE_RATE] Hz, mono, 16 bitů, po kusech nejvýš
 * [MAX_CLIP_SECONDS] — tak ho modelu dává Google AI Edge Gallery (`SAMPLE_RATE = 16000`,
 * `MAX_AUDIO_CLIP_DURATION_SEC = 30`). Jednou pro Android (`AudioClips`) i desktop
 * (`DesktopAudioClips`); platforma jen dekóduje zvuk na PCM 16 kHz mono.
 */
object WavClips {
    const val SAMPLE_RATE = 16_000
    const val MAX_CLIP_SECONDS = 30

    /** Kusy WAV z PCM 16 kHz mono ([samples]); prázdné, když zvuk není. */
    fun of(samples: ShortArray): List<ByteArray> {
        val clip = SAMPLE_RATE * MAX_CLIP_SECONDS
        return (samples.indices step clip).map { from -> wav(samples.copyOfRange(from, minOf(from + clip, samples.size))) }
    }

    /** Hlavička WAV (PCM, [SAMPLE_RATE] Hz, mono, 16 bitů, little-endian) a data. */
    fun wav(samples: ShortArray): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteArray(HEADER + dataSize)
        var at = 0
        fun ascii(text: String) = text.forEach { out[at++] = it.code.toByte() }
        fun int(value: Int) = repeat(4) { out[at++] = (value shr (8 * it)).toByte() }
        fun short(value: Int) = repeat(2) { out[at++] = (value shr (8 * it)).toByte() }
        ascii("RIFF"); int(HEADER - 8 + dataSize); ascii("WAVE")
        ascii("fmt "); int(16); short(1); short(1); int(SAMPLE_RATE); int(SAMPLE_RATE * 2); short(2); short(16)
        ascii("data"); int(dataSize)
        samples.forEach { short(it.toInt()) }
        return out
    }

    private const val HEADER = 44
}

/** Rostoucí pole vzorků bez krabičkování `Short` — dekodéry zvuku na Androidu i desktopu. */
class ShortSamples(initial: Int = WavClips.SAMPLE_RATE * 8) {
    private var data = ShortArray(initial)
    private var size = 0

    fun add(value: Short) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = value
    }

    fun toArray(): ShortArray = data.copyOf(size)
}
