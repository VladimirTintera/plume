package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.UnimplementedFileRepository
import eu.tintera.plume.core.telegram.VideoQuality
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoSessionTest {

    private class FakeFiles : UnimplementedFileRepository() {
        val states = mutableMapOf<Int, MutableStateFlow<FileState>>()
        val cancelled = mutableListOf<Int>()
        val requested = mutableListOf<Pair<Int, Long>>()

        fun of(fileId: Int) = states.getOrPut(fileId) { MutableStateFlow(FileState.Pending) }

        override fun file(fileId: Int): Flow<FileState> = of(fileId)

        override fun observe(fileId: Int): Flow<FileState> = of(fileId)

        override suspend fun cancelDownload(fileId: Int) {
            cancelled += fileId
        }

        override suspend fun downloadFrom(fileId: Int, offset: Long) {
            requested += fileId to offset
        }
    }

    private class FakePositions(private val remembered: Map<String, Long> = emptyMap()) : VideoPositionStore {
        val records = mutableListOf<Pair<Long, Long>>()

        override fun of(key: String) = remembered[key]?.let { VideoPosition(key, it, DURATION_MS) }

        override fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?) {
            records += positionMs to durationMs
        }
    }

    private class Harness(
        val engine: FakeVideoEngine,
        val files: FakeFiles,
        val positions: FakePositions,
        val lines: MutableStateFlow<Int?>,
        val choice: MutableStateFlow<VideoQualityChoice>,
        val session: VideoSession,
        val ended: () -> Int,
    )

    private fun TestScope.harness(
        video: MessageMedia.Video = video(),
        remembered: Map<String, Long> = emptyMap(),
        liveScrub: Boolean = false,
        networkKnown: Boolean = true,
        host: VideoHost = VideoHost {},
    ): Harness {
        val engine = FakeVideoEngine(liveScrub)
        val files = FakeFiles()
        val positions = FakePositions(remembered)
        val lines = MutableStateFlow(if (networkKnown) Int.MAX_VALUE else null)
        val choice = MutableStateFlow<VideoQualityChoice>(VideoQualityChoice.Auto)
        var ended = 0
        val session = VideoSession(
            engine = engine,
            video = video,
            chatId = 1,
            messageId = 2,
            deps = deps(files, positions, lines, choice, backgroundScope),
            host = host,
            onEnded = { ended++ },
        )
        runCurrent()
        return Harness(engine, files, positions, lines, choice, session) { ended }
    }

    private fun TestScope.deps(
        files: FakeFiles,
        positions: FakePositions,
        lines: MutableStateFlow<Int?>,
        choice: MutableStateFlow<VideoQualityChoice>,
        scope: CoroutineScope,
    ) = VideoSessionDeps(
        files = files,
        positions = positions,
        accountId = { 7 },
        maxVideoLines = lines,
        qualityChoice = choice,
        decoder = { VideoDecoder.Hardware },
        scope = scope,
        cleanupScope = scope,
        playbackRate = { 1.5f },
        timeSource = testScheduler.timeSource,
    )

    /** Rozběhne video na [positionMs] (stav, jak by ho ohlásil přehrávač). */
    private fun Harness.playAt(positionMs: Long) {
        engine.emit { it.copy(phase = EnginePhase.Playing, positionMs = positionMs, durationMs = DURATION_MS, playWhenReady = true) }
    }

    @Test
    fun downloadedFileIsLoadedAtTheRememberedPosition() = runTest {
        val h = harness(remembered = mapOf(KEY to 30_000L))
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()

        assertEquals(listOf<EngineSource>(EngineSource.File("/video.mp4")), h.engine.loaded)
        assertEquals(listOf(30_000L), h.engine.seeks)
        assertEquals(EngineSource.File("/video.mp4"), h.session.state.value.source)
        assertTrue(h.session.state.value.load.loaded)
    }

    @Test
    fun nothingLoadsUntilTheNetworkIsKnown() = runTest {
        val h = harness(networkKnown = false)
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        assertTrue(h.engine.loaded.isEmpty())
        assertNull(h.session.state.value.quality)

        h.lines.value = Int.MAX_VALUE
        runCurrent()
        assertEquals(1, h.engine.loaded.size)
    }

    @Test
    fun resumeHintShowsAfterPlaybackStartsAndHidesLater() = runTest {
        val h = harness(remembered = mapOf(KEY to 30_000L))
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        // Do rozběhnutí není co ukazovat (točí se čekání).
        assertNull(h.session.state.value.resumedFromMs)

        h.playAt(30_000)
        runCurrent()
        assertEquals(30_000L, h.session.state.value.resumedFromMs)

        advanceTimeBy(VideoTimings.Default.resumeHintMs + 1)
        assertNull(h.session.state.value.resumedFromMs)
    }

    @Test
    fun fromBeginningSeeksToZeroAndHidesTheHint() = runTest {
        val h = harness(remembered = mapOf(KEY to 30_000L))
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(30_000)
        runCurrent()

        h.session.dispatch(VideoAction.FromBeginning)
        runCurrent()
        assertEquals(0L, h.engine.seeks.last())
        assertNull(h.session.state.value.resumedFromMs)
        assertEquals(0L, h.session.progress.value.positionMs)
    }

    @Test
    fun confirmedScrubSeeksOnlyOnCommit() = runTest {
        val h = harness()
        h.playAt(60_000)
        runCurrent()

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true)))
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true)))
        assertEquals(VideoScrub(targetMs = 80_000, fromMs = 60_000), h.session.state.value.scrub)
        assertTrue(h.engine.seeks.isEmpty())

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Commit))
        assertEquals(listOf(80_000L), h.engine.seeks)
        assertNull(h.session.state.value.scrub)
    }

    @Test
    fun heldArrowScrubsFasterAndStaysInsideTheVideo() = runTest {
        val h = harness()
        h.playAt(DURATION_MS - 40_000)
        runCurrent()

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true, repeatCount = 8)))
        assertEquals(DURATION_MS - 10_000, h.session.state.value.scrub?.targetMs)
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true, repeatCount = 9)))
        assertEquals(DURATION_MS, h.session.state.value.scrub?.targetMs)
    }

    @Test
    fun idleScrubIsCancelledWithoutSeeking() = runTest {
        val h = harness()
        h.playAt(60_000)
        runCurrent()

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.ToTenth(5)))
        assertEquals(DURATION_MS / 2, h.session.state.value.scrub?.targetMs)
        advanceTimeBy(VideoTimings.Default.scrubIdleCancelMs + 1)

        assertNull(h.session.state.value.scrub)
        assertTrue(h.engine.seeks.isEmpty())
    }

    @Test
    fun seekByJumpsFromTheScrubTarget() = runTest {
        val h = harness()
        h.playAt(60_000)
        runCurrent()

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = false)))
        h.session.dispatch(VideoAction.SeekBy(-1))
        assertEquals(listOf(40_000L), h.engine.seeks)
        assertNull(h.session.state.value.scrub)
    }

    @Test
    fun liveScrubFollowsTheFingerAndCancelReturns() = runTest {
        val h = harness(liveScrub = true)
        h.playAt(60_000)
        runCurrent()

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.MoveTo(90_000)))
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.MoveTo(120_000)))
        assertEquals(listOf(90_000L, 120_000L), h.engine.seeks)
        assertEquals(VideoScrub(targetMs = 120_000, fromMs = 60_000, live = true), h.session.state.value.scrub)
        // Prst může stát: nečinnost živý tah neruší.
        advanceTimeBy(VideoTimings.Default.scrubIdleCancelMs + 1)
        assertNotNull(h.session.state.value.scrub)

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Cancel))
        assertEquals(60_000L, h.engine.seeks.last())
        assertEquals(listOf(true, false), h.engine.scrubbing)
    }

    @Test
    fun endIsReportedOnceAndForgetsThePosition() = runTest {
        val h = harness()
        h.playAt(DURATION_MS - 1_000)
        runCurrent()

        h.engine.emit { it.copy(phase = EnginePhase.Ended, positionMs = DURATION_MS) }
        runCurrent()
        h.engine.emit { it.copy(positionMs = DURATION_MS) }
        runCurrent()

        assertEquals(1, h.ended())
        assertEquals(DURATION_MS to DURATION_MS, h.positions.records.last())
    }

    @Test
    fun endDuringScrubDoesNotStartTheNextVideo() = runTest {
        val h = harness()
        h.playAt(DURATION_MS - 1_000)
        runCurrent()
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = false)))

        h.engine.emit { it.copy(phase = EnginePhase.Ended) }
        runCurrent()
        assertEquals(0, h.ended())
    }

    @Test
    fun streamThatNeverStartedWaitsForTheWholeFile() = runTest {
        val h = harness(video = video(streaming = true))
        val file = h.files.of(ORIGINAL_ID)
        file.value = FileState.Downloading(progress = 0.1f, path = "/temp.mp4", totalSize = 1_000, downloadedPrefixSize = 100)
        runCurrent()
        assertTrue(h.engine.loaded.single() is EngineSource.Stream)

        h.engine.emit { it.copy(phase = EnginePhase.Failed, error = IllegalStateException("moov")) }
        runCurrent()
        assertNull(h.session.state.value.failure)
        assertTrue(h.session.state.value.load.waitingForWholeFile)

        file.value = FileState.Ready("/video.mp4")
        runCurrent()
        assertEquals(EngineSource.File("/video.mp4"), h.engine.loaded.last())
    }

    @Test
    fun failureAfterPlaybackIsAnError() = runTest {
        val h = harness()
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(5_000)
        runCurrent()

        h.engine.emit { it.copy(phase = EnginePhase.Failed, error = IllegalStateException("decoder")) }
        runCurrent()
        assertEquals(VideoFailure(), h.session.state.value.failure)
    }

    @Test
    fun failedDownloadShowsItsMessageAndPauses() = runTest {
        val h = harness()
        h.engine.play()
        val message = UiText.Raw("Disk full")
        h.files.of(ORIGINAL_ID).value = FileState.Failed(message)
        runCurrent()

        assertEquals(VideoFailure(message), h.session.state.value.failure)
        assertEquals(false, h.engine.state.value.playWhenReady)
    }

    @Test
    fun abandonedQualityStopsDownloading() = runTest {
        val h = harness(video = video(alternatives = listOf(quality(CONVERTED_ID, lines = 480))))
        val original = h.files.of(ORIGINAL_ID)
        original.value = FileState.Downloading(progress = 0.1f)
        runCurrent()
        assertEquals(ORIGINAL_ID, h.session.state.value.quality?.playing?.fileId)

        h.choice.value = VideoQualityChoice.Lines(480)
        runCurrent()
        assertEquals(CONVERTED_ID, h.session.state.value.quality?.playing?.fileId)
        assertEquals(listOf(ORIGINAL_ID), h.files.cancelled)
    }

    @Test
    fun closeSavesThePositionAndStopsTheDownload() = runTest {
        val h = harness()
        h.files.of(ORIGINAL_ID).value = FileState.Downloading(progress = 0.5f, path = "/temp.mp4", totalSize = 1_000, downloadedPrefixSize = 500)
        runCurrent()
        h.playAt(42_000)
        runCurrent()

        h.session.close()
        runCurrent()
        assertEquals(42_000L to DURATION_MS, h.positions.records.last())
        assertEquals(listOf(ORIGINAL_ID), h.files.cancelled)
        // Po zavření session povely ignoruje.
        h.session.dispatch(VideoAction.SeekBy(1))
        assertTrue(h.engine.seeks.isEmpty())
    }

    @Test
    fun boostDoublesSpeedAndReleaseRestoresTheChosenOne() = runTest {
        val h = harness()
        h.session.dispatch(VideoAction.Boost(held = true))
        assertEquals(2f, h.engine.speed)
        assertTrue(h.session.state.value.boosting)

        h.session.dispatch(VideoAction.Boost(held = false))
        assertEquals(1.5f, h.engine.speed)
        assertEquals(false, h.session.state.value.boosting)
    }

    @Test
    fun seekToFractionUsesTheDuration() = runTest {
        val h = harness()
        h.session.dispatch(VideoAction.SeekToFraction(0.25f))
        assertEquals(listOf(DURATION_MS / 4), h.engine.seeks)
    }

    @Test
    fun minimizingDropsTheScrubAndTheResumeHint() = runTest {
        val commands = mutableListOf<HostCommand>()
        val h = harness(remembered = mapOf(KEY to 30_000L), host = { commands += it })
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(30_000)
        runCurrent()
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true)))

        h.session.dispatch(VideoAction.Host(HostCommand.Minimize))
        assertNull(h.session.state.value.scrub)
        assertNull(h.session.state.value.resumedFromMs)
        assertEquals(listOf<HostCommand>(HostCommand.Minimize), commands)
    }

    private companion object {
        const val ORIGINAL_ID = 10
        const val CONVERTED_ID = 11
        const val KEY = "AgAD"
        const val DURATION_MS = 600_000L

        fun quality(fileId: Int, lines: Int, original: Boolean = false) = VideoQuality(
            fileId = fileId,
            width = lines * 16 / 9,
            height = lines,
            codec = if (original) null else "h264",
            sizeBytes = 1_000,
            isOriginal = original,
        )

        fun video(streaming: Boolean = false, alternatives: List<VideoQuality> = emptyList()) = MessageMedia.Video(
            fileId = ORIGINAL_ID,
            thumbnailFileId = null,
            width = 1280,
            height = 720,
            durationSeconds = (DURATION_MS / 1000).toInt(),
            supportsStreaming = streaming,
            mimeType = "video/mp4",
            fileKey = KEY,
            alternatives = alternatives,
        )
    }
}
