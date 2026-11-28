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

    // --- Kde se hlásí „přečteno" (readBadgeItems) — skupiny z groupAlbums od nejnovější ---

    private fun outgoing(id: Long, album: Long = 0L) = testMessage(id, outgoing = true, album = album).copy(sendState = SendState.Sent)
    private fun incoming(id: Long) = testMessage(id)
    private fun badges(messages: List<eu.tintera.plume.core.telegram.ChatMessage>, revealed: Long? = null) =
        readBadgeItems(groupAlbums(messages), revealed) { it }.map { group -> group.first().id }

    @Test
    fun přečtenoHlásíNejnovějšíMojeZpráva() {
        assertEquals(listOf(3L), badges(listOf(outgoing(3), outgoing(2), incoming(1))))
    }

    @Test
    fun odpověďProtějškuOdznakSchová() {
        // Protějšek napsal PO mojí zprávě, takže ji musel přečíst — odznak nemá co dodat.
        assertEquals(emptyList(), badges(listOf(incoming(3), outgoing(2), outgoing(1))))
    }

    @Test
    fun servisníOznámeníOdznakNeschová() {
        // „X se přidal do skupiny" nedokazuje, že si někdo něco přečetl.
        val service = testMessage(3).copy(isService = true)
        assertEquals(listOf(2L), badges(listOf(service, outgoing(2), incoming(1))))
    }

    @Test
    fun bezOdchozíchZprávNehlásíNikdo() {
        assertEquals(emptyList(), badges(listOf(incoming(2), incoming(1))))
        assertEquals(emptyList(), badges(emptyList()))
    }

    @Test
    fun albumHlásíJakoCelek() {
        // Skupina alba je jedna položka; vyžádat jde přes kteroukoli jeho zprávu.
        val messages = listOf(incoming(9), outgoing(4, album = 7), outgoing(3, album = 7))
        assertEquals(listOf(4L), badges(messages.drop(1)))
        assertEquals(listOf(4L), badges(messages, revealed = 3L))
    }

    @Test
    fun vyžádanýOdznakSeUkážeIUStaršíZprávy() {
        // Automatický odznak u nejnovější zprávy zůstává, vyžádaný přibude.
        assertEquals(listOf(5L, 2L), badges(listOf(outgoing(5), outgoing(3), outgoing(2)), revealed = 2L))
    }

    @Test
    fun vyžádanýOdznakUNejnovějšíSeNezdvojí() {
        assertEquals(listOf(5L), badges(listOf(outgoing(5)), revealed = 5L))
    }

    @Test
    fun vyžádanýOdznakUCizíNeboServisníZprávyNeplatí() {
        val service = testMessage(3).copy(isService = true, isOutgoing = true)
        assertEquals(listOf(5L), badges(listOf(outgoing(5), service, incoming(2)), revealed = 2L))
        assertEquals(listOf(5L), badges(listOf(outgoing(5), service, incoming(2)), revealed = 3L))
    }
}
