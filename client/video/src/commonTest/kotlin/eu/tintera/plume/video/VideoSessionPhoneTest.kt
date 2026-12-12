package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.VideoStoryboard
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pravidla session, která přinesl prohlížeč telefonu (krok 7 návrhu): jemný skok šipkou, živé
 * přetáčení jen ve staženém úseku a bez storyboardu, streamování podle toho, co umí engine,
 * HLS, mizející médium, soubor z disku a chyba, která zmizí, když video zase hraje.
 */
class VideoSessionPhoneTest {

    private fun downloading(prefix: Long, path: String = "/video.mp4") =
        FileState.Downloading(progress = prefix / 1000f, downloadOffset = 0, downloadedPrefixSize = prefix, totalSize = 1000, path = path)

    @Test
    fun arrowSeeksByTheFineStep() = runTest {
        val h = harness()
        h.playAt(60_000)
        runCurrent()

        h.session.dispatch(VideoAction.SeekBy(1, fine = true))
        h.session.dispatch(VideoAction.SeekBy(-1))
        assertEquals(listOf(65_000L, 55_000L), h.engine.seeks)
    }

    @Test
    fun muteSurvivesTheNextLoad() = runTest {
        val h = harness()
        h.session.dispatch(VideoAction.SetMuted(true))
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        assertTrue(h.engine.loaded.isNotEmpty())
        assertTrue(h.engine.muted)
    }

    @Test
    fun liveScrubMovesThePlayerOnlyWithinTheDownloadedPart() = runTest {
        val h = harness(video = video(streaming = true), liveScrub = true)
        h.files.of(ORIGINAL_ID).value = downloading(prefix = 250)
        runCurrent()
        h.playAt(30_000)
        runCurrent()
        val before = h.engine.seeks.size

        // Čtvrtina souboru je čtvrtina délky: 1:00 je stažená, 5:00 ne.
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.MoveTo(60_000)))
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.MoveTo(300_000)))
        assertEquals(listOf(60_000L), h.engine.seeks.drop(before))
        assertEquals(300_000L, h.session.state.value.scrub?.targetMs)

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Commit))
        assertEquals(300_000L, h.engine.seeks.last())
        assertEquals(listOf(true, false), h.engine.scrubbing)
    }

    @Test
    fun withStoryboardTheTilesPreviewAndThePlayerStays() = runTest {
        val board = VideoStoryboard(imageFileId = 20, mapFileId = 21, tileWidth = 160, tileHeight = 90)
        val h = harness(video = video(storyboard = board), liveScrub = true, readText = { "file=mtproto:1\n0,0,0\n60,160,0" })
        h.files.of(21).value = FileState.Ready("/map.txt")
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(0)
        runCurrent()
        val before = h.engine.seeks.size

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.MoveTo(90_000)))
        assertEquals(before, h.engine.seeks.size)
        assertEquals(StoryboardFrame(60_000, 160, 0), h.session.state.value.scrub?.frame)
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Commit))
        assertEquals(90_000L, h.engine.seeks.last())
        assertTrue(h.engine.scrubbing.isEmpty())
    }

    @Test
    fun engineWithoutFragmentedStreamingPrefersTheOriginal() = runTest {
        val converted = quality(CONVERTED_ID, lines = 720)
        val h = harness(
            video = video(streaming = true, alternatives = listOf(converted)),
            engine = FakeVideoEngine(fragmentedStreaming = false),
        )
        assertEquals(ORIGINAL_ID, h.session.state.value.quality?.playing?.fileId)

        // Ručně zvolená přepočítaná kvalita se na takovém enginu nestreamuje, čeká se na celou.
        h.choice.value = VideoQualityChoice.Lines(720)
        runCurrent()
        h.files.of(CONVERTED_ID).value = downloading(prefix = 500, path = "/converted.mp4")
        runCurrent()
        assertTrue(h.engine.loaded.isEmpty())
    }

    @Test
    fun hlsEngineGetsThePlaylistOfTheConvertedQuality() = runTest {
        val converted = quality(CONVERTED_ID, lines = 720).copy(hlsFileId = 12)
        val h = harness(
            video = video(alternatives = listOf(converted)),
            engine = FakeVideoEngine(fragmentedNeedsHls = true),
            readText = { path -> "#EXTM3U $path" },
        )
        h.choice.value = VideoQualityChoice.Lines(720)
        h.files.of(12).value = FileState.Ready("/list.m3u8")
        h.files.of(CONVERTED_ID).value = downloading(prefix = 500, path = "/converted.mp4")
        runCurrent()

        val stream = h.engine.loaded.single() as EngineSource.Stream
        assertEquals("#EXTM3U /list.m3u8", stream.source.hlsPlaylist)
    }

    @Test
    fun withoutStreamingOnlyTheWholeOriginalPlays() = runTest {
        val h = harness(video = video(streaming = true, alternatives = listOf(quality(CONVERTED_ID, lines = 720))), streaming = false)
        assertEquals(listOf(ORIGINAL_ID), h.session.state.value.quality?.options?.map { it.fileId })

        h.files.of(ORIGINAL_ID).value = downloading(prefix = 500)
        runCurrent()
        assertTrue(h.engine.loaded.isEmpty())
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        assertEquals(listOf<EngineSource>(EngineSource.File("/video.mp4")), h.engine.loaded)
    }

    @Test
    fun localFilePlaysRightAwayWithoutTelegramFiles() = runTest {
        val h = harness(video = localVideo(width = 1080, height = 1920, durationSeconds = 30), localPath = "/share/clip.mp4")

        assertEquals(listOf<EngineSource>(EngineSource.File("/share/clip.mp4")), h.engine.loaded)
        assertTrue(h.files.states.isEmpty())
        assertNull(h.session.state.value.quality)
        h.session.close()
        runCurrent()
        assertTrue(h.files.cancelled.isEmpty())
    }

    @Test
    fun playbackErrorClearsOnceTheVideoPlaysAgain() = runTest {
        val h = harness()
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(10_000)
        runCurrent()

        h.engine.emit { it.copy(phase = EnginePhase.Failed, error = IllegalStateException("dekodér")) }
        runCurrent()
        assertEquals(VideoFailure(), h.session.state.value.failure)

        h.playAt(10_000)
        runCurrent()
        assertNull(h.session.state.value.failure)
    }

    @Test
    fun aspectRatioComesFromThePlayer() = runTest {
        val h = harness()
        h.engine.emit { it.copy(aspectRatio = 0.5625f) }
        runCurrent()
        assertEquals(0.5625f, h.session.state.value.aspectRatio)
    }
}
