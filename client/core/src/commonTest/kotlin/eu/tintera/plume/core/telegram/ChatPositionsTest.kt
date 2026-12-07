package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatPosition
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateChatLastMessage
import dev.g000sha256.tdl.dto.UpdateChatPosition
import dev.g000sha256.tdl.dto.UpdateChatReadInbox
import dev.g000sha256.tdl.dto.UpdateChatRemovedFromList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatPositionsTest {

    private val chatId = 42L

    private fun main(order: Long) = ChatPosition(list = ChatListMain(), order = order, isPinned = false, source = null)

    /** Tak, jak to dělá odběr pozic v [TdlChatRepository]: updaty po sobě, v pořadí od TDLib. */
    private fun replay(start: Map<ChatFolder, FolderPosition>, vararg updates: Update) =
        updates.fold(start) { acc, update -> update.positionChange()?.let { acc.applying(it.positions) } ?: acc }

    private val inMain = mapOf<ChatFolder, FolderPosition>(ChatFolder.Main to FolderPosition(order = 100, isPinned = false))

    @Test
    fun deletedChatLeavesTheListDespiteStalePositionInLastMessageUpdate() {
        // Sekvence z TDLib `clear_dialog_message_list` při smazání s odebráním ze seznamu.
        val after = replay(
            inMain,
            UpdateChatLastMessage(chatId = chatId, lastMessage = null, positions = arrayOf(main(order = 100))),
            UpdateChatPosition(chatId = chatId, position = main(order = 0)),
        )
        assertTrue(after.isEmpty())
    }

    @Test
    fun removedFromListDropsOnlyThatFolder() {
        val both = inMain + (ChatFolder.Archive to FolderPosition(order = 5, isPinned = false))
        val after = replay(both, UpdateChatRemovedFromList(chatId = chatId, chatList = ChatListArchive()))
        assertEquals(setOf<ChatFolder>(ChatFolder.Main), after.keys)
    }

    @Test
    fun lastMessageWithoutPositionsKeepsThem() {
        val after = replay(inMain, UpdateChatLastMessage(chatId = chatId, lastMessage = null, positions = emptyArray()))
        assertEquals(inMain, after)
    }

    @Test
    fun snapshotDoesNotResurrectChatRemovedByUpdate() {
        // Seed přečetl chat ještě v hlavním seznamu, mezitím ho update odebral.
        val after = emptyMap<ChatFolder, FolderPosition>().fillingFrom(inMain, seen = setOf(ChatFolder.Main))
        assertTrue(after.isEmpty())
    }

    @Test
    fun snapshotDoesNotRollBackNewerOrder() {
        val newer = mapOf<ChatFolder, FolderPosition>(ChatFolder.Main to FolderPosition(order = 300, isPinned = false))
        assertEquals(newer, newer.fillingFrom(inMain, seen = setOf(ChatFolder.Main)))
    }

    @Test
    fun snapshotFillsFoldersNoUpdateTouched() {
        val archive = mapOf<ChatFolder, FolderPosition>(ChatFolder.Archive to FolderPosition(order = 7, isPinned = false))
        val after = inMain.fillingFrom(archive, seen = setOf(ChatFolder.Main))
        assertEquals(setOf<ChatFolder>(ChatFolder.Main, ChatFolder.Archive), after.keys)
    }

    @Test
    fun otherUpdatesCarryNoPositions() {
        assertNull(UpdateChatReadInbox(chatId = chatId, lastReadInboxMessageId = 1, unreadCount = 0).positionChange())
    }
}
