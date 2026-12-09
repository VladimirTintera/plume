package eu.tintera.plume.core.telegram

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SendToEachTest {
    @Test
    fun failureDoesNotStopTheOthersAndOnlyFailedTargetsAreReturned() = runTest {
        val tried = mutableListOf<Long>()
        val failed = sendToEach(listOf(1L, 2L, 3L, 4L)) { target ->
            tried += target
            if (target % 2 == 0L) Result.failure<Unit>(IllegalStateException()) else Result.success(Unit)
        }
        assertEquals(listOf(1L, 2L, 3L, 4L), tried)
        assertEquals(listOf(2L, 4L), failed)
    }

    @Test
    fun allSentReturnsNothing() = runTest {
        assertEquals(emptyList(), sendToEach(listOf(1L, 2L)) { Result.success(Unit) })
    }
}
