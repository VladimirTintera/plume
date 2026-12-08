package eu.tintera.plume.core.ai

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Zvuk pro Gemmu na Androidu: dekódování na PCM 16 kHz mono; WAV a kusy po 30 s skládá společný
 * [WavClips] (z `core`, totéž co desktop).
 *
 * - **Dekóduje systém** (`MediaExtractor` + `MediaCodec`): hlasovka je OGG/Opus, kolečko MP4 s AAC.
 *   Ogg/Opus `MediaExtractor` čte od Androidu 10; na starším selže a přepis se nenabídne
 *   (Gemma tam stejně neběží, chce Android 12).
 * - **Převzorkování lineární interpolací** na 16 kHz a smíchání kanálů průměrem. Na řeč to stačí;
 *   kvalitní filtr by stál víc kódu, než kolik přepisu přidá.
 *
 * V `:client:core` (ne ve `shared`) kvůli hodinkám: systémový přepis ([pcm16k]) používají i ony.
 */
object AudioClips {
    const val SAMPLE_RATE = WavClips.SAMPLE_RATE

    /** Celý zvuk jako PCM 16 kHz mono 16 bitů — pro systémové rozpoznávání řeči (`SystemSpeechToText`). */
    fun pcm16k(path: String): ShortArray = resample(decodeMono(path), SAMPLE_RATE)

    /** Kusy WAV připravené pro `Content.AudioBytes`; prázdné, když v souboru zvuk není. */
    fun wavClips(path: String): List<ByteArray> = WavClips.of(pcm16k(path))

    /** Mono PCM a jeho vzorkovací frekvence. */
    private fun decodeMono(path: String): Pair<ShortArray, Int> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track in $path")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return drain(extractor, codec, format)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private fun drain(extractor: MediaExtractor, codec: MediaCodec, input: MediaFormat): Pair<ShortArray, Int> {
        var sampleRate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var float = false
        val out = ShortSamples()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        while (true) {
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val buffer = codec.getInputBuffer(index)!!
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> codec.outputFormat.let { format ->
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                index >= 0 -> {
                    val buffer = codec.getOutputBuffer(index)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    appendMono(buffer, channels, float, out)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        return out.toArray() to sampleRate
    }

    private fun appendMono(buffer: ByteBuffer, channels: Int, float: Boolean, out: ShortSamples) {
        val frameCount = buffer.remaining() / (channels * if (float) 4 else 2)
        repeat(frameCount) {
            var sum = 0f
            repeat(channels) { sum += if (float) buffer.getFloat() * Short.MAX_VALUE else buffer.getShort().toFloat() }
            out.add((sum / channels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
    }

    private fun resample(input: Pair<ShortArray, Int>, target: Int): ShortArray {
        val (samples, rate) = input
        if (rate == target || samples.isEmpty()) return samples
        val length = (samples.size.toLong() * target / rate).toInt()
        val step = rate.toDouble() / target
        return ShortArray(length) { i ->
            val position = i * step
            val left = position.toInt().coerceAtMost(samples.lastIndex)
            val right = (left + 1).coerceAtMost(samples.lastIndex)
            val fraction = position - left
            (samples[left] * (1 - fraction) + samples[right] * fraction).toInt().toShort()
        }
    }

    private const val TIMEOUT_US = 10_000L
}
