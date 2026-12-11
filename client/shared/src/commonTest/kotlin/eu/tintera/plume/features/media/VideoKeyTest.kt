package eu.tintera.plume.features.media

import androidx.compose.ui.input.key.Key
import eu.tintera.plume.core.audio.VoiceSpeed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Klávesy videa v prohlížeči jako na YouTube: šipky, J/L, číslice a rychlost. */
class VideoKeyTest {

    private fun key(
        key: Key,
        char: Char? = null,
        ctrl: Boolean = false,
        alt: Boolean = false,
        shift: Boolean = false,
        meta: Boolean = false,
        arrows: Boolean = false,
    ) = videoKey(key, char, ctrl, alt, shift, meta, arrows)

    /** Šipky posouvají jen tam, kde by tahem nelistovaly; jinak je nechá prohlížeči. */
    @Test
    fun sipkyPosouvajiJenKdeNelistuji() {
        assertEquals(VideoKey.Seek(-5_000), key(Key.DirectionLeft, arrows = true))
        assertEquals(VideoKey.Seek(5_000), key(Key.DirectionRight, arrows = true))
        assertNull(key(Key.DirectionLeft))
        assertNull(key(Key.DirectionLeft, alt = true, arrows = true))
    }

    @Test
    fun jALSkaceODesetVterin() {
        assertEquals(VideoKey.Seek(-10_000), key(Key.J, 'j'))
        assertEquals(VideoKey.Seek(10_000), key(Key.L, 'l'))
        assertNull(key(Key.L, 'L', shift = true))
        assertNull(key(Key.J, ctrl = true))
    }

    /** Číslice skáčou na desetiny délky; podle znaku, a když chybí, podle klávesy. */
    @Test
    fun cisliceSkaceNaDesetiny() {
        assertEquals(VideoKey.SeekTo(0f), key(Key.Zero, '0'))
        assertEquals(VideoKey.SeekTo(0.5f), key(Key.Five, '5'))
        assertEquals(VideoKey.SeekTo(0.9f), key(Key.NumPad9))
        // Česká klávesnice: na klávese 1 je „+", číslice až se Shiftem.
        assertNull(key(Key.One, '+'))
        assertEquals(VideoKey.SeekTo(0.1f), key(Key.One, '1', shift = true))
        // Ctrl+0 patří přiblížení.
        assertNull(key(Key.Zero, '0', ctrl = true))
    }

    /** Shift+N a Shift+P jako na YouTube, mediální klávesy i bez Shiftu; holé N a P nic. */
    @Test
    fun shiftNAPPrepinajiVidea() {
        assertEquals(VideoKey.Skip(next = true), key(Key.N, 'N', shift = true))
        assertEquals(VideoKey.Skip(next = false), key(Key.P, 'P', shift = true))
        assertEquals(VideoKey.Skip(next = true), key(Key.MediaNext))
        assertEquals(VideoKey.Skip(next = false), key(Key.MediaPrevious))
        assertNull(key(Key.N, 'n'))
        assertNull(key(Key.P, 'p'))
        assertNull(key(Key.N, ctrl = true, shift = true))
    }

    @Test
    fun menseAVetsiMeniRychlost() {
        assertEquals(VideoKey.Speed(faster = false), key(Key.Comma, '<', shift = true))
        assertEquals(VideoKey.Speed(faster = true), key(Key.Period, '>', shift = true))
    }

    @Test
    fun rychlostNaKrajiZustane() {
        assertEquals(VoiceSpeed.Fast, VoiceSpeed.Normal.step(faster = true))
        assertEquals(VoiceSpeed.Double, VoiceSpeed.Double.step(faster = true))
        assertEquals(VoiceSpeed.Normal, VoiceSpeed.Normal.step(faster = false))
    }

    @Test
    fun skokNaCastDelkyPocitaPosunOdPozice() {
        assertEquals(30_000, VideoCommand.Seek(0, toFraction = 0.5f).deltaFrom(positionMs = 20_000, durationMs = 100_000))
        assertEquals(-5_000, VideoCommand.Seek(-5_000).deltaFrom(positionMs = 20_000, durationMs = 100_000))
    }
}
