package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatPosition
import eu.tintera.plume.core.ui.UiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ChatListModelTest {

    private val stores = ChatStores()
    private val model = ChatListModel(stores)

    private fun main(order: Long, pinned: Boolean = false) =
        ChatPosition(list = ChatListMain(), order = order, isPinned = pinned, source = null)

    private fun archive(order: Long) = ChatPosition(list = ChatListArchive(), order = order, isPinned = false, source = null)

    /** Chat ze snímku, v hlavním seznamu na pozici [order]. */
    private fun add(id: Long, order: Long) {
        stores.fill(storedSnapshot(storedChat(id = id)))
        stores.positions.apply(PositionChange(id, listOf(main(order))))
    }

    private fun mainList(hidden: Set<Long> = emptySet()): List<ChatSummary> {
        model.refresh(hidden)
        return model.list(ChatFolder.Main)
    }

    @Test
    fun listIsSortedByOrderWithPositionFromTheFolder() {
        add(1, order = 10)
        add(2, order = 30)
        stores.positions.apply(PositionChange(3, listOf(main(20, pinned = true))))
        stores.fill(storedSnapshot(storedChat(id = 3)))

        val list = mainList()
        assertEquals(listOf(2L, 3L, 1L), list.map { it.id })
        assertTrue(list[1].isPinned)
        assertEquals(ChatFolder.Main, list[0].folder)
        assertEquals(30L, list[0].order)
    }

    @Test
    fun updateRecomposesOnlyItsChat() {
        add(1, order = 10)
        add(2, order = 20)
        val before = mainList()

        stores.lastMessage.set(1, storedMessage(id = 5, text = "nová"))
        val after = mainList()

        assertNotSame(before, after)
        assertSame(before.first { it.id == 2L }, after.first { it.id == 2L }, "nezměněný řádek zůstává touž instancí")
        assertEquals(UiText.Raw("nová"), after.first { it.id == 1L }.lastMessagePreview)
    }

    @Test
    fun changeOutsideTheFolderKeepsTheListInstance() {
        add(1, order = 10)
        stores.fill(storedSnapshot(storedChat(id = 2)))
        stores.positions.apply(PositionChange(2, listOf(archive(5))))
        val before = mainList()

        stores.unread.set(2, 7)
        stores.title.set(99, "chat, který ještě nikdo nezapsal")

        assertSame(before, mainList())
    }

    @Test
    fun updateWithoutChangeIsNoChange() {
        add(1, order = 10)
        mainList()
        assertNotNull(model.takeChats())

        stores.unread.set(1, 0)
        model.refresh(emptySet())
        assertNull(model.takeChats())
    }

    @Test
    fun removedPositionDropsTheRow() {
        add(1, order = 10)
        add(2, order = 20)
        mainList()

        stores.positions.apply(PositionChange(2, listOf(main(0))))
        assertEquals(listOf(1L), mainList().map { it.id })
    }

    @Test
    fun chatAppearsOnceItsSnapshotArrives() {
        stores.positions.apply(PositionChange(1, listOf(main(10))))
        stores.lastMessage.set(1, storedMessage(id = 5, text = "ahoj"))
        assertTrue(mainList().isEmpty())

        stores.fill(storedSnapshot(storedChat(id = 1)))
        val row = mainList().single()
        assertEquals(UiText.Raw("ahoj"), row.lastMessagePreview)
        assertEquals(5L, row.lastMessageId)
    }

    @Test
    fun lockedChatsLeaveFoldersAndHaveTheirOwnList() {
        add(1, order = 10)
        add(2, order = 20)
        stores.fill(storedSnapshot(storedChat(id = 3)))
        stores.positions.apply(PositionChange(3, listOf(archive(50))))

        assertEquals(listOf(1L), mainList(hidden = setOf(2L, 3L)).map { it.id })
        val locked = model.list(ChatFolder.Locked)
        assertEquals(listOf(2L, 3L), locked.map { it.id }, "hlavní seznam před archivem")
        assertTrue(locked.all { it.folder == ChatFolder.Locked && !it.isPinned })
        assertTrue(locked[1].isArchived)

        assertEquals(listOf(2L, 1L), mainList(hidden = emptySet()).map { it.id })
    }

    @Test
    fun archivedFlagComesFromAllPositions() {
        stores.fill(storedSnapshot(storedChat(id = 1)))
        stores.positions.apply(PositionChange(1, listOf(archive(5))))
        stores.positions.fill(1, mapOf(ChatFolder.Custom(7) to FolderPosition(order = 3, isPinned = false)))
        model.refresh(emptySet())

        val inFolder = model.list(ChatFolder.Custom(7)).single()
        assertTrue(inFolder.isArchived)
        assertEquals(ChatFolder.Custom(7), inFolder.folder)
    }

    @Test
    fun clearEmptiesEverything() {
        add(1, order = 10)
        mainList()
        model.takeChats()

        stores.clear()
        model.clear()
        model.refresh(emptySet())

        assertTrue(model.list(ChatFolder.Main).isEmpty())
        assertEquals(emptyMap(), model.takeChats())
    }
}
