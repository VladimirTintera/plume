package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_reply
import eu.tintera.plume.resources.sender_you
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
