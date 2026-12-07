package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals

class PendingEditsTest {

    private data class Row(val title: String, val preview: String? = null, val unread: Int = 0)

    @Test
    fun lastMessageProcessedBeforeTheChatIsKeptOnTheSnapshot() {
        // Startovní pořadí: `UpdateChatLastMessage` se zpracoval dřív, než se zapsal snímek
        // z `UpdateNewChat`, který poslední zprávu ještě nemá.
        val pending = PendingEdits<Long, Row>(maxKeys = 8, maxPerKey = 8)
        pending.add(1L) { it.copy(preview = "ahoj") }

        assertEquals(Row("Martin", preview = "ahoj"), pending.applyTo(1L, Row("Martin")))
    }

    @Test
    fun editsApplyInOrderAndOnlyOnce() {
        val pending = PendingEdits<Long, Row>(maxKeys = 8, maxPerKey = 8)
        pending.add(1L) { it.copy(unread = 5) }
        pending.add(1L) { it.copy(unread = 3) }

        assertEquals(3, pending.applyTo(1L, Row("a")).unread)
        assertEquals(Row("a"), pending.applyTo(1L, Row("a")))
    }

    @Test
    fun capsDropTheOldest() {
        val pending = PendingEdits<Long, Row>(maxKeys = 2, maxPerKey = 1)
        pending.add(1L) { it.copy(unread = 1) }
        pending.add(1L) { it.copy(preview = "x") }
        pending.add(2L) { it.copy(unread = 2) }
        pending.add(3L) { it.copy(unread = 3) }

        assertEquals(Row("a"), pending.applyTo(1L, Row("a")))
        assertEquals(2, pending.applyTo(2L, Row("a")).unread)
        assertEquals(3, pending.applyTo(3L, Row("a")).unread)
    }
}
