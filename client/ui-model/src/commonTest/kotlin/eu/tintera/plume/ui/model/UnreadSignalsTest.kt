package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Odznaky nepřečtených v řádku chatu (`unreadSignals`) — společné pro telefon a televizi. */
class UnreadSignalsTest {

    private fun chat(unread: Int = 0, mentions: Int = 0, reactions: Int = 0, muted: Boolean = false, marked: Boolean = false) = ChatSummary(
        id = 1,
        title = "Chat",
        unreadCount = unread,
        lastMessagePreview = null,
        isPinned = false,
        order = 1,
        avatarFileId = null,
        isMuted = muted,
        isMarkedAsUnread = marked,
        kind = ChatKind.Private,
        lastMessageTimestamp = null,
        presence = null,
        activity = null,
        draft = null,
    ).copy(unreadMentionCount = mentions, unreadReactionCount = reactions)

    @Test
    fun zminkaAReakceMajiVlastniZnackuPredPoctem() {
        val signals = chat(unread = 120, mentions = 1, reactions = 2).unreadSignals()
        assertEquals(listOf(UnreadMark.Reaction, UnreadMark.Mention), signals.marks)
        assertEquals(120, signals.count)
    }

    @Test
    fun ztlumenyChatTlumiJenPocetTichyRadekVsechno() {
        val muted = chat(unread = 3, mentions = 1, muted = true).unreadSignals()
        assertTrue(muted.countMuted)
        assertFalse(muted.marksMuted, "zmínka míří na uživatele, akcent drží")
        val quiet = chat(unread = 3, mentions = 1).unreadSignals(quiet = true)
        assertTrue(quiet.countMuted && quiet.marksMuted)
    }

    @Test
    fun rucneOznacenyBezPoctuJeMarkedOnly() {
        val marked = chat(marked = true).unreadSignals()
        assertTrue(marked.isEmpty)
        assertTrue(marked.markedOnly)
        assertFalse(chat(unread = 2, marked = true).unreadSignals().markedOnly, "počet stačí")
        assertTrue(chat().unreadSignals().let { it.isEmpty && !it.markedOnly })
    }
}
