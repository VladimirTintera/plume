package eu.tintera.plume.features.media

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.UnimplementedFileRepository
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_copied
import eu.tintera.plume.resources.media_save_failed
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stažení originálu pro akci prohlížeče: průběh, vysvětlující hláška a zrušení. */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewerDownloadsTest {

    private class Files(before: FileState = FileState.Pending) : UnimplementedFileRepository() {
        val live = MutableStateFlow<FileState>(before)
        private val initial = before
        val cancelled = mutableListOf<Int>()

        override fun file(fileId: Int): Flow<FileState> = live
        override fun observe(fileId: Int): Flow<FileState> = flowOf(initial)
        override suspend fun cancelDownload(fileId: Int) {
            cancelled += fileId
        }
    }

    private val video = ViewerItem(
        messageId = MESSAGE,
        media = MessageMedia.Video(fileId = FILE, thumbnailFileId = null, width = 1, height = 1, durationSeconds = 10),
        caption = "",
        isOutgoing = false,
        senderName = null,
        timestamp = 0,
    )

    private fun TestScope.downloads(files: Files): Pair<ViewerDownloads, MutableStateFlow<MediaViewerState>> {
        val state = MutableStateFlow(MediaViewerState(initialMessageId = MESSAGE, items = listOf(video)))
        return ViewerDownloads(files, state, backgroundScope, Logger.withTag("test")) to state
    }

    private fun downloading(progress: Float, total: Long = 1_000_000) =
        FileState.Downloading(progress = progress, totalSize = total)

    @Test
    fun progressIsReportedInWholePercentsUntilFinished() = runTest {
        val files = Files()
        val (downloads, state) = downloads(files)
        var prepared: PreparedMedia? = null
        backgroundScope.launch { prepared = downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        runCurrent()
        assertEquals(BusyMedia(MediaTask.Copy), state.value.busy[MESSAGE], "velikost neznámá = neurčité čekání")

        files.live.value = downloading(0.3456f)
        runCurrent()
        assertEquals(0.34f, state.value.busy[MESSAGE]?.progress)

        files.live.value = FileState.Ready("/tmp/video.mp4")
        runCurrent()
        assertEquals("/tmp/video.mp4", prepared?.path)
        assertNotNull(state.value.busy[MESSAGE], "akce běží, dokud ji neukončí finish")

        downloads.finish(MESSAGE, UiText(Res.string.media_copied))
        assertNull(state.value.busy[MESSAGE])
        assertEquals(UiText(Res.string.media_copied), state.value.notice)
    }

    @Test
    fun longDownloadExplainsItselfAndTheHintGoesWithTheTask() = runTest {
        val files = Files()
        val (downloads, state) = downloads(files)
        backgroundScope.launch { downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        files.live.value = downloading(0.1f, total = 240_000_000)
        runCurrent()
        advanceTimeBy(ViewerDownloads.HINT_DELAY_MS - 1)
        assertNull(state.value.downloadHint)

        advanceTimeBy(2)
        assertEquals(DownloadHint(MESSAGE, isVideo = true, totalSize = 240_000_000), state.value.downloadHint)

        files.live.value = FileState.Ready("/tmp/video.mp4")
        runCurrent()
        downloads.finish(MESSAGE, null)
        assertNull(state.value.downloadHint)
    }

    @Test
    fun almostFinishedDownloadDoesNotFlashTheHint() = runTest {
        val files = Files()
        val (downloads, state) = downloads(files)
        backgroundScope.launch { downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        files.live.value = downloading(0.9f)
        runCurrent()
        advanceTimeBy(ViewerDownloads.HINT_DELAY_MS + 1)
        assertNull(state.value.downloadHint)
    }

    @Test
    fun cancelStopsTheDownloadTheTaskStarted() = runTest {
        val files = Files(before = FileState.Pending)
        val (downloads, state) = downloads(files)
        var prepared: PreparedMedia? = null
        val job = backgroundScope.launch { prepared = downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        files.live.value = downloading(0.2f)
        runCurrent()

        downloads.cancel(MESSAGE)
        runCurrent()
        assertTrue(job.isCancelled)
        assertNull(prepared)
        assertNull(state.value.busy[MESSAGE])
        assertEquals(listOf(FILE), files.cancelled)
    }

    @Test
    fun cancelLeavesTheDownloadOfThePlayerAlone() = runTest {
        // Video už streamuje přehrávač: zrušené kopírování mu stahování nesmí vzít.
        val files = Files(before = downloading(0.05f))
        val (downloads, state) = downloads(files)
        backgroundScope.launch { downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        runCurrent()

        downloads.cancel(MESSAGE)
        runCurrent()
        assertNull(state.value.busy[MESSAGE])
        assertTrue(files.cancelled.isEmpty())
    }

    @Test
    fun cancellationFromOutsideClearsTheButton() = runTest {
        val files = Files()
        val (downloads, state) = downloads(files)
        val job = backgroundScope.launch { downloads.prepare(MESSAGE, MediaTask.Describe, Res.string.media_save_failed) }
        runCurrent()
        assertNotNull(state.value.busy[MESSAGE])

        job.cancel()
        runCurrent()
        assertNull(state.value.busy[MESSAGE])
    }

    @Test
    fun secondTapWhileBusyDoesNothing() = runTest {
        val files = Files()
        val (downloads, _) = downloads(files)
        backgroundScope.launch { downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        runCurrent()
        assertNull(downloads.prepare(MESSAGE, MediaTask.Gallery, Res.string.media_save_failed))
    }

    @Test
    fun failedDownloadReportsAndFreesTheButton() = runTest {
        val files = Files()
        val (downloads, state) = downloads(files)
        var prepared: PreparedMedia? = PreparedMedia("", "", isVideo = false)
        backgroundScope.launch { prepared = downloads.prepare(MESSAGE, MediaTask.Copy, Res.string.media_save_failed) }
        runCurrent()
        files.live.value = FileState.Failed(UiText.Raw("x"))
        runCurrent()
        assertNull(prepared)
        assertNull(state.value.busy[MESSAGE])
        assertEquals(UiText(Res.string.media_save_failed), state.value.notice)
    }

    private companion object {
        const val MESSAGE = 7L
        const val FILE = 42
    }
}
