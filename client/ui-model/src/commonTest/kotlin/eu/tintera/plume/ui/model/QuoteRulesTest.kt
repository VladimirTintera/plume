package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ExternalReply
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_reply
import eu.tintera.plume.resources.quote_deleted
import eu.tintera.plume.resources.sender_you
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuoteRulesTest {

    @Test
    fun autorCitace() {
        assertEquals(UiText(Res.string.sender_you), testMessage(1, outgoing = true).quoteAuthor("Jana"))
        assertEquals(UiText.Raw("Petr"), testMessage(1).copy(senderName = "Petr").quoteAuthor("Skupina"))
        // V soukromém chatu jméno nenese zpráva, ale chat.
        assertEquals(UiText.Raw("Jana"), testMessage(1).quoteAuthor("Jana"))
        assertEquals(UiText(Res.string.conversation_reply), testMessage(1).quoteAuthor(""))
    }

    @Test
    fun úryvekMáPřednostPředCelouZprávou() {
        val quoted = testMessage(1, text = "Dlouhá zpráva. A tahle věta se citovala.")
        assertEquals(UiText.Raw("A tahle věta se citovala."), quoted.quoteLine("A tahle věta se citovala."))
        assertEquals(quoted.summaryText(), quoted.quoteLine(null))
        assertEquals(quoted.summaryText(), quoted.quoteLine(" "))
    }

    @Test
    fun citaceZHistorieDočtenáASmazaná() {
        val loaded = listOf(testMessage(5))
        val reply = { to: Long -> testMessage(10).copy(replyToMessageId = to) }
        assertEquals(5L, replyQuote(reply(5), null, loaded, emptyMap())?.id)
        assertEquals(7L, replyQuote(reply(7), null, loaded, mapOf(7L to testMessage(7)))?.id)
        // Dočíst nešla: zástupná citace, ne odpověď bez citace.
        val deleted = replyQuote(reply(8), null, loaded, mapOf(8L to null))!!
        assertTrue(deleted.isDeletedQuote)
        assertEquals(UiText(Res.string.quote_deleted), deleted.quoteAuthor("Jana"))
        assertNull(deleted.quoteLine(null))
        // Ještě se dočítá: zatím nic.
        assertNull(replyQuote(reply(9), null, loaded, emptyMap()))
    }

    @Test
    fun kořenVláknaSeNecitujeAJinýChatNeseCitaciSám() {
        val loaded = listOf(testMessage(5))
        assertNull(replyQuote(testMessage(10).copy(replyToMessageId = 5), threadRootId = 5, loaded, emptyMap()))
        val external = testMessage(11).copy(externalReply = ExternalReply(quote = testMessage(99, text = "jinde"), target = null))
        assertEquals(99L, replyQuote(external, null, loaded, emptyMap())?.id)
    }

    @Test
    fun naSmazanouCitaciSeNeskáče() {
        val reply = testMessage(10).copy(replyToMessageId = 5)
        assertEquals(5L, quoteJumpTarget(reply, testMessage(5)))
        assertNull(quoteJumpTarget(reply, deletedQuote(5)))
        assertNull(quoteJumpTarget(testMessage(11), null))
    }
}
