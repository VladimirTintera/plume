package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ArchiveUnread
import eu.tintera.plume.core.telegram.ChatFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UnreadRulesTest {

    @Test
    fun folderCountsOnlyUnmutedChats() {
        assertEquals(FolderUnreadBadge(2, muted = false), folderUnreadBadge(ArchiveUnread(chats = 5, unmutedChats = 2), ChatFolder.Custom(1)))
    }

    @Test
    fun archiveCountsAllChatsAndIsMutedWhenAllAreMuted() {
        assertEquals(FolderUnreadBadge(5, muted = true), folderUnreadBadge(ArchiveUnread(chats = 5, unmutedChats = 0), ChatFolder.Archive))
        assertEquals(FolderUnreadBadge(5, muted = false), folderUnreadBadge(ArchiveUnread(chats = 5, unmutedChats = 1), ChatFolder.Archive))
    }

    @Test
    fun totalIsKnownOnlyWhenEveryAccountKnowsIt() {
        assertEquals(7, totalUnread(listOf(3, 4)))
        assertNull(totalUnread(listOf(3, null)))
    }

    /** Každý účet hlásí svůj počet zvlášť; odznak je součet, ne poslední zapsaný. */
    @Test
    fun totalsSumAccountsInsteadOfLastWriterWins() {
        val totals = UnreadTotals()
        assertEquals(3, totals.set("0", 3))
        assertEquals(7, totals.set("vt", 4))
        assertEquals(5, totals.set("0", 1))
    }
}
