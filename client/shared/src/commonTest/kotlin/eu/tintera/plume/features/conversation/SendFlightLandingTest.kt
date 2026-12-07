package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Jak let odeslané zprávy přistává: citace pro start u pole (`flightQuote`) a jestli má cíl
 * bublinu (`landsOn`) — podle toho se prolíná jen obsah cíle, nebo celý.
 */
class SendFlightLandingTest {

    @Test
    fun odpovedNeseCitaciProStartLetu() {
        val quoted = testMessage(5, text = "původní")
        val state = ConversationState(
            replyingTo = quoted,
            replyQuote = ReplyQuote("úryvek", position = 0),
            info = testChatInfo(),
        )

        assertEquals(FlightQuote(message = quoted, partnerName = "Test", text = "úryvek"), state.flightQuote())
    }

    @Test
    fun bezOdpovediAniUKorenuVlaknaCitaceNeni() {
        assertNull(ConversationState().flightQuote())
        // Ve vlákně komentářů citaci kořene cílová karta nemá (`ConversationItems`).
        assertNull(ConversationState(replyingTo = testMessage(5), threadRootId = 5).flightQuote())
    }

    @Test
    fun kartaSNahledemOdkazuMaBublinu() {
        val preview = LinkPreview(
            url = "https://a.cz", siteName = "A", title = "Titulek", description = null, photo = null,
            largePhoto = false, showAboveText = false,
        )
        val message = testMessage(1000, text = "https://a.cz", outgoing = true)
            .copy(sendState = SendState.Sending, linkPreview = preview)
        val flight = MessageFlight(id = 1, text = "https://a.cz", itemKey = null)

        // Plochy karty jsou vidět hned a prolíná se jen obsah — jako u bubliny.
        assertFalse(flight.landsOn(message, threadRootId = null).targetBare)
    }
}
