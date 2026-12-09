package eu.tintera.plume.ui.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackRulesTest {
    @Test
    fun earlyPreviousGoesToThePreviousItem() {
        assertFalse(restartsInsteadOfPrevious(positionMs = 0, hasPrevious = true))
        assertFalse(restartsInsteadOfPrevious(positionMs = MAX_SEEK_TO_PREVIOUS_MS, hasPrevious = true))
    }

    @Test
    fun laterPreviousRestarts() {
        assertTrue(restartsInsteadOfPrevious(positionMs = MAX_SEEK_TO_PREVIOUS_MS + 1, hasPrevious = true))
    }

    @Test
    fun withoutPreviousItRestarts() {
        assertTrue(restartsInsteadOfPrevious(positionMs = 0, hasPrevious = false))
    }
}
