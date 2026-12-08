package eu.tintera.plume.core.ai

import kotlin.test.Test
import kotlin.test.assertEquals

/** WAV a dělení na kusy pro model (`WavClips`) — Android i desktop. */
class WavClipsTest {

    @Test
    fun hlavičkaWav() {
        val wav = WavClips.wav(shortArrayOf(1, -2))
        assertEquals(48, wav.size)
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
        assertEquals(40, wav[4].toInt() and 0xff) // 36 + 4 bajty dat
        assertEquals(0x80, wav[24].toInt() and 0xff) // 16 000 = 0x3E80, little-endian
        assertEquals(0x3e, wav[25].toInt() and 0xff)
        assertEquals(1, wav[44].toInt())
        assertEquals(-2, wav[46].toInt() and 0xff or (wav[47].toInt() shl 8))
    }

    @Test
    fun kusyPoTřicetiVteřinách() {
        val clip = WavClips.SAMPLE_RATE * WavClips.MAX_CLIP_SECONDS
        val clips = WavClips.of(ShortArray(clip * 2 + 10))
        assertEquals(listOf(44 + clip * 2, 44 + clip * 2, 44 + 20), clips.map { it.size })
        assertEquals(emptyList(), WavClips.of(ShortArray(0)))
    }
}
