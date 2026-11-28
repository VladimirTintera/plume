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
}
