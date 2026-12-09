package eu.tintera.plume.ui.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiceThrowsTest {
    @Test
    fun freshThrowPlaysOnce() {
        val throws = DiceThrows(openedAt = 1_000)
        assertTrue(throws.claim(key = 1, timestamp = 1_002))
        assertFalse(throws.claim(key = 1, timestamp = 1_002))
    }

    @Test
    fun throwFromHistoryShowsTheResult() {
        assertFalse(DiceThrows(openedAt = 1_000).claim(key = 1, timestamp = 900))
    }

    @Test
    fun clockSkewIsTolerated() {
        assertTrue(DiceThrows(openedAt = 1_000).claim(key = 1, timestamp = 1_000 - DICE_THROW_TOLERANCE_SECONDS))
    }
}
