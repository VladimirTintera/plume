package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals

/** Dopočet nepřečtených v tématu, které server vede jako nečtené (hranice 0, počet 0). */
class TopicUnreadTest {

    private fun incoming(id: Long) = TopicHistoryEntry(id, isOutgoing = false)
    private fun outgoing(id: Long) = TopicHistoryEntry(id, isOutgoing = true)

    /** Případ z emulátoru: tři zprávy od druhého účtu za hranicí chatu, starší už přečtené. */
    @Test
    fun prichoziZpravyZaHraniciChatuSePocitaji() {
        val history = listOf(incoming(8), incoming(7), incoming(6), incoming(3), incoming(2))
        assertEquals(TopicReadState(lastReadInboxMessageId = 5, unreadCount = 3), unreadSince(history, chatReadUpTo = 5))
    }

    /** Kdo v tématu napsal, viděl, na co odpovídá — starší příchozí se nepočítají. */
    @Test
    fun vlastniZpravaJeHranice() {
        val history = listOf(incoming(12), incoming(11), outgoing(10), incoming(9), incoming(8))
        assertEquals(TopicReadState(lastReadInboxMessageId = 10, unreadCount = 2), unreadSince(history, chatReadUpTo = 5))
    }

    @Test
    fun vsechnoPrectenePodleChatu() {
        val history = listOf(incoming(4), incoming(3))
        assertEquals(TopicReadState(lastReadInboxMessageId = 5, unreadCount = 0), unreadSince(history, chatReadUpTo = 5))
    }

    /** Chat nikdy nečtený: nepřečtené je všechno příchozí, co se prošlo. */
    @Test
    fun bezHraniceChatuJeNeprectenoVse() {
        val history = listOf(incoming(3), incoming(2), incoming(1))
        assertEquals(TopicReadState(lastReadInboxMessageId = 0, unreadCount = 3), unreadSince(history, chatReadUpTo = 0))
    }

    @Test
    fun prazdnaHistorie() {
        assertEquals(TopicReadState(lastReadInboxMessageId = 7, unreadCount = 0), unreadSince(emptyList(), chatReadUpTo = 7))
    }
}
