package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Načítání do enginu (`VideoLoadController` přes `EngineVideoSink`), jak ho používá televize. */
class EngineVideoSinkTest {

    private fun downloading(path: String = "/tmp/a") =
        FileState.Downloading(progress = 0.1f, path = path, downloadedPrefixSize = 100, totalSize = 1_000)

    @Test
    fun fileAndStreamGoToTheEngine() = runTest {
        val engine = FakeVideoEngine()
        val loader = VideoLoadController(EngineVideoSink(engine), startMs = 3_000)
        assertTrue(loader.update(VideoSourceInput(1, downloading(), streamable = true)))
        assertTrue(engine.loaded.single() is EngineSource.Stream)
        assertEquals(listOf(3_000L), engine.seeks)
        assertEquals(EnginePhase.Buffering, engine.state.value.phase)
    }

    /** Výměna kvality u hrajícího videa: nový zdroj na téže pozici, hraje dál, čeká se na rozběhnutí. */
    @Test
    fun qualitySwapKeepsPositionAndPlaying() = runTest {
        val engine = FakeVideoEngine()
        val loader = VideoLoadController(EngineVideoSink(engine), startMs = 0)
        loader.update(VideoSourceInput(1, FileState.Ready("/a.mp4"), streamable = true))
        engine.emit { it.copy(phase = EnginePhase.Playing, playWhenReady = true, positionMs = 42_000) }
        loader.update(VideoSourceInput(2, FileState.Ready("/b.mp4"), streamable = true))
        assertEquals(EngineSource.File("/b.mp4"), engine.loaded.last())
        assertEquals(42_000L, engine.seeks.last())
        assertTrue(engine.state.value.playWhenReady)
        assertTrue(loader.state.value.swapping)
        loader.onSwapSettled()
        assertFalse(loader.state.value.swapping)
    }

    /**
     * „Hraje" je obraz, který běží, ne „chce hrát": video, které při výměně kvality teprve čekalo
     * na data, nedostane navíc `play()` a výměna nečeká na rozběhnutí, které by nepřišlo.
     */
    @Test
    fun bufferingIsNotPlaying() = runTest {
        val engine = FakeVideoEngine()
        val loader = VideoLoadController(EngineVideoSink(engine), startMs = 0)
        loader.update(VideoSourceInput(1, FileState.Ready("/a.mp4"), streamable = true))
        engine.emit { it.copy(phase = EnginePhase.Buffering, playWhenReady = false) }
        loader.update(VideoSourceInput(2, FileState.Ready("/b.mp4"), streamable = true))
        assertFalse(engine.state.value.playWhenReady)
        assertFalse(loader.state.value.swapping)
    }

    /** Stream, který se nerozběhl: zpátky na celý soubor od místa, kde stream skončil. */
    @Test
    fun failedStreamWaitsForWholeFile() = runTest {
        val engine = FakeVideoEngine()
        val loader = VideoLoadController(EngineVideoSink(engine), startMs = 0)
        loader.update(VideoSourceInput(1, downloading(), streamable = true))
        engine.emit { it.copy(phase = EnginePhase.Failed, positionMs = 1_500, error = IllegalStateException()) }
        assertTrue(loader.onPlaybackFailed(hasPlayed = false))
        assertTrue(loader.state.value.waitingForWholeFile)
        assertFalse(loader.update(VideoSourceInput(1, downloading(), streamable = true)))
        assertTrue(loader.update(VideoSourceInput(1, FileState.Ready("/tmp/a"), streamable = true)))
        assertEquals(EngineSource.File("/tmp/a"), engine.loaded.last())
        assertEquals(1_500L, engine.seeks.last())
    }
}
