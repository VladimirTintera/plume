package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fronta videí, prohlížeč, náhled chatu a odkaz na Telegram — pravidla, která má dnes televize. */
class MediaQueueTest {

    private fun video(id: Long, secret: Boolean = false, spoiler: Boolean = false) = testMessage(id, text = "").copy(
        media = MessageMedia.Video(
            fileId = id.toInt(),
            thumbnailFileId = 100 + id.toInt(),
            width = 1920,
            height = 1080,
            durationSeconds = 10,
            isSecret = secret,
            hasSpoiler = spoiler,
        ),
    )

    @Test
    fun queueSkipsDisappearingAndCoveredVideos() {
        val queue = videoQueue(listOf(video(1), video(2, secret = true), testMessage(3), video(4, spoiler = true), video(5))) { message, _ -> message.id }
        assertEquals(listOf(1L, 5L), queue)
    }

    @Test
    fun adjacentVideoSkipsPhotosBothWays() {
        // V, F, F, V, F, V — fotky mezi videi se přeskočí.
        val items = listOf(true, false, false, true, false, true)
        assertEquals(3, adjacentVideoIndex(items, from = 0, step = 1) { it })
        assertEquals(5, adjacentVideoIndex(items, from = 3, step = 1) { it })
        assertEquals(0, adjacentVideoIndex(items, from = 3, step = -1) { it })
        // Z fotky taky: nejbližší video tím směrem.
        assertEquals(3, adjacentVideoIndex(items, from = 4, step = -1) { it })
    }

    @Test
    fun adjacentVideoAtEdgeIsNull() {
        val items = listOf(false, true, false)
        assertNull(adjacentVideoIndex(items, from = 1, step = 1) { it })
        assertNull(adjacentVideoIndex(items, from = 1, step = -1) { it })
        assertNull(adjacentVideoIndex(emptyList<Boolean>(), from = 0, step = 1) { it })
    }

    @Test
    fun queueIsCapped() {
        assertEquals(MAX_VIDEO_QUEUE, videoQueue((1L..80L).map(::video)) { message, _ -> message.id }.size)
    }

    @Test
    fun viewerTakesCoveredButNotDisappearingMedia() {
        assertTrue(video(1, spoiler = true).isViewerMedia)
        assertFalse(video(2, secret = true).isViewerMedia)
        assertFalse(testMessage(3).isViewerMedia)
    }

    @Test
    fun previewShowsLastTextsAndAnUncoveredBackdrop() {
        val history = listOf(video(1), testMessage(2), testMessage(3), video(4, spoiler = true), testMessage(5), testMessage(6), testMessage(7))
        val preview = chatPreviewOf(chatId = 9, history = history.shuffled())
        assertEquals(listOf(3L, 5L, 6L, 7L), preview.messages.map { it.id })
        // Video 4 má spoiler, pozadí dá starší video 1 (jeho náhled).
        assertEquals(101, preview.backdropFileId)
        assertEquals(7L, preview.newestMessageId)
    }

    @Test
    fun telegramLinkIsTheFirstTelegramTarget() {
        val entities = listOf(
            MessageEntity(0, 5, MessageEntityType.Link("https://example.com")),
            MessageEntity(6, 5, MessageEntityType.Mention("plume")),
            MessageEntity(12, 5, MessageEntityType.Link("https://t.me/other")),
        )
        assertEquals("https://t.me/plume", telegramLinkOf(entities))
        assertNull(telegramLinkOf(entities.take(1)))
    }
}
