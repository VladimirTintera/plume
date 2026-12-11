package eu.tintera.plume.video

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class UpNextCountdownTest {

    private fun TestScope.countdown(played: MutableList<String>) =
        UpNextCountdown<String>(backgroundScope, played::add, testScheduler.timeSource)

    @Test
    fun endedWithoutNextDoesNotStart() = runTest {
        val played = mutableListOf<String>()
        val countdown = countdown(played)
        countdown.onEnded(null)
        advanceTimeBy(UP_NEXT_MS * 2)
        assertFalse(countdown.state.value.running)
        assertNull(countdown.playNow())
        assertEquals(emptyList(), played)
    }

    @Test
    fun playsNextAfterCountdown() = runTest {
        val played = mutableListOf<String>()
        val countdown = countdown(played)
        countdown.onEnded("b")
        advanceTimeBy(UP_NEXT_MS - 100)
        assertTrue(countdown.state.value.running)
        assertEquals(emptyList(), played)
        advanceTimeBy(200)
        assertEquals(listOf("b"), played)
        assertFalse(countdown.state.value.running)
    }

    @Test
    fun endedAgainRestartsFromZero() = runTest {
        val played = mutableListOf<String>()
        val countdown = countdown(played)
        countdown.onEnded("b")
        advanceTimeBy(2_500)
        countdown.onEnded("c")
        runCurrent()
        assertEquals("c", countdown.state.value.next)
        assertEquals(0L, countdown.state.value.elapsedMs)
        advanceTimeBy(UP_NEXT_MS + 100)
        assertEquals(listOf("c"), played)
    }

    @Test
    fun cancelStopsAndKeepsElapsed() = runTest {
        val played = mutableListOf<String>()
        val countdown = countdown(played)
        countdown.onEnded("b")
        advanceTimeBy(2_000)
        countdown.cancel()
        assertFalse(countdown.state.value.running)
        assertTrue(countdown.state.value.elapsedMs >= 1_900)
        advanceTimeBy(UP_NEXT_MS)
        assertEquals(emptyList(), played)
        assertNull(countdown.playNow())
    }

    @Test
    fun playNowTakesTargetOnce() = runTest {
        val played = mutableListOf<String>()
        val countdown = countdown(played)
        countdown.onEnded("b")
        assertEquals("b", countdown.playNow())
        assertFalse(countdown.state.value.running)
        assertNull(countdown.playNow())
        advanceTimeBy(UP_NEXT_MS * 2)
        assertEquals(emptyList(), played)
    }

    @Test
    fun remainingSecondsCountDownToOne() {
        assertEquals(6, UpNextCountdown.State("b", 0).remainingSeconds)
        assertEquals(6, UpNextCountdown.State("b", 1).remainingSeconds)
        assertEquals(5, UpNextCountdown.State("b", 1_000).remainingSeconds)
        val end = UpNextCountdown.State("b", UP_NEXT_MS)
        assertEquals(1, end.remainingSeconds)
        assertEquals(1f, end.progress)
    }
}
