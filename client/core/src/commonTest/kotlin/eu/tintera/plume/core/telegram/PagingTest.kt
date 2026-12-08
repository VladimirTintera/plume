package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Společné stránkovací smyčky v `core` (`Paging.kt`). */
class PagingTest {

    @Test
    fun čteDo404() = runTest {
        var rounds = 0
        val ok = loadUntilExhausted { if (++rounds < 3) null else TdlFailure(404, "Not Found") }
        assertTrue(ok.isSuccess)
        assertEquals(3, rounds)
        assertTrue(loadUntilExhausted { TdlFailure(500, "boom") }.isFailure)
        var capped = 0
        assertTrue(loadUntilExhausted(maxRounds = 5) { capped++; null }.isSuccess)
        assertEquals(5, capped)
    }

    @Test
    fun hledáníKončíNaNulePrázdnéStránceANehybnémPokračování() = runTest {
        val pages = mapOf(0L to SearchPage(listOf(1, 2), 10L), 10L to SearchPage(listOf(3), 0L))
        assertEquals(listOf(1, 2, 3), searchPages(maxPages = 10) { Result.success(pages.getValue(it)) }.items)
        // Pokračování se nehne: bez pojistky by se dotaz točil.
        var calls = 0
        val stuck = searchPages(maxPages = 100) { calls++; Result.success(SearchPage(listOf(calls), next = 5L)) }
        assertEquals(2, calls)
        assertEquals(listOf(1, 2), stuck.items)
    }

    @Test
    fun chybaHledáníNechá_cosePosbíralo() = runTest {
        val result = searchPages<Int>(maxPages = 10) { from ->
            if (from == 0L) Result.success(SearchPage(listOf(1), 7L)) else Result.failure(IllegalStateException("x"))
        }
        assertEquals(listOf(1), result.items)
        assertNotNull(result.failure)
    }

    @Test
    fun historieBezDuplicitAPrázdnáStránkaDvakrát() = runTest {
        // Stránky překrývají (TDLib vrací i zprávu `from`), pak prázdná dvakrát.
        val history = listOf(10L, 9L, 8L, 7L, 6L)
        var empty = 0
        val got = mutableListOf<Long>()
        val end = walkOlderHistory(
            fromMessageId = 0L, skipFrom = false, onlyLocal = false, maxMessages = 100, idOf = { it },
            page = { from -> val rest = history.filter { from == 0L || it <= from }.take(3); if (rest.size <= 1) { empty++; emptyList() } else rest },
            onPage = { got += it },
        )
        assertEquals(history, got)
        assertTrue(end.reachedEnd)
        assertEquals(6L, end.oldestMessageId)
        assertEquals(2, empty)
    }

    @Test
    fun lokálníPrázdnáStránkaJeKonecHned() = runTest {
        var calls = 0
        val end = walkOlderHistory<Long>(0L, skipFrom = false, onlyLocal = true, maxMessages = 10, idOf = { it }, page = { calls++; emptyList() }, onPage = {})
        assertEquals(1, calls)
        assertTrue(end.reachedEnd)
        assertNull(end.oldestMessageId)
    }
}
