package eu.tintera.plume.video

import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kdy se zapisuje pozice videa (`VideoProgressRecorder`) a odkud začít (`videoStartMs`). */
class VideoProgressRecorderTest {

    private class FakeStore : VideoPositionStore {
        val records = mutableListOf<Triple<String, Long, Long>>()
        var lastSource: VideoSource? = null

        override fun of(key: String): VideoPosition? = null

        override fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?) {
            records += Triple(key, positionMs, durationMs)
            lastSource = source
        }
    }

    @Test
    fun nothingIsSavedBeforeTheVideoPlayed() {
        val store = FakeStore()
        val recorder = VideoProgressRecorder(store, key = "k", initialDurationMs = 300_000)
        recorder.onTick(positionMs = 0, durationMs = 300_000, playing = false, nowMs = 0)
        recorder.save()
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun savesAtMostEveryTenSecondsWhilePlaying() {
        val store = FakeStore()
        val recorder = VideoProgressRecorder(store, key = "k", source = { VideoSource(1, 2, 3) })
        recorder.onTick(1_000, 300_000, playing = true, nowMs = 0)
        recorder.onTick(5_000, 300_000, playing = true, nowMs = 4_000)
        assertTrue(store.records.isEmpty())
        recorder.onTick(11_000, 300_000, playing = true, nowMs = VIDEO_PROGRESS_SAVE_MS)
        assertEquals(listOf(Triple("k", 11_000L, 300_000L)), store.records)
        assertEquals(VideoSource(1, 2, 3), store.lastSource)
    }

    @Test
    fun leavingSavesTheLastTickAndEndForgets() {
        val store = FakeStore()
        val recorder = VideoProgressRecorder(store, key = "k")
        recorder.onTick(60_000, 300_000, playing = true, nowMs = 0)
        recorder.onTick(61_000, 0, playing = false, nowMs = 1_000)
        store.records.clear()
        recorder.save()
        recorder.onEnded()
        assertEquals(listOf(Triple("k", 61_000L, 300_000L), Triple("k", 300_000L, 300_000L)), store.records)
    }

    /** Pauza zapíše hned (přechod na druhé zařízení), další tiknutí bez hraní už ne. */
    @Test
    fun pauseSavesRightAway() {
        val store = FakeStore()
        val recorder = VideoProgressRecorder(store, key = "k")
        recorder.onTick(60_000, 300_000, playing = true, nowMs = 0)
        recorder.onTick(63_000, 300_000, playing = false, nowMs = 3_000)
        recorder.onTick(63_000, 300_000, playing = false, nowMs = 4_000)
        assertEquals(listOf(Triple("k", 63_000L, 300_000L)), store.records)
    }

    @Test
    fun withoutAKeyNothingIsRemembered() {
        val store = FakeStore()
        val recorder = VideoProgressRecorder(store, key = null)
        recorder.onPlaying()
        recorder.save(10_000)
        assertTrue(store.records.isEmpty())
    }

    @Test
    fun startPrefersTheLinkThenTheRememberedPositionThenTheSender() {
        assertEquals(90_000, videoStartMs(linkStartMs = 90_000, rememberedMs = 30_000, senderStartSeconds = 5))
        assertEquals(30_000, videoStartMs(linkStartMs = 0, rememberedMs = 30_000, senderStartSeconds = 5))
        assertEquals(5_000, videoStartMs(linkStartMs = 0, rememberedMs = null, senderStartSeconds = 5))
        assertEquals(30_000, resumedFromMs(linkStartMs = 0, rememberedMs = 30_000))
        assertNull(resumedFromMs(linkStartMs = 90_000, rememberedMs = 30_000))
    }
}
