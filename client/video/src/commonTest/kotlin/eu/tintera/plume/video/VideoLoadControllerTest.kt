package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.StreamingSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Co a jak se načítá do přehrávače (`VideoLoadController`). */
class VideoLoadControllerTest {

    /** Přehrávač, který si jen pamatuje, co se s ním dělo. */
    private class FakeSink : VideoSink {
        override var positionMs = 0L
        override var isPlaying = false
        val calls = mutableListOf<String>()
        var stream: StreamingSource? = null

        override fun loadFile(path: String) {
            calls += "file:$path"
        }

        override fun loadStream(source: StreamingSource) {
            stream = source
            calls += "stream:${source.path()}"
        }

        override fun seekTo(positionMs: Long) {
            calls += "seek:$positionMs"
        }

        override fun play() {
            calls += "play"
        }
    }

    private fun downloading(path: String? = "/tmp/a", total: Long = 1_000, prefix: Long = 100) =
        FileState.Downloading(progress = 0.1f, path = path, downloadedPrefixSize = prefix, totalSize = total)

    @Test
    fun readyFileWinsAndStartsFromStart() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 5_000)
        assertTrue(loader.update(VideoSourceInput(key = 1, file = FileState.Ready("/f/a.mp4"), streamable = true)))
        assertEquals(listOf("file:/f/a.mp4", "seek:5000"), sink.calls)
        assertTrue(loader.state.value.loaded)
        assertFalse(loader.state.value.streaming)
    }

    @Test
    fun streamsOnlyWithTheStartOfTheFileOnDisk() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        assertFalse(loader.update(VideoSourceInput(1, downloading(path = null), streamable = true)))
        assertFalse(loader.update(VideoSourceInput(1, downloading(total = 0), streamable = true)))
        assertFalse(loader.update(VideoSourceInput(1, downloading(), streamable = false)))
        assertTrue(sink.calls.isEmpty())
        assertTrue(loader.update(VideoSourceInput(1, downloading(), streamable = true)))
        assertEquals(listOf("stream:/tmp/a"), sink.calls)
        assertTrue(loader.state.value.streaming)
    }

    @Test
    fun loadedSourceIsNotLoadedAgain() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, downloading(), streamable = true))
        loader.update(VideoSourceInput(1, downloading(prefix = 500), streamable = true))
        loader.update(VideoSourceInput(1, FileState.Ready("/f/a.mp4"), streamable = true))
        assertEquals(listOf("stream:/tmp/a"), sink.calls)
    }

    @Test
    fun streamFollowsTheFileUntilItIsDone() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, downloading(prefix = 100), streamable = true))
        val stream = sink.stream!!
        assertEquals(0L until 100L, stream.downloaded())
        loader.track(1, downloading(prefix = 600))
        assertEquals(0L until 600L, stream.downloaded())
        // TDLib hotový soubor přesune z `temp/`: zdroj dostane novou cestu a celý soubor.
        loader.track(1, FileState.Ready("/f/final.mp4"))
        assertEquals("/f/final.mp4", stream.path())
        assertEquals(Long.MAX_VALUE - 1, stream.downloaded().last)
    }

    @Test
    fun swapKeepsPositionAndPlaysOn() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, FileState.Ready("/f/720.mp4"), streamable = true))
        val oldStream = loader
        sink.calls.clear()
        sink.positionMs = 42_000
        sink.isPlaying = true
        loader.update(VideoSourceInput(2, FileState.Ready("/f/480.mp4"), streamable = true))
        assertEquals(listOf("file:/f/480.mp4", "seek:42000", "play"), sink.calls)
        assertTrue(oldStream.state.value.swapping)
        loader.onSwapSettled()
        assertFalse(loader.state.value.swapping)
        assertEquals(2, loader.state.value.loadedKey)
    }

    @Test
    fun oldStreamKeepsItsOwnFileAfterASwap() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, downloading(path = "/tmp/old", prefix = 100), streamable = true))
        val oldStream = sink.stream!!
        // Nová kvalita se teprve stahuje (bez začátku na disku): stará dohrává se svými hodnotami.
        loader.update(VideoSourceInput(2, downloading(path = "/tmp/new", total = 0), streamable = true))
        assertEquals("/tmp/old", oldStream.path())
        assertEquals(0L until 100L, oldStream.downloaded())
    }

    @Test
    fun failedStreamWaitsForTheWholeFileAndResumesWhereItStopped() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, downloading(), streamable = true))
        sink.positionMs = 3_000
        assertTrue(loader.onPlaybackFailed(hasPlayed = false))
        assertTrue(loader.state.value.waitingForWholeFile)
        assertFalse(loader.state.value.loaded)
        sink.calls.clear()
        // U toho zdroje se už nestreamuje…
        assertFalse(loader.update(VideoSourceInput(1, downloading(prefix = 900), streamable = true)))
        assertTrue(sink.calls.isEmpty())
        // …a hotový soubor hraje od místa, kde stream skončil.
        assertTrue(loader.update(VideoSourceInput(1, FileState.Ready("/f/a.mp4"), streamable = true)))
        assertEquals(listOf("file:/f/a.mp4", "seek:3000"), sink.calls)
        assertFalse(loader.state.value.waitingForWholeFile)
    }

    @Test
    fun errorAfterPlaybackOrOfAFileStaysAnError() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        loader.update(VideoSourceInput(1, downloading(), streamable = true))
        assertFalse(loader.onPlaybackFailed(hasPlayed = true))
        val fileLoader = VideoLoadController(FakeSink(), startMs = 0)
        fileLoader.update(VideoSourceInput(1, FileState.Ready("/f/a.mp4"), streamable = true))
        assertFalse(fileLoader.onPlaybackFailed(hasPlayed = false))
        assertNull(fileLoader.state.value.streamFailedKey)
    }

    @Test
    fun hlsStreamWaitsForThePlaylist() = runTest {
        val sink = FakeSink()
        val loader = VideoLoadController(sink, startMs = 0)
        var playlist: String? = null
        val input = { VideoSourceInput(1, downloading(), streamable = true, hlsPlaylist = { playlist }) }
        assertFalse(loader.update(input()))
        playlist = "#EXTM3U"
        assertTrue(loader.update(input()))
        assertEquals("#EXTM3U", sink.stream?.hlsPlaylist)
    }
}
