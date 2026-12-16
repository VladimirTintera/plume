package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.FakeChatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Historie hledaných výrazů: pravidla seznamu a zápis z hledání. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchQueryHistoryTest {

    private class MemoryHistory(var stored: List<String> = emptyList()) : SearchQueryHistory {
        override suspend fun queries(): List<String> = stored
        override suspend fun setQueries(queries: List<String>) {
            stored = queries
        }
    }

    @Test
    fun novyVyrazJdeNaZacatek() {
        assertEquals(listOf("kotlin", "jana"), withQuery(listOf("jana"), "kotlin"))
    }

    @Test
    fun stejnyVyrazSeNezdvoji() {
        // Bez ohledu na velikost písmen a mezery kolem; zůstane nová podoba.
        assertEquals(listOf("Jana", "kotlin"), withQuery(listOf("kotlin", "jana"), "  Jana "))
    }

    @Test
    fun nejstarsiVypadnou() {
        val full = (1..MAX_SEARCH_QUERIES).map { "dotaz $it" }
        val next = withQuery(full, "nový")
        assertEquals(MAX_SEARCH_QUERIES, next.size)
        assertEquals("nový", next.first())
        assertEquals("dotaz ${MAX_SEARCH_QUERIES - 1}", next.last())
    }

    @Test
    fun prazdnyDotazAHashtagSeNezapisuji() {
        assertEquals(listOf("jana"), withQuery(listOf("jana"), "   "))
        // Hashtagy vede Telegram ve vlastní sekci.
        assertEquals(listOf("jana"), withQuery(listOf("jana"), "#plume"))
    }

    @Test
    fun odebraniBezOhleduNaVelikost() {
        assertEquals(listOf("kotlin"), withoutQuery(listOf("Jana", "kotlin"), "jana"))
    }

    @Test
    fun hledaniZapiseVyrazANavrhyHoUkazou() = runTest {
        val history = MemoryHistory(listOf("jana"))
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val search = ChatSearch(FakeChatRepository(), scope, queryHistory = history)
        search.setSuggestionsWanted(true)
        advanceUntilIdle()
        assertEquals(listOf("jana"), search.state.value.queries)

        search.recordQuery("kotlin")
        advanceUntilIdle()
        assertEquals(listOf("kotlin", "jana"), history.stored)

        search.removeQuery("jana")
        advanceUntilIdle()
        assertEquals(listOf("kotlin"), search.state.value.queries)

        search.clearQueries()
        advanceUntilIdle()
        assertEquals(emptyList(), history.stored)
        assertEquals(emptyList(), search.state.value.queries)
    }

    /** Zápis výrazu během hledání nesmí hledání pustit znovu (seznam by se přeskládal). */
    @Test
    fun zapisVyrazuNehledaZnovu() = runTest {
        var searches = 0
        val repository = object : FakeChatRepository() {
            override suspend fun searchChats(query: String, onServer: Boolean): Result<List<ChatSummary>> {
                if (!onServer) searches++
                return Result.success(emptyList())
            }
        }
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val search = ChatSearch(repository, scope, queryHistory = MemoryHistory())
        search.setSuggestionsWanted(true)
        search.setQuery("jana")
        advanceUntilIdle()
        assertEquals(1, searches)

        search.recordQuery("jana")
        advanceUntilIdle()
        assertEquals(1, searches)
    }
}
