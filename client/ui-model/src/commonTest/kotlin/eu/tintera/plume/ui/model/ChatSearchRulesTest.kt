package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.ui.matchesQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatSearchRulesTest {

    private fun chat(id: Long) = ChatSummary(
        id = id,
        title = "Chat $id",
        unreadCount = 0,
        lastMessagePreview = null,
        isPinned = false,
        order = id,
        avatarFileId = null,
        isMuted = false,
        isMarkedAsUnread = false,
        kind = ChatKind.Private,
        lastMessageTimestamp = null,
        presence = null,
        activity = null,
        draft = null,
    )

    @Test
    fun veřejnéVýsledkyBezChatůMeziVýsledky() {
        assertEquals(listOf(3L), publicOnly(listOf(chat(2), chat(3)), listOf(chat(1), chat(2))).map { it.id })
    }

    @Test
    fun serverZaLokálnímiBezDuplicit() {
        assertEquals(listOf(1L, 2L, 3L), mergeChatResults(listOf(chat(1), chat(2)), listOf(chat(2), chat(3))).map { it.id })
    }

    @Test
    fun hledáníBezOhleduNaDiakritikuAVelikost() {
        assertTrue(matchesQuery("Kuchyňka", " kuchynka "))
        assertTrue(matchesQuery("kuchynka", "KUCHYŇKA"))
        assertFalse(matchesQuery("Obývák", "kuchyn"))
    }
}
