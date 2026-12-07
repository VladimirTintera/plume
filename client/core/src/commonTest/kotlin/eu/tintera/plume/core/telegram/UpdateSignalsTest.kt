package eu.tintera.plume.core.telegram

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class UpdateSignalsTest {

    /** Stav, který „TDLib" mění a update o tom ohlásí — jako `getChat` a `UpdateChat…`. */
    private var state = 0
    private val updates = MutableSharedFlow<Int>(extraBufferCapacity = 8)

    /** První čtení, během kterého přijde změna (update jde do proudu, stav se změní). */
    private fun readChangingMeanwhile(): Int {
        val read = state
        if (read == 0) {
            state = 1
            updates.tryEmit(1)
        }
        return read
    }

    @Test
    fun changeDuringFirstReadIsNotLost() = runTest {
        val seen = updates.changesFromSubscription { true }
            .map { readChangingMeanwhile() }
            .take(2)
            .toList()
        assertEquals(listOf(0, 1), seen)
    }

    @Test
    fun onStartPatternLosesIt() = runTest {
        // Dokumentace pasti, kterou `changesFromSubscription` nahrazuje: odběr se přihlásí až
        // po prvním čtení, update během něj nikdo neslyší a druhé čtení nepřijde.
        var reads = 0
        state = 0
        backgroundScope.launchCollect(updates.map { }.onStart { emit(Unit) }.map { readChangingMeanwhile().also { reads++ } })
        testScheduler.runCurrent()
        assertEquals(1, reads)
    }

    @Test
    fun irrelevantUpdatesDoNotSignal() = runTest {
        val seen = mutableListOf<Int>()
        backgroundScope.launchCollect(updates.changesFromSubscription { it > 10 }.map { seen += state })
        testScheduler.runCurrent()
        updates.tryEmit(5)
        testScheduler.runCurrent()
        assertEquals(listOf(0), seen)
        updates.tryEmit(11)
        testScheduler.runCurrent()
        assertEquals(listOf(0, 0), seen)
    }

    private fun CoroutineScope.launchCollect(flow: Flow<*>) = launch { flow.collect { } }
}
