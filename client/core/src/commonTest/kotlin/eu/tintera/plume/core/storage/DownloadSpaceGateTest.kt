package eu.tintera.plume.core.storage

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadSpaceGateTest {

    private class FakeSpace(var free: Long, override val reserveBytes: Long, private val freedByCleanup: Long = 0) : DownloadSpace {
        var cleanups = 0
        override fun freeBytes(): Long = free
        override suspend fun makeRoom(): Long {
            cleanups++
            free += freedByCleanup
            return freedByCleanup
        }
    }

    private var now = 0L
    private fun gate(space: DownloadSpace) = DownloadSpaceGate(space, nowMs = { now }, checkIntervalMs = 1_000, makeRoomIntervalMs = 60_000)

    @Test
    fun fileThatFitsWithReserveStartsWithoutCleanup() = runTest {
        val space = FakeSpace(free = 1_000, reserveBytes = 300)
        assertTrue(gate(space).allows(700))
        assertEquals(0, space.cleanups)
    }

    @Test
    fun fileThatDoesNotFitCleansUpAndStartsWhenItThenFits() = runTest {
        val space = FakeSpace(free = 1_000, reserveBytes = 300, freedByCleanup = 500)
        assertTrue(gate(space).allows(1_000))
        assertEquals(1, space.cleanups)
    }

    @Test
    fun cleanupRunsAtMostOncePerInterval() = runTest {
        val space = FakeSpace(free = 100, reserveBytes = 300)
        val gate = gate(space)
        assertFalse(gate.allows(10))
        assertFalse(gate.allows(10))
        assertEquals(1, space.cleanups)
        now += 60_000
        assertFalse(gate.allows(10))
        assertEquals(2, space.cleanups)
    }

    @Test
    fun unknownSizeNeedsOnlyTheReserve() = runTest {
        assertTrue(gate(FakeSpace(free = 300, reserveBytes = 300)).allows(0))
    }

    @Test
    fun runningOutIsCheckedAtMostOncePerInterval() {
        val space = FakeSpace(free = 1_000, reserveBytes = 300)
        val gate = gate(space)
        assertFalse(gate.runningOut())
        space.free = 100
        // Mezi dvěma dotazy na disk se nic nezjišťuje.
        assertFalse(gate.runningOut())
        now += 1_000
        assertTrue(gate.runningOut())
    }
}
