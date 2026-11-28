package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageRulesTest {

    private fun sent(id: Long, state: SendState = SendState.Sent) = testMessage(id, outgoing = true).copy(sendState = state)

    @Test
    fun bezUkazatelePřečteníNeníStavOdeslanéZnámý() {
        // Hodinky začínaly s ukazatelem 0: jedna fajfka a po chvíli dvě.
        assertNull(sent(10).delivery(lastReadOutboxMessageId = null))
        assertEquals(Delivery.Sending, sent(10, SendState.Sending).delivery(null))
        assertEquals(Delivery.Failed, sent(10, SendState.Failed).delivery(null))
    }

    @Test
    fun přečtenoPodleUkazatele() {
        assertEquals(Delivery.Read, sent(10).delivery(10))
        assertEquals(Delivery.Sent, sent(11).delivery(10))
        assertNull(testMessage(5).delivery(10))
    }

    @Test
    fun blokKončíPoHodině() {
        val older = testMessage(1_000_000)
        assertTrue(older.copy(id = 2, timestamp = older.timestamp + 10 * 60).continuesBlockOf(older))
        assertFalse(older.copy(id = 2, timestamp = older.timestamp + TIME_DIVIDER_GAP_SECONDS).continuesBlockOf(older))
        assertFalse(older.copy(id = 2, timestamp = older.timestamp + 60, isService = true).continuesBlockOf(older))
        assertFalse(older.copy(id = 2, timestamp = older.timestamp + 60, isOutgoing = true).continuesBlockOf(older))
        assertFalse(null.continuesBlockOf(older))
    }

    @Test
    fun délkaSHodinami() {
        assertEquals("0:07", formatDuration(7))
        assertEquals("12:05", formatDuration(725))
        assertEquals("1:02:03", formatDuration(3723))
        assertEquals("0:00", formatDuration(-5))
    }

    @Test
    fun přepnutíReakce() {
        val reactions = listOf(MessageReaction("👍", count = 2, isChosen = false))
        assertEquals(listOf(MessageReaction("👍", 3, true)), reactions.toggled("👍", add = true))
        assertEquals(reactions + MessageReaction("🔥", 1, true), reactions.toggled("🔥", add = true))
        assertEquals(emptyList(), listOf(MessageReaction("👍", 1, true)).toggled("👍", add = false))
        assertEquals(listOf(MessageReaction("👍", 1, false)), reactions.toggled("👍", add = false))
    }

    @Test
    fun spoilerSeMaskujeKroměMezer() {
        val entities = listOf(MessageEntity(offset = 3, length = 6, type = MessageEntityType.Spoiler))
        assertEquals("Je ▒▒ ▒▒▒ dnes", maskSpoilers("Je to tam dnes", entities))
        assertEquals("bez", maskSpoilers("bez", emptyList()))
    }

    @Test
    fun řádekZprávyJeJedenŘádekSeSpoileremZamaskovaným() {
        val message = testMessage(1, text = "Ahoj\n\n  tajné").copy(
            entities = listOf(MessageEntity(offset = 8, length = 5, type = MessageEntityType.Spoiler)),
        )
        assertEquals(UiText.Raw("Ahoj ▒▒▒▒▒"), message.summaryText())
    }
}
