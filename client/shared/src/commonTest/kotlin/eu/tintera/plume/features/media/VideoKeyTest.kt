package eu.tintera.plume.features.media

import androidx.compose.ui.input.key.Key
import eu.tintera.plume.video.VideoKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Klávesy videa v prohlížeči jako na YouTube: šipky, J/L, číslice a rychlost (co udělají, testuje `VideoKeyMapTest`). */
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

    /** Šipky patří videu jen tam, kde by tahem nelistovaly; jinak je nechá prohlížeči. */
    @Test
    fun sipkyPosouvajiJenKdeNelistuji() {
        assertEquals(VideoKey.Left(), key(Key.DirectionLeft, arrows = true))
        assertEquals(VideoKey.Right(), key(Key.DirectionRight, arrows = true))
        assertNull(key(Key.DirectionLeft))
        assertNull(key(Key.DirectionLeft, alt = true, arrows = true))
    }

    @Test
    fun jALSkaceODesetVterin() {
        assertEquals(VideoKey.J, key(Key.J, 'j'))
        assertEquals(VideoKey.L, key(Key.L, 'l'))
        assertNull(key(Key.L, 'L', shift = true))
        assertNull(key(Key.J, ctrl = true))
    }

    /** Číslice skáčou na desetiny délky; podle znaku, a když chybí, podle klávesy. */
    @Test
    fun cisliceSkaceNaDesetiny() {
        assertEquals(VideoKey.Digit(0), key(Key.Zero, '0'))
        assertEquals(VideoKey.Digit(5), key(Key.Five, '5'))
        assertEquals(VideoKey.Digit(9), key(Key.NumPad9))
        // Česká klávesnice: na klávese 1 je „+", číslice až se Shiftem.
        assertNull(key(Key.One, '+'))
        assertEquals(VideoKey.Digit(1), key(Key.One, '1', shift = true))
        // Ctrl+0 patří přiblížení.
        assertNull(key(Key.Zero, '0', ctrl = true))
    }

    /** Shift+N a Shift+P jako na YouTube, mediální klávesy i bez Shiftu; holé N a P nic. */
    @Test
    fun shiftNAPPrepinajiVidea() {
        assertEquals(VideoKey.Next, key(Key.N, 'N', shift = true))
        assertEquals(VideoKey.Previous, key(Key.P, 'P', shift = true))
        assertEquals(VideoKey.Next, key(Key.MediaNext))
        assertEquals(VideoKey.Previous, key(Key.MediaPrevious))
        assertNull(key(Key.N, 'n'))
        assertNull(key(Key.P, 'p'))
        assertNull(key(Key.N, ctrl = true, shift = true))
    }

    @Test
    fun menseAVetsiMeniRychlost() {
        assertEquals(VideoKey.Slower, key(Key.Comma, '<', shift = true))
        assertEquals(VideoKey.Faster, key(Key.Period, '>', shift = true))
    }
}
