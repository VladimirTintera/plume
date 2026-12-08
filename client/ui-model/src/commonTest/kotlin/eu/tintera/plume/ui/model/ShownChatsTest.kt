package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSponsor
import eu.tintera.plume.core.telegram.ChatSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class ShownChatsTest {

    private fun chat(id: Long, pinned: Boolean = false, sponsor: ChatSponsor? = null) = ChatSummary(
        id = id,
        title = "Chat $id",
        unreadCount = 0,
        lastMessagePreview = null,
        isPinned = pinned,
        order = id,
        avatarFileId = null,
        isMuted = false,
        isMarkedAsUnread = false,
        kind = ChatKind.Private,
        lastMessageTimestamp = null,
        presence = null,
        activity = null,
        draft = null,
        sponsor = sponsor,
    )

    private val chats = listOf(chat(1, sponsor = SPONSOR), chat(SAVED), chat(3))

    @Test
    fun telefonBezNepřipnutýchUloženýchSeSponzorem() {
        assertEquals(listOf(1L, 3L), shownChats(chats, SAVED, savedMessagesElsewhere = true, withSponsored = true).map { it.id })
        val pinnedSaved = listOf(chat(SAVED, pinned = true))
        assertEquals(listOf(SAVED), shownChats(pinnedSaved, SAVED, savedMessagesElsewhere = true, withSponsored = true).map { it.id })
    }

    @Test
    fun televizeAHodinkyUloženéVždyBezSponzora() {
        assertEquals(listOf(SAVED, 3L), shownChats(chats, SAVED, savedMessagesElsewhere = false, withSponsored = false).map { it.id })
    }

    private companion object {
        const val SAVED = 2L
        val SPONSOR = ChatSponsor.Proxy
    }
}
