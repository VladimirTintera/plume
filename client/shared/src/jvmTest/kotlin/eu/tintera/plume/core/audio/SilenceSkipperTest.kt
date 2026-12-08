package eu.tintera.plume.core.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Přeskakování ticha nad PCM přehrávače (48 kHz, stereo, 16 bitů): pauza delší než 150 ms se
 * zkrátí na 2 × 20 ms, kratší zůstane celá, a kde se krátilo, ví přehrávač kvůli pozici.
 */
class SilenceSkipperTest {

    private val rate = FfmpegAudioDecoder.OUTPUT_RATE
    private val frameBytes = FfmpegAudioDecoder.OUTPUT_FRAME_BYTES

    @Test
    fun kratkaPauzaZustaneCela() {
        val input = tone(50) + silence(100) + tone(50)
        val out = SilenceSkipper().run { process(input).also { assertEquals(emptyList(), it.skips) }.bytes + finish().bytes }
        assertContentEquals(input, out)
    }

    @Test
    fun dlouhaPauzaSeZkratiNaDvakratDvacetMs() {
        val input = tone(50) + silence(1000) + tone(50)
        val processed = SilenceSkipper().process(input)
        val dropped = frames(1000) - 2 * frames(20)
        assertEquals(listOf(SilenceSkipper.Skip(atFrame = frames(50) + frames(20), droppedFrames = dropped)), processed.skips)
        assertEquals(input.size - dropped * frameBytes, processed.bytes.size)
        // Zvuk na obou stranách pauzy zůstal beze změny.
        assertContentEquals(tone(50), processed.bytes.copyOfRange(0, tone(50).size))
        assertContentEquals(tone(50), processed.bytes.copyOfRange(processed.bytes.size - tone(50).size, processed.bytes.size))
    }

    @Test
    fun deleniNaKouskyNicNemeni() {
        val input = tone(30) + silence(400) + tone(30) + silence(120) + tone(30) + silence(700) + tone(30)
        val whole = SilenceSkipper().process(input)
        val skipper = SilenceSkipper()
        val parts = mutableListOf<ByteArray>()
        var dropped = 0
        // Kousky nesoudělné s délkou vzorku i s hranicemi pauz, jako z dekodéru.
        input.toList().chunked(4 * 1153).forEach { piece ->
            val processed = skipper.process(piece.toByteArray())
            parts += processed.bytes
            dropped += processed.skips.sumOf { it.droppedFrames }
        }
        parts += skipper.finish().bytes
        assertContentEquals(whole.bytes, parts.reduce { all, next -> all + next })
        assertEquals(whole.skips.sumOf { it.droppedFrames }, dropped)
        assertEquals(2, whole.skips.size, "krátká pauza 120 ms se nekrátí")
    }

    @Test
    fun tichoNaKonciVydaFinish() {
        val skipper = SilenceSkipper()
        val processed = skipper.process(tone(50) + silence(500))
        // Konec pauzy se drží, dokud se neví, že pauza skončila.
        assertEquals(frames(50) + frames(20), processed.bytes.size / frameBytes)
        val end = skipper.finish()
        assertEquals(listOf(SilenceSkipper.Skip(atFrame = 0, droppedFrames = frames(500) - 2 * frames(20))), end.skips)
        assertEquals(frames(20), end.bytes.size / frameBytes)
    }

    @Test
    fun tichyHlasNeniTicho() {
        // Sinus s amplitudou těsně nad prahem prochází nulou, ale tichých vzorků v kuse má málo.
        val quiet = tone(500, amplitude = 1200, sine = true)
        val processed = SilenceSkipper().process(quiet)
        assertTrue(processed.skips.isEmpty())
        assertContentEquals(quiet, processed.bytes)
    }

    private fun frames(ms: Int) = rate * ms / 1000

    private fun silence(ms: Int) = ByteArray(frames(ms) * frameBytes)

    /**
     * Zvuk: obdélník (bez vzorků u nuly, ať jsou hranice pauz přesně tam, kde je test čeká),
     * nebo sinus, který nulou prochází jako skutečný hlas.
     */
    private fun tone(ms: Int, amplitude: Int = 8000, sine: Boolean = false): ByteArray {
        val bytes = ByteArray(frames(ms) * frameBytes)
        for (i in 0 until frames(ms)) {
            val sample = if (sine) {
                (amplitude * sin(2 * PI * 440 * i / rate)).toInt()
            } else {
                if ((i / 55) % 2 == 0) amplitude else -amplitude
            }
            for (channel in 0 until 2) {
                bytes[i * frameBytes + channel * 2] = sample.toByte()
                bytes[i * frameBytes + channel * 2 + 1] = (sample shr 8).toByte()
            }
        }
        return bytes
    }
}
