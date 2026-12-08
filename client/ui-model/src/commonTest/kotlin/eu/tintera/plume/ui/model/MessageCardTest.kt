package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ForwardOrigin
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageCardTest {

    private val origin = ForwardOrigin.User(userId = 5, name = "Jana")

    @Test
    fun obyčejnáZprávaHlavičkuNemá() {
        val parts = messageCardParts(testMessage(1))
        assertFalse(parts.hasHeader)
        assertTrue(parts.origins.isEmpty())
    }

    @Test
    fun přeposláníABotVPořadí() {
        val message = testMessage(1).copy(forwardOrigin = origin, viaBot = "gif")
        assertEquals(listOf(MessageOrigin.Forwarded(origin), MessageOrigin.ViaBot("gif")), message.origins())
        assertTrue(messageCardParts(message).hasHeader)
    }

    @Test
    fun citaceDáváHlavičkuKroměKořeneVlákna() {
        val reply = testMessage(1).copy(replyToMessageId = 50)
        assertTrue(messageCardParts(reply).quote)
        assertTrue(messageCardParts(reply).hasHeader)
        // Ve vlákně komentářů odpovídá kořeni skoro každý komentář; jeho citace se nekreslí.
        assertFalse(messageCardParts(reply, threadRootId = 50).hasHeader)
    }

    @Test
    fun jménoJenUPrvníZprávyBlokuACizí() {
        val incoming = testMessage(1).copy(senderName = "Jana")
        assertTrue(incoming.showsSenderName(joinsOlder = false))
        assertFalse(incoming.showsSenderName(joinsOlder = true))
        // Bez jména od core (soukromý chat, kanál) a u vlastní zprávy nic.
        assertFalse(testMessage(2).showsSenderName(joinsOlder = false))
        assertFalse(testMessage(3, outgoing = true).copy(senderName = "Já").showsSenderName(joinsOlder = false))
    }

    @Test
    fun kartaPodleNačtenéCitaceAPopisku() {
        val photo = testMessage(1, text = "")
        assertFalse(messageCardParts(photo, quoted = false).isCard(hasCaption = false))
        assertTrue(messageCardParts(photo, quoted = true).isCard(hasCaption = false))
        assertTrue(messageCardParts(photo, quoted = false).isCard(hasCaption = true))
        assertFalse(photo.hasMediaCaption())
        assertTrue(testMessage(2, text = "popisek").hasMediaCaption())
    }
}
