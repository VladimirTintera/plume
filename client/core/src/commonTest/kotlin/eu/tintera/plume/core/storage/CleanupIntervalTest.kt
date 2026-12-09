package eu.tintera.plume.core.storage

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CleanupIntervalTest {
    private val day = 24 * 3600L

    @Test
    fun neverRunIsDue() {
        assertTrue(cleanupIntervalElapsed(lastRunAt = null, now = 1_000, intervalSeconds = day))
    }

    @Test
    fun dueOnlyAfterTheInterval() {
        assertFalse(cleanupIntervalElapsed(lastRunAt = 10 * day, now = 10 * day + day - 1, intervalSeconds = day))
        assertTrue(cleanupIntervalElapsed(lastRunAt = 10 * day, now = 11 * day, intervalSeconds = day))
    }

    @Test
    fun clockMovedBackIsDue() {
        assertTrue(cleanupIntervalElapsed(lastRunAt = 10 * day, now = 3 * day, intervalSeconds = day))
    }
}
