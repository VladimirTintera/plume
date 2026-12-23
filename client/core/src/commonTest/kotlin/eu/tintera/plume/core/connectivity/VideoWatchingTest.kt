package eu.tintera.plume.core.connectivity

import eu.tintera.plume.core.telegram.isOnline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class VideoWatchingTest {

    private val video = VideoWatching()

    private fun TestScope.reports(): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch { video.watching.collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test
    fun bezVideaSeOhlasiHned() = runTest {
        assertEquals(listOf(false), reports())
    }

    @Test
    fun zacatekPlatiHnedKonecAzPoChvili() = runTest {
        val seen = reports()
        video.begin()
        runCurrent()
        assertEquals(listOf(false, true), seen)

        video.end()
        advanceTimeBy(VideoWatching.GRACE - 1.seconds)
        assertEquals(listOf(false, true), seen)
        advanceTimeBy(2.seconds)
        assertEquals(listOf(false, true, false), seen)
    }

    @Test
    fun kratkePreruseniOnlineNeproblikne() = runTest {
        val seen = reports()
        video.begin()
        runCurrent()
        video.end()
        advanceTimeBy(5.seconds)
        video.begin()
        advanceTimeBy(60.seconds)
        assertEquals(listOf(false, true), seen)
    }

    @Test
    fun dalsiVideoZacneDrivNezPredchoziSkonci() = runTest {
        val seen = reports()
        video.begin()
        video.begin()
        video.end()
        advanceTimeBy(60.seconds)
        assertEquals(listOf(false, true), seen)
    }

    @Test
    fun uVidea_neniOnlineAniVPopredi() {
        assertTrue(isOnline(inForeground = true, accountShown = true, watchingVideo = false))
        assertFalse(isOnline(inForeground = true, accountShown = true, watchingVideo = true))
        assertFalse(isOnline(inForeground = false, accountShown = true, watchingVideo = false))
        assertFalse(isOnline(inForeground = true, accountShown = false, watchingVideo = false))
    }
}
