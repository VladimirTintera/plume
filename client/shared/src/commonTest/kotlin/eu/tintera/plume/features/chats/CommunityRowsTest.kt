package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.CollapsedCommunity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sbalené komunity v seznamu chatů ([collapseCommunities]). */
class CommunityRowsTest {

    private fun chat(id: Long, unread: Int = 0, pinned: Boolean = false, muted: Boolean = false) = ChatSummary(
        id = id,
        title = "Chat $id",
        unreadCount = unread,
        lastMessagePreview = null,
        isPinned = pinned,
        order = 0,
        avatarFileId = null,
        isMuted = muted,
        isMarkedAsUnread = false,
        kind = ChatKind.Group,
        lastMessageTimestamp = null,
        presence = null,
        activity = null,
        draft = null,
    )

    private val community = CollapsedCommunity(id = 7, name = "Komunita", photoFileId = 3, chatIds = setOf(2, 4))

    @Test
    fun chatyKomunityNahradiJednaPolozkaNaMisteNejvyssiho() {
        val result = collapseCommunities(listOf(chat(1), chat(2, unread = 3), chat(3), chat(4, unread = 2)), mapOf(7L to community))
        assertEquals(listOf(1L, communityRowId(7), 3L), result.map { it.id })
        val row = result[1]
        assertEquals("Komunita", row.title)
        assertEquals(5, row.unreadCount)
        // Náhled je z nejvýš položeného chatu, s jeho názvem místo odesílatele.
        assertEquals("Chat 2", row.lastMessageSender)
        assertEquals(community, row.community)
        assertEquals(3, row.avatarFileId)
    }

    @Test
    fun pripnutyChatPripneKomunituAZtlumenaJeJenCela() {
        val result = collapseCommunities(listOf(chat(4, pinned = true, muted = true), chat(2, muted = false)), mapOf(7L to community))
        val row = result.single()
        assertTrue(row.isPinned)
        assertFalse(row.isMuted)
    }

    @Test
    fun bezSbalenychKomunitSeNicNemeni() {
        val chats = listOf(chat(1), chat(2))
        assertEquals(chats, collapseCommunities(chats, emptyMap()))
        assertNull(collapseCommunities(chats, mapOf(7L to community.copy(chatIds = setOf(9)))).firstOrNull { it.community != null })
    }

    @Test
    fun umeleIdSeSChatemNeplete() {
        assertTrue(communityRowId(1) < -1_000_000_000_000_000L)
    }
}
