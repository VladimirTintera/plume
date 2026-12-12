package eu.tintera.plume.video

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoQueueTest {

    /** Fronta celých čísel: další za `n` je `n + 1` až do [last]; [shown] zapisuje, co se pustilo. */
    private class Harness(val queue: VideoQueue<Int>, val shown: MutableList<Int>)

    private fun TestScope.harness(last: Int = 5): Harness {
        val shown = mutableListOf<Int>()
        val queue = VideoQueue<Int>(
            scope = backgroundScope,
            nextOf = { n -> (n + 1).takeIf { it <= last } },
            show = { shown += it },
            timeSource = testScheduler.timeSource,
        )
        return Harness(queue, shown)
    }

    @Test
    fun nextGoesForwardAndPreviousComesBackEarlyInTheVideo() = runTest {
        val h = harness()
        h.queue.start(1)
        assertTrue(h.queue.next())
        assertTrue(h.queue.next())
        assertEquals(3, h.queue.current.value)
        assertTrue(h.queue.hasPrevious.value)

        var restarts = 0
        h.queue.previous(positionMs = 1_000) { restarts++ }
        h.queue.previous(positionMs = 1_000) { restarts++ }
        assertEquals(listOf(1, 2, 3, 2, 1), h.shown)
        assertEquals(0, restarts)
        assertFalse(h.queue.hasPrevious.value)
    }

    @Test
    fun previousLateInTheVideoOrWithoutHistoryRestarts() = runTest {
        val h = harness()
        h.queue.start(1)
        var restarts = 0
        h.queue.previous(positionMs = 0) { restarts++ }
        h.queue.next()
        h.queue.previous(positionMs = 60_000) { restarts++ }
        assertEquals(2, restarts)
        assertEquals(2, h.queue.current.value)
    }

    @Test
    fun startFromOutsideForgetsHistory() = runTest {
        val h = harness()
        h.queue.start(1)
        h.queue.next()
        h.queue.start(4)
        assertFalse(h.queue.hasPrevious.value)
        var restarted = false
        h.queue.previous(positionMs = 0) { restarted = true }
        assertTrue(restarted)
    }

    @Test
    fun nextAtTheEndStays() = runTest {
        val h = harness(last = 1)
        h.queue.start(1)
        assertNull(h.queue.upcoming())
        assertFalse(h.queue.next())
        assertEquals(listOf(1), h.shown)
    }

    @Test
    fun countdownAfterTheEndPlaysTheNextOneByItself() = runTest {
        val h = harness()
        h.queue.start(1)
        h.queue.onEnded()
        assertEquals(2, h.queue.upNext.state.value.next)

        advanceTimeBy(UP_NEXT_MS + 100)
        runCurrent()
        assertEquals(2, h.queue.current.value)
        assertTrue(h.queue.hasPrevious.value)
        assertNull(h.queue.upNext.state.value.next)
    }

    @Test
    fun okDuringTheCountdownPlaysAtOnceAndNoCountdownAtTheEnd() = runTest {
        val h = harness(last = 2)
        h.queue.start(1)
        assertFalse(h.queue.playUpNext())
        h.queue.onEnded()
        assertTrue(h.queue.playUpNext())
        assertEquals(2, h.queue.current.value)

        h.queue.onEnded()
        assertFalse(h.queue.upNext.state.value.running)
    }

    @Test
    fun switchingTheVideoCancelsTheCountdown() = runTest {
        val h = harness()
        h.queue.start(1)
        h.queue.onEnded()
        h.queue.previous(positionMs = 0) {}
        assertFalse(h.queue.upNext.state.value.running)

        h.queue.onEnded()
        h.queue.start(3)
        advanceTimeBy(UP_NEXT_MS * 2)
        assertEquals(3, h.queue.current.value)
    }

    @Test
    fun nextTakesTheCountdownTarget() = runTest {
        // Cíl odpočtu přednostně: [nextOf] se mezitím mohl změnit (doplnění fronty).
        var last = 5
        val shown = mutableListOf<Int>()
        val queue = VideoQueue<Int>(backgroundScope, { n -> (n + 1).takeIf { it <= last } }, { shown += it }, testScheduler.timeSource)
        queue.start(1)
        queue.onEnded()
        last = 0
        assertTrue(queue.next())
        assertEquals(2, queue.current.value)
    }

    @Test
    fun closeForgetsEverything() = runTest {
        val h = harness()
        h.queue.start(1)
        h.queue.next()
        h.queue.onEnded()
        h.queue.close()
        assertNull(h.queue.current.value)
        assertFalse(h.queue.hasPrevious.value)
        advanceTimeBy(UP_NEXT_MS * 2)
        assertEquals(listOf(1, 2), h.shown)
    }

    /** Prohlížeč telefonu: fronta nad stránkami 1..5, kde 3 je zakryté (spoiler) a před 1 nic. */
    private fun TestScope.viewer(covered: Set<Int> = setOf(3)): Harness {
        val shown = mutableListOf<Int>()
        val queue = VideoQueue<Int>(
            scope = backgroundScope,
            nextOf = { n -> (n + 1).takeIf { it <= 5 } },
            show = { shown += it },
            timeSource = testScheduler.timeSource,
            previousOf = { n -> (n - 1).takeIf { it >= 1 } },
            playsAlone = { it !in covered },
        )
        return Harness(queue, shown)
    }

    @Test
    fun withoutHistoryPreviousGoesToTheItemBefore() = runTest {
        val h = viewer()
        h.queue.start(4)
        h.queue.previous(positionMs = 1_000) { error("nemá restartovat") }
        assertEquals(3, h.queue.current.value)
        // Pozdě ve videu dál od začátku, i když je kam jít.
        var restarts = 0
        h.queue.previous(positionMs = 60_000) { restarts++ }
        assertEquals(1, restarts)
        // Na prvním videu není kam: od začátku.
        h.queue.start(1)
        h.queue.previous(positionMs = 0) { restarts++ }
        assertEquals(2, restarts)
        assertEquals(listOf(4, 3, 1), h.shown)
    }

    @Test
    fun historyGoesBeforeTheItemBefore() = runTest {
        val h = viewer()
        h.queue.start(1)
        h.queue.next()
        h.queue.next()
        h.queue.previous(positionMs = 0) {}
        assertEquals(2, h.queue.current.value)
    }

    @Test
    fun countdownSkipsCoveredItemsButNextDoesNot() = runTest {
        val h = viewer()
        h.queue.start(2)
        h.queue.onEnded()
        assertEquals(4, h.queue.upNext.state.value.next)
        h.queue.upNext.cancel()
        assertTrue(h.queue.next())
        assertEquals(3, h.queue.current.value)

        val all = viewer(covered = setOf(2, 3, 4, 5))
        all.queue.start(1)
        all.queue.onEnded()
        assertNull(all.queue.upNext.state.value.next)
    }

    @Test
    fun followTakesThePageWithoutShowingItAndForgetsHistory() = runTest {
        val h = viewer()
        h.queue.start(1)
        h.queue.next()
        h.queue.onEnded()
        h.queue.follow(2)
        assertTrue(h.queue.upNext.state.value.running, "hrající stránka nic nemění")
        h.queue.follow(5)
        assertEquals(5, h.queue.current.value)
        assertFalse(h.queue.hasPrevious.value)
        assertFalse(h.queue.upNext.state.value.running)
        assertEquals(listOf(1, 2), h.shown)
    }
}
