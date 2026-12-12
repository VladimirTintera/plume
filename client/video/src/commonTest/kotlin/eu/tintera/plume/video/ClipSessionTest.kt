package eu.tintera.plume.video

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClipSessionTest {

    private class Harness(val engine: FakeVideoEngine, val clip: ClipSession, val ended: MutableList<ClipState>)

    private fun TestScope.harness(knownDurationMs: Long = 0): Harness {
        val engine = FakeVideoEngine()
        val ended = mutableListOf<ClipState>()
        val clip = ClipSession(engine, backgroundScope, knownDurationMs = knownDurationMs, onEnded = { ended += it })
        return Harness(engine, clip, ended)
    }

    @Test
    fun playsWithSoundFromTheStartPosition() = runTest {
        val h = harness()
        h.clip.play("/note.mp4", startMs = 2_000)
        runCurrent()

        assertEquals(listOf<EngineSource>(EngineSource.File("/note.mp4")), h.engine.loaded)
        assertEquals(LoadOptions(), h.engine.lastOptions)
        assertEquals(listOf(2_000L), h.engine.seeks)
        assertTrue(h.clip.state.value.playWhenReady)
        assertTrue(h.clip.state.value.loading)
    }

    @Test
    fun progressTicksOnlyWhilePlaying() = runTest {
        val h = harness(knownDurationMs = 10_000)
        h.clip.play("/note.mp4")
        runCurrent()
        assertEquals(10_000L, h.clip.state.value.durationMs)

        h.engine.emit { it.copy(phase = EnginePhase.Playing, durationMs = 8_000, positionMs = 0) }
        runCurrent()
        assertTrue(h.clip.state.value.started)
        h.engine.emit { it.copy(positionMs = 4_000) }
        advanceTimeBy(ClipSession.DEFAULT_TICK_MS + 1)
        assertEquals(0.5f, h.clip.state.value.progress)

        h.clip.toggle()
        h.engine.emit { it.copy(phase = EnginePhase.Paused) }
        runCurrent()
        assertFalse(h.clip.state.value.playWhenReady)
        h.engine.emit { it.copy(positionMs = 6_000) }
        // Stav enginu se změnil, takže se přepíše; bez změny by se netikalo.
        advanceTimeBy(1_000)
        assertEquals(EnginePhase.Paused, h.clip.state.value.phase)
    }

    @Test
    fun endAndFailureFinishOnce() = runTest {
        val h = harness()
        h.clip.play("/note.mp4")
        runCurrent()
        h.engine.emit { it.copy(phase = EnginePhase.Ended) }
        runCurrent()
        h.engine.emit { it.copy(phase = EnginePhase.Ended, positionMs = 1) }
        runCurrent()
        assertEquals(1, h.ended.size)

        h.clip.play("/other.mp4")
        runCurrent()
        h.engine.emit { it.copy(phase = EnginePhase.Failed, error = IllegalStateException("x")) }
        runCurrent()
        assertEquals(2, h.ended.size)
        assertFalse(h.clip.state.value.loading)
    }

    @Test
    fun closedSessionLeavesTheEngineAlone() = runTest {
        val h = harness()
        h.clip.play("/note.mp4")
        runCurrent()
        h.clip.close()
        h.engine.emit { it.copy(phase = EnginePhase.Ended) }
        runCurrent()
        h.clip.toggle()
        h.clip.play("/again.mp4")

        assertTrue(h.ended.isEmpty())
        assertEquals(1, h.engine.loaded.size)
    }

    @Test
    fun pausedClipLoadsButWaitsAndFollowsPlayState() = runTest {
        val h = harness()
        h.clip.setPlaying(false)
        h.clip.play("/story.mp4")
        runCurrent()
        assertEquals(1, h.engine.loaded.size)
        assertFalse(h.engine.state.value.playWhenReady)

        h.clip.setPlaying(true)
        assertTrue(h.engine.state.value.playWhenReady)
        h.clip.setPlaying(false)
        assertFalse(h.engine.state.value.playWhenReady)
    }

    @Test
    fun mutedClipLoadsSilentlyAndMuteFollowsLater() = runTest {
        val h = harness()
        h.clip.setMuted(true)
        h.clip.play("/story.mp4", loop = true)
        assertEquals(LoadOptions(loop = true, silent = true), h.engine.lastOptions)

        h.clip.setMuted(false)
        assertFalse(h.engine.muted)
        h.clip.setMuted(true)
        assertTrue(h.engine.muted)
    }

    @Test
    fun segmentStopsAtItsEnd() = runTest {
        val h = harness()
        h.clip.play("/song.mp3", startMs = 30_000, endMs = 45_000)
        runCurrent()
        assertEquals(listOf(30_000L), h.engine.seeks)

        h.engine.emit { it.copy(phase = EnginePhase.Playing, durationMs = 180_000, positionMs = 44_000) }
        advanceTimeBy(ClipSession.DEFAULT_TICK_MS + 1)
        assertTrue(h.ended.isEmpty())

        h.engine.emit { it.copy(positionMs = 45_010) }
        advanceTimeBy(ClipSession.DEFAULT_TICK_MS + 1)
        assertEquals(1, h.ended.size)
        assertFalse(h.engine.state.value.playWhenReady)
    }
}
