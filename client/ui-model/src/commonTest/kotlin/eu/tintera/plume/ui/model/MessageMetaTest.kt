package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageMetaTest {

    private fun sent(id: Long, state: SendState = SendState.Sent) = testMessage(id, outgoing = true).copy(sendState = state)

    @Test
    fun přečtenoJenSOdznakem() {
        val read = messageMeta(listOf(sent(5)), lastReadOutboxMessageId = 10, readBadge = false)
        assertEquals(Delivery.Read, read.delivery)
        assertNull(read.badge)
        assertEquals(Delivery.Read, messageMeta(listOf(sent(5)), 10, readBadge = true).badge)
        // Odesláno a nepřečteno se ukazuje i bez odznaku.
        assertEquals(Delivery.Sent, messageMeta(listOf(sent(11)), 10, readBadge = false).badge)
    }

    @Test
    fun albumMáNejhoršíStav() {
        val album = listOf(sent(5), sent(6, SendState.Sending), sent(7, SendState.Failed))
        assertEquals(Delivery.Failed, messageMeta(album, 10, readBadge = true).delivery)
        assertEquals(Delivery.Sending, messageMeta(album.take(2), 10, readBadge = true).delivery)
        // Část alba přečtená a část ne: odesláno.
        assertEquals(Delivery.Sent, messageMeta(listOf(sent(9), sent(11)), 10, readBadge = true).delivery)
    }

    @Test
    fun příchozíNemáStav() {
        assertNull(messageMeta(listOf(testMessage(3)), 10, readBadge = true).delivery)
    }

    @Test
    fun časUpravenoAReakceAlba() {
        val reaction = MessageReaction(emoji = "👍", count = 2, isChosen = true)
        // Reakce nese nejstarší zpráva alba (tam je drží server), i když popisek je u jiné.
        val album = listOf(
            testMessage(102, text = "").copy(isEdited = true),
            testMessage(101, text = "popisek").copy(reactions = listOf(MessageReaction(emoji = "❤", count = 1, isChosen = false))),
            testMessage(100, text = "").copy(reactions = listOf(reaction)),
        )
        val meta = messageMeta(album, null, readBadge = false)
        assertEquals(102, meta.timestamp)
        assertTrue(meta.edited)
        assertEquals(listOf(reaction), meta.reactions)
        assertFalse(messageMeta(listOf(testMessage(1)), null, readBadge = false).edited)
    }
}
