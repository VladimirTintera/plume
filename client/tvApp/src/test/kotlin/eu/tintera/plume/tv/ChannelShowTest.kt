package eu.tintera.plume.tv

import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import eu.tintera.plume.ui.model.channelPosts
import eu.tintera.plume.ui.model.QueueOrder

/** Kanál jako pořad: kterým směrem jede další video podle toho, odkud se pustilo. */
class ChannelShowTest {

    private fun video(id: Long) = testMessage(id).copy(
        media = MessageMedia.Video(fileId = id.toInt(), thumbnailFileId = null, width = 1920, height = 1080, durationSeconds = 10),
    )

    // Zprávy od nejstarší: videa 1, 3, 5, mezi nimi text. Feed je od nejnovějšího (5, 4, 3, 2, 1).
    private val posts = channelPosts(listOf(video(1), testMessage(2), video(3), testMessage(4), video(5)))

    private fun ChannelShow.ids() = videos.map { it.messageId }

    @Test
    fun newestVideoPlaysIntoHistory() {
        val show = channelShow(CHAT, posts, postId = 5, hasNewer = false)
        assertEquals(QueueOrder.Older, show.order)
        assertEquals(listOf(3L, 1L), show.ids())
    }

    @Test
    fun olderVideoPlaysTowardsThePresent() {
        val show = channelShow(CHAT, posts, postId = 1, hasNewer = false)
        assertEquals(QueueOrder.Newer, show.order)
        assertEquals(listOf(3L, 5L), show.ids())
    }

    @Test
    fun newestLoadedVideoInAWindowStillGoesNewer() {
        // Okno uprostřed historie (po skoku): nad ním jsou novější příspěvky, které se dočtou.
        val show = channelShow(CHAT, posts, postId = 5, hasNewer = true)
        assertEquals(QueueOrder.Newer, show.order)
        assertEquals(emptyList(), show.ids())
    }

    @Test
    fun newestVideoBelowTextPostsCountsAsNewest() {
        val withText = channelPosts(listOf(video(1), video(3), testMessage(4), testMessage(6)))
        assertEquals(QueueOrder.Older, channelShow(CHAT, withText, postId = 3, hasNewer = false).order)
    }

    @Test
    fun orderCarriesOverToTheNextVideo() {
        val show = channelShow(CHAT, posts, postId = 1, hasNewer = false)
        val first = VideoRequest(CHAT, 1, posts.last().messages.single().media as MessageMedia.Video, "", show.videos, order = show.order)
        val next = first.next()
        assertEquals(3L, next?.messageId)
        assertEquals(QueueOrder.Newer, next?.order)
        assertEquals(5L, next?.next()?.messageId)
        assertNull(next?.next()?.next())
    }

    @Test
    fun unknownPostHasNoVideos() {
        assertEquals(emptyList(), showVideos(CHAT, posts, index = -1, order = QueueOrder.Newer))
    }

    private companion object {
        const val CHAT = 42L
    }
}
