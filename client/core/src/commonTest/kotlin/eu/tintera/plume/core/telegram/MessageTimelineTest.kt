package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Pravidla zápisu do seznamu zpráv. Odběry od TDLib (nová zpráva, úprava, smazání, potvrzení
 * odeslání) nemají mezi sebou pořadí, takže se zkouší i prohozené pořadí. Id jsou malá čísla —
 * záleží jen na pořadí.
 */
class MessageTimelineTest {

    private fun ids(timeline: MessageTimeline) = timeline.messages.map { it.id }

    private fun sending(id: Long) = testMessage(id, outgoing = true).copy(sendState = SendState.Sending)

    private val latest = MessageTimeline().withLatest(listOf(testMessage(10), testMessage(11)))
    private val window = MessageTimeline().withWindow(listOf(testMessage(10), testMessage(12), testMessage(11)))

    @Test
    fun keepsNewestFirst() {
        assertEquals(listOf(11L, 10L), ids(latest))
        assertEquals(listOf(12L, 11L, 10L), ids(latest.withNew(testMessage(12))))
    }

    @Test
    fun olderPagesStartBelowTheOldestConfirmedMessage() {
        // Vlastní kanál, Uložené zprávy: celá stránka jsou vlastní doručené zprávy (`Sent`).
        val own = MessageTimeline().withLatest(listOf(testMessage(5, outgoing = true), testMessage(6, outgoing = true)))
        assertEquals(5L, own.olderPage().from)
        assertEquals(0L, MessageTimeline().olderPage().from)
        // Odesílaná zpráva má dočasné id, od ní se číst nedá.
        assertEquals(0L, MessageTimeline().withNew(sending(99)).olderPage().from)
    }

    @Test
    fun olderPageAppendsAndEmptyPageMeansStart() {
        assertEquals(10L, latest.olderPage().from)
        val older = latest.withOlderPage(latest.olderPage(), listOf(testMessage(9), testMessage(8)))
        assertEquals(listOf(11L, 10L, 9L, 8L), ids(older))
        assertFalse(older.reachedStart)
        assertTrue(older.withOlderPage(older.olderPage(), emptyList()).reachedStart)
    }

    @Test
    fun windowReplacesListAndForgetsBothEnds() {
        assertEquals(listOf(12L, 11L, 10L), ids(window))
        assertFalse(window.reachedStart)
        assertFalse(window.reachedEnd)
        assertEquals(1, window.window)
    }

    @Test
    fun newerPageAppendsAndEndIsAPageWithNothingNewer() {
        // TDLib vrací i výchozí zprávu (12) — ta se nezdvojí.
        val request = window.newerPage()!!
        assertEquals(12L, request.from)
        val next = window.withNewerPage(request, listOf(testMessage(12), testMessage(13)))
        assertEquals(listOf(13L, 12L, 11L, 10L), ids(next))
        assertFalse(next.reachedEnd)
        assertTrue(next.withNewerPage(next.newerPage()!!, listOf(testMessage(13))).reachedEnd)
    }

    /** Stránka ze starého okna se do nového nevmíchá (mezitím skok jinam nebo odeslání). */
    @Test
    fun pageFromReplacedWindowIsDropped() {
        val moved = window.withWindow(listOf(testMessage(50), testMessage(51)))
        assertSame(moved, moved.withNewerPage(window.newerPage()!!, listOf(testMessage(13))))
        assertSame(moved, moved.withOlderPage(window.olderPage(), listOf(testMessage(9))))
    }

    /**
     * Odeslání z okna nechá v seznamu jen odesílanou zprávu a starší stránka se čte od nejnovější.
     * Potvrzení odeslání zprávě mezitím změní id — stránka se přesto použije, okno je pořád totéž.
     * Dřív se zahodila (pojistka podle id krajní zprávy) a seznam zůstal s jedinou zprávou.
     */
    @Test
    fun olderPageSurvivesConfirmationOfTheMessageItStartedFrom() {
        val sent = window.withNew(sending(99))
        val request = sent.olderPage()
        val confirmed = sent.withSent(oldId = 99, message = testMessage(20, outgoing = true))

        val paged = confirmed.withOlderPage(request, listOf(testMessage(20, outgoing = true), testMessage(12), testMessage(11)))
        assertEquals(listOf(20L, 12L, 11L), ids(paged))
        assertEquals(listOf(99L, 12L, 11L), paged.messages.map(paged::keyOf))
    }

    @Test
    fun foreignNewMessageIsNotAddedToAWindow() {
        assertEquals(listOf(12L, 11L, 10L), ids(window.withNew(testMessage(99))))
    }

    @Test
    fun ownSendingMessageBringsWindowBackToPresent() {
        val sent = window.withNew(sending(99))
        assertEquals(listOf(99L), ids(sent))
        assertTrue(sent.reachedEnd)
        assertEquals(window.window + 1, sent.window)
    }

    @Test
    fun confirmationKeepsTheItemKeyInEitherOrder() {
        val confirmed = testMessage(20, outgoing = true)
        val usual = MessageTimeline().withNew(sending(99)).withSent(oldId = 99, message = confirmed)
        // Potvrzení předběhlo rozepsanou zprávu; ta se nesmí vrátit se stejným klíčem.
        val swapped = MessageTimeline().withSent(oldId = 99, message = confirmed).withNew(sending(99)).withNew(sending(99))

        for (timeline in listOf(usual, swapped)) {
            assertEquals(listOf(20L), ids(timeline))
            assertEquals(listOf(99L), timeline.messages.map(timeline::keyOf))
        }
    }

    @Test
    fun newMessageDoesNotOverwriteWhatIsAlreadyThere() {
        val edited = testMessage(11, text = "upraveno")
        val timeline = latest.withEdited(edited).withNew(testMessage(11))
        assertEquals("upraveno", timeline.messages.first { it.id == 11L }.text)
    }

    /** Úprava doběhla dřív než nová zpráva, ke které patří: nová zpráva si ji vezme. */
    @Test
    fun earlyEditIsAppliedWhenTheMessageArrives() {
        val timeline = latest.withEdited(testMessage(12, text = "upraveno"))
        assertEquals(listOf(11L, 10L), ids(timeline))

        val arrived = timeline.withNew(testMessage(12))
        assertEquals("upraveno", arrived.messages.first().text)
        assertTrue(arrived.earlyEdits.isEmpty())
    }

    /**
     * Úprava zprávy mimo načtené okno se nevkládá: v seznamu by udělala díru a dočítání starších
     * by pokračovalo od ní (telefon ji dřív vkládal).
     */
    @Test
    fun editOfMessageOutsideTheListLeavesTheListAlone() {
        val timeline = latest.withEdited(testMessage(3, text = "stará úprava"))
        assertEquals(listOf(11L, 10L), ids(timeline))
        assertEquals(10L, timeline.olderPage().from)
    }

    @Test
    fun onlyTheLatestEarlyEditsAreKept() {
        val timeline = (100L..140L).fold(latest) { next, id -> next.withEdited(testMessage(id)) }
        assertEquals(32, timeline.earlyEdits.size)
        assertEquals(140L, timeline.earlyEdits.keys.last())
    }

    @Test
    fun deletedMessageNeverComesBack() {
        val deleted = latest.withEdited(testMessage(12)).withDeleted(listOf(11L, 12L))
        assertEquals(listOf(10L), ids(deleted))
        assertTrue(deleted.earlyEdits.isEmpty())

        assertEquals(listOf(10L), ids(deleted.withNew(testMessage(11))))
        assertEquals(listOf(10L), ids(deleted.withEdited(testMessage(11))))
        assertEquals(listOf(10L), ids(deleted.withOlderPage(deleted.olderPage(), listOf(testMessage(11)))))
        assertEquals(listOf(10L), ids(deleted.withWindow(listOf(testMessage(10), testMessage(11)))))
        assertEquals(listOf(10L), ids(deleted.withSent(oldId = 99, message = testMessage(11))))
    }

    @Test
    fun changeTouchesOnlyTheGivenMessage() {
        val changed = latest.withChanged(11) { it.copy(text = "jiný") }
        assertEquals(listOf("jiný", "zpráva 10"), changed.messages.map { it.text })
    }
}
