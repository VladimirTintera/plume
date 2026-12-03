package eu.tintera.plume.core.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Jednorázové požadavky ([GlobalRequests], [PerChatRequests]): kdo je smí spotřebovat. */
class OneShotRequestsTest {

    private data class Jump(val chatId: Long, val messageId: Long)

    @Test
    fun vyrizenyPozadavekZmizi() {
        val requests = GlobalRequests<String>()
        requests.post("a")

        requests.consume("a")

        assertNull(requests.request.value)
    }

    /** Než se starý vyřídil, přišel nový: spotřebování starého ho nesmaže. */
    @Test
    fun starsiPozadavekNesmazeNovejsi() {
        val requests = GlobalRequests<String>()
        requests.post("a")
        requests.post("b")

        requests.consume("a")

        assertEquals("b", requests.request.value)
    }

    @Test
    fun pozadavekProChatVyridiJenTentyzChat() {
        val requests = PerChatRequests<Jump> { it.chatId }
        requests.post(Jump(chatId = 7, messageId = 10))

        requests.consume(chatId = 3)
        assertEquals(Jump(7, 10), requests.request.value)

        requests.consume(chatId = 7)
        assertNull(requests.request.value)
    }
}
