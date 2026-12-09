package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals

/** Feed kanálu a směr pořadu z něj (dřív jen na televizi). */
class ChannelFeedTest {

    private fun video(id: Long) = testMessage(id).copy(
        media = MessageMedia.Video(fileId = id.toInt(), thumbnailFileId = null, width = 1920, height = 1080, durationSeconds = 10),
    )

    @Test
    fun postsAreNewestFirstWithAlbumsTogetherAndWithoutServiceMessages() {
        val posts = channelPosts(listOf(testMessage(1), testMessage(2, album = 5), testMessage(3, album = 5), testMessage(4).copy(isService = true)))
        assertEquals(listOf(listOf(2L, 3L), listOf(1L)), posts.map { post -> post.messages.map { it.id } })
    }

    @Test
    fun showFromTheNewestVideoGoesIntoHistory() {
        val posts = channelPosts(listOf(video(1), testMessage(2), video(3)))
        val show = channelShow(posts, postId = 3, hasNewer = false) { message, _ -> message.id }
        assertEquals(QueueOrder.Older, show.order)
        assertEquals(listOf(1L), show.videos)
    }

    @Test
    fun showFromAnOlderVideoGoesTowardsThePresent() {
        val posts = channelPosts(listOf(video(1), testMessage(2), video(3)))
        val show = channelShow(posts, postId = 1, hasNewer = false) { message, _ -> message.id }
        assertEquals(QueueOrder.Newer, show.order)
        assertEquals(listOf(3L), show.videos)
    }
}
