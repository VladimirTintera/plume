package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ReplyQuote
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Citace letu odeslané odpovědi (`flightQuote`): start u pole kreslí pás citace jen tehdy, když
 * ho bude mít i cílová karta — jinak by se pás za letu přebarvoval opačným směrem.
 */
class SendFlightQuoteTest {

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
}
