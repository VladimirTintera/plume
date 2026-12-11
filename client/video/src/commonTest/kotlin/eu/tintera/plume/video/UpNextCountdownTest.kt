package eu.tintera.plume.video

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpNextCountdownTest {

    @Test
    fun endedWithoutNextDoesNotStart() {
        val countdown = UpNextCountdown<String>()
        countdown.onEnded(null)
        assertFalse(countdown.running)
        assertNull(countdown.playNow())
    }

    @Test
    fun endedStartsFromZero() {
        val countdown = UpNextCountdown<String>()
        countdown.onEnded("b")
        countdown.elapsedMs = 2_500
        countdown.onEnded("c")
        assertTrue(countdown.running)
        assertEquals("c", countdown.next)
        assertEquals(0L, countdown.elapsedMs)
    }

    @Test
    fun cancelStops() {
        val countdown = UpNextCountdown<String>()
        countdown.onEnded("b")
        countdown.cancel()
        assertFalse(countdown.running)
        assertNull(countdown.playNow())
    }

    @Test
    fun playNowTakesTargetOnce() {
        val countdown = UpNextCountdown<String>()
        countdown.onEnded("b")
        assertEquals("b", countdown.playNow())
        assertFalse(countdown.running)
        assertNull(countdown.playNow())
    }

    @Test
    fun remainingSecondsCountDownToOne() {
        val countdown = UpNextCountdown<String>()
        countdown.onEnded("b")
        assertEquals(6, countdown.remainingSeconds)
        countdown.elapsedMs = 1
        assertEquals(6, countdown.remainingSeconds)
        countdown.elapsedMs = 1_000
        assertEquals(5, countdown.remainingSeconds)
        countdown.elapsedMs = UP_NEXT_MS
        assertEquals(1, countdown.remainingSeconds)
        assertEquals(1f, countdown.progress)
    }
}
