package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.UpdateChatTitle
import dev.g000sha256.tdl.dto.UpdateChatUnreadMentionCount
import dev.g000sha256.tdl.dto.UpdateMessageMentionRead
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UnreadCountersTest {

    @Test
    fun bothMentionUpdatesWriteTheSameCounter() {
        assertEquals(
            7L to UnreadCounter.Mentions(2),
            UpdateChatUnreadMentionCount(chatId = 7, unreadMentionCount = 2).unreadCounter(),
        )
        assertEquals(
            7L to UnreadCounter.Mentions(1),
            UpdateMessageMentionRead(chatId = 7, messageId = 10, unreadMentionCount = 1).unreadCounter(),
        )
    }

    @Test
    fun unrelatedUpdateCarriesNoCounter() {
        assertNull(UpdateChatTitle(chatId = 7, title = "x").unreadCounter())
    }
}
