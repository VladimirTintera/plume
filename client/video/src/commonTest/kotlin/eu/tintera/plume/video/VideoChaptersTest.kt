package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kapitoly z časů v popisku videa (`videoChapters`, `chapterAt`). */
class VideoChaptersTest {

    /** Entity časů tak, jak je dává TDLib: úsek textu s časem a počet sekund. */
    private fun timestamps(text: String, vararg times: Pair<String, Int>): List<MessageEntity> = times.map { (shown, seconds) ->
        MessageEntity(text.indexOf(shown), shown.length, MessageEntityType.MediaTimestamp(seconds))
    }

    @Test
    fun titlesComeFromTheRestOfTheLine() {
        val text = "Záznam přednášky\n0:00 Úvod\n2:15 – Demo aplikace\nOtázky (10:30)"
        val chapters = videoChapters(text, timestamps(text, "0:00" to 0, "2:15" to 135, "10:30" to 630), durationMs = 900_000)
        assertEquals(
            listOf(VideoChapter(0, "Úvod"), VideoChapter(135_000, "Demo aplikace"), VideoChapter(630_000, "Otázky")),
            chapters,
        )
    }

    @Test
    fun oneTimestampIsNotAnOutline() {
        val text = "Od 3:20 je to nejlepší"
        assertTrue(videoChapters(text, timestamps(text, "3:20" to 200), durationMs = 600_000).isEmpty())
    }

    @Test
    fun timesPastTheEndAndDuplicatesAreDropped() {
        val text = "0:00 Začátek\n0:30 Střed\n0:30 Znovu\n5:00 Jiné video"
        val chapters = videoChapters(text, timestamps(text, "0:00" to 0, "0:30" to 30, "5:00" to 300), durationMs = 60_000)
        assertEquals(listOf(0L, 30_000L), chapters.map { it.startMs })
    }

    @Test
    fun otherEntitiesAreIgnoredAndOrderFollowsTime() {
        val text = "1:00 Druhá\n0:00 První"
        val entities = timestamps(text, "1:00" to 60, "0:00" to 0) + MessageEntity(0, 2, MessageEntityType.Bold)
        assertEquals(listOf("První", "Druhá"), videoChapters(text, entities, durationMs = 120_000).map { it.title })
    }

    @Test
    fun chapterAtPicksTheLastStartedOne() {
        val chapters = listOf(VideoChapter(10_000, "A"), VideoChapter(60_000, "B"))
        assertNull(chapters.chapterAt(5_000))
        assertEquals("A", chapters.chapterAt(10_000)?.title)
        assertEquals("A", chapters.chapterAt(59_999)?.title)
        assertEquals("B", chapters.chapterAt(600_000)?.title)
    }

    @Test
    fun marksSkipTheStartAndNeedALength() {
        val chapters = listOf(VideoChapter(0, "A"), VideoChapter(30_000, "B"), VideoChapter(90_000, "C"))
        assertEquals(listOf(0.25f, 0.75f), chapters.marks(durationMs = 120_000))
        assertTrue(chapters.marks(durationMs = 0).isEmpty(), "bez délky není kam předěl dát")
    }

    @Test
    fun labelFallsBackToTheTime() {
        assertEquals("Demo", VideoChapter(135_000, "Demo").label)
        assertEquals("2:15", VideoChapter(135_000, "").label)
    }
}
