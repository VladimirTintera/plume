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
    fun singleOrUnknownMessageStandsForItself() {
        assertEquals(listOf(5L), albumMemberIds(messages, 5))
        assertEquals(listOf(99L), albumMemberIds(messages, 99))
    }
}
