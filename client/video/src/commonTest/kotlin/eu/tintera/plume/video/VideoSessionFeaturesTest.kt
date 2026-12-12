package eu.tintera.plume.video

import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.UnimplementedConversationRepository
import eu.tintera.plume.core.telegram.VideoStoryboard
import eu.tintera.plume.core.telegram.testMessage
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Funkce session z kroku 3 návrhu: rychlost, ovládání, kapitoly, storyboard, čas z odkazu. */
class VideoSessionFeaturesTest {

    private fun TestScope.playing(h: Harness, atMs: Long = 0) {
        h.files.of(ORIGINAL_ID).value = FileState.Ready("/video.mp4")
        runCurrent()
        h.playAt(atMs)
        runCurrent()
    }

    @Test
    fun rememberedSpeedAppliesAndCyclesForTheNextVideosToo() = runTest {
        val store = MemoryVideoSpeedStore(VoiceSpeed.Normal)
        val h = harness(speed = store)
        assertEquals(1f, h.engine.speed)

        h.session.dispatch(VideoAction.CycleSpeed)
        assertEquals(VoiceSpeed.Fast, h.session.state.value.speed)
        assertEquals(1.5f, h.engine.speed)
        assertEquals(VoiceSpeed.Fast, store.speed.value)

        // Za nejrychlejší zase normální; o stupeň klávesou na kraji zůstane.
        h.session.dispatch(VideoAction.SetSpeed(VoiceSpeed.Double))
        h.session.dispatch(VideoAction.CycleSpeed)
        assertEquals(VoiceSpeed.Normal, h.session.state.value.speed)
        h.session.dispatch(VideoAction.StepSpeed(faster = false))
        assertEquals(VoiceSpeed.Normal, h.session.state.value.speed)
    }

    @Test
    fun speedChangedElsewhereIsFollowed() = runTest {
        val store = MemoryVideoSpeedStore(VoiceSpeed.Normal)
        val h = harness(speed = store)
        store.set(VoiceSpeed.Double)
        runCurrent()
        assertEquals(2f, h.engine.speed)
        assertEquals(VoiceSpeed.Double, h.session.state.value.speed)
    }

    @Test
    fun speedChosenDuringBoostAppliesOnRelease() = runTest {
        val h = harness(speed = MemoryVideoSpeedStore(VoiceSpeed.Normal))
        h.session.dispatch(VideoAction.Boost(held = true))
        h.session.dispatch(VideoAction.SetSpeed(VoiceSpeed.Fast))
        assertEquals(2f, h.engine.speed)

        h.session.dispatch(VideoAction.Boost(held = false))
        assertEquals(1.5f, h.engine.speed)
    }

    @Test
    fun controlsHideWhilePlayingAndComeBackOnTouch() = runTest {
        val h = harness()
        assertTrue(h.session.state.value.controlsVisible)
        playing(h)
        assertTrue(h.session.state.value.controlsVisible)

        advanceTimeBy(VideoTimings.Default.controlsHideMs + 1)
        assertFalse(h.session.state.value.controlsVisible)

        h.session.dispatch(VideoAction.ShowControls)
        assertTrue(h.session.state.value.controlsVisible)
        advanceTimeBy(VideoTimings.Default.controlsHideMs + 1)
        assertFalse(h.session.state.value.controlsVisible)
    }

    @Test
    fun pauseScrubAndHoldKeepControlsVisible() = runTest {
        val h = harness()
        playing(h)
        h.engine.emit { it.copy(phase = EnginePhase.Paused, playWhenReady = false) }
        advanceTimeBy(VideoTimings.Default.controlsHideMs * 3)
        assertTrue(h.session.state.value.controlsVisible)

        h.playAt(10_000)
        runCurrent()
        h.session.dispatch(VideoAction.HoldControls(held = true))
        advanceTimeBy(VideoTimings.Default.controlsHideMs * 3)
        assertTrue(h.session.state.value.controlsVisible)

        // Konec držení nechá ovládání ještě chvíli vidět, pak zmizí.
        h.session.dispatch(VideoAction.HoldControls(held = false))
        assertTrue(h.session.state.value.controlsVisible)
        advanceTimeBy(VideoTimings.Default.controlsHideMs + 1)
        assertFalse(h.session.state.value.controlsVisible)

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true)))
        advanceTimeBy(VideoTimings.Default.controlsHideMs + 1)
        assertTrue(h.session.state.value.controlsVisible)
    }

    @Test
    fun hideControlsHidesAtOnceButNotOverAPause() = runTest {
        val h = harness()
        playing(h)
        h.session.dispatch(VideoAction.HideControls)
        assertFalse(h.session.state.value.controlsVisible)

        h.engine.emit { it.copy(phase = EnginePhase.Paused, playWhenReady = false) }
        runCurrent()
        h.session.dispatch(VideoAction.HideControls)
        assertTrue(h.session.state.value.controlsVisible)
    }

    @Test
    fun chaptersComeFromTheCaptionAndFollowPositionAndScrub() = runTest {
        val text = "0:00 Úvod\n2:00 Hlavní část\n5:00 Závěr"
        val h = harness(conversations = messages(captioned(text, "0:00" to 0, "2:00" to 120, "5:00" to 300)))
        playing(h, atMs = 150_000)
        runCurrent()

        assertEquals(listOf("Úvod", "Hlavní část", "Závěr"), h.session.state.value.chapters.map { it.title })
        assertEquals("Hlavní část", h.session.progress.value.chapter?.title)

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.ToTenth(6)))
        assertEquals("Závěr", h.session.state.value.scrub?.chapter?.title)
    }

    @Test
    fun storyboardIsReadAndGivesTheFrameUnderTheScrubTarget() = runTest {
        val board = VideoStoryboard(imageFileId = 20, mapFileId = 21, tileWidth = 160, tileHeight = 90)
        val h = harness(video = video(storyboard = board), readText = { "file=mtproto:1\n0,0,0\n60,160,0\n120,320,0" })
        assertNull(h.session.state.value.storyboard)
        h.files.of(21).value = FileState.Ready("/map.txt")
        playing(h, atMs = 0)

        val tiles = h.session.state.value.storyboard
        assertEquals(3, tiles?.frames?.size)
        assertEquals(20, tiles?.imageFileId)

        h.session.dispatch(VideoAction.Scrub(ScrubEvent.Step(forward = true)))
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.ToTenth(0)))
        assertEquals(StoryboardFrame(0, 0, 0), h.session.state.value.scrub?.frame)
        h.session.dispatch(VideoAction.Scrub(ScrubEvent.ToTenth(1)))
        assertEquals(StoryboardFrame(60_000, 160, 0), h.session.state.value.scrub?.frame)
    }

    @Test
    fun unreadableStoryboardMeansNone() = runTest {
        val board = VideoStoryboard(imageFileId = 20, mapFileId = 21, tileWidth = 160, tileHeight = 90)
        val h = harness(video = video(storyboard = board), readText = { error("disk") })
        h.files.of(21).value = FileState.Ready("/map.txt")
        playing(h)
        assertNull(h.session.state.value.storyboard)
    }

    @Test
    fun remainingTimeCountsWithTheSpeed() = runTest {
        val h = harness(speed = MemoryVideoSpeedStore(VoiceSpeed.Double))
        playing(h, atMs = 0)
        assertEquals(DURATION_MS / 2, h.session.progress.value.remainingMs)
    }

    @Test
    fun endsAtIsNowPlusTheRemainingTime() {
        assertEquals(1_000_090L, VideoProgress(positionMs = 30_000, durationMs = 120_000, remainingMs = 90_000).endsAtEpochSeconds(nowMs = 1_000_000_000))
        assertNull(VideoProgress(durationMs = 30_000).endsAtEpochSeconds(nowMs = 1_000_000_000), "krátké video konec neukazuje")
    }

    @Test
    fun linkTimeWinsOverTheRememberedPositionWithoutTheHint() = runTest {
        val h = harness(remembered = mapOf(KEY to 30_000L), linkStartMs = 90_000)
        playing(h, atMs = 90_000)
        assertEquals(listOf(90_000L), h.engine.seeks)
        assertNull(h.session.state.value.resumedFromMs)
    }

    private fun messages(message: ChatMessage) = object : UnimplementedConversationRepository() {
        override suspend fun message(chatId: Long, messageId: Long): Result<ChatMessage> = Result.success(message)
    }

    private fun captioned(text: String, vararg stamps: Pair<String, Int>) = testMessage(2, text).copy(
        entities = stamps.map { (shown, seconds) -> MessageEntity(text.indexOf(shown), shown.length, MessageEntityType.MediaTimestamp(seconds)) },
    )
}
