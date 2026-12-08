package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals

class AlbumMembersTest {

    private val messages = listOf(testMessage(1), testMessage(2, album = 7), testMessage(3, album = 7), testMessage(4, album = 7), testMessage(5))

    @Test
    fun albumMessageStandsForTheWholeAlbum() {
        assertEquals(listOf(2L, 3L, 4L), albumMemberIds(messages, 3))
    }

    @Test
    fun primaryIsTheCaptionedMessageElseTheOldest() {
        val captioned = listOf(testMessage(12, text = ""), testMessage(11, text = "popisek"), testMessage(10, text = ""))
        assertEquals(11L, albumPrimary(captioned).id)
        assertEquals(11L, albumPrimary(captioned.asReversed()).id)
        val bare = listOf(testMessage(21, text = " "), testMessage(20, text = ""))
        assertEquals(20L, albumPrimary(bare).id)
        assertEquals(5L, albumPrimary(listOf(testMessage(5))).id)
    }

    @Test
    fun reactionsBelongToTheOldestMessageOfTheAlbum() {
        val album = listOf(testMessage(12, text = ""), testMessage(11, text = "popisek"), testMessage(10, text = ""))
        assertEquals(10L, albumReactionMessage(album).id)
        assertEquals(2L, reactionTargetId(messages, 3))
        assertEquals(5L, reactionTargetId(messages, 5))
        assertEquals(99L, reactionTargetId(messages, 99))
    }

    @Test
    fun singleOrUnknownMessageStandsForItself() {
        assertEquals(listOf(5L), albumMemberIds(messages, 5))
        assertEquals(listOf(99L), albumMemberIds(messages, 99))
    }
}
