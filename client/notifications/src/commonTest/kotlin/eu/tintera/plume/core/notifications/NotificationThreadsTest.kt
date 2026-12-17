package eu.tintera.plume.core.notifications

import eu.tintera.plume.core.telegram.ChatNotification
import eu.tintera.plume.core.telegram.NotificationRepository
import eu.tintera.plume.core.telegram.NotificationUpdate
import eu.tintera.plume.core.telegram.PushToken
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pravidla notifikací společná pro telefon i hodinky. Updaty od TDLib jdou přes skutečný
 * kolektor ([NotificationThreads.start]) jako v aplikaci.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationThreadsTest {

    private class Shown(val groupId: Int, val lines: List<String>, val silent: Boolean, val replyQuoteId: Long?, val maxNotificationId: Int?)

    private class FakeSink(private val restored: Map<Int, List<ThreadLine<Unit>>> = emptyMap()) : NotificationSink<Unit> {
        val shown = mutableListOf<Shown>()
        val cancelled = mutableListOf<Int>()
        val appended = mutableListOf<String>()

        override suspend fun show(groupId: Int, thread: NotificationThread<Unit>, silent: Boolean) {
            shown += Shown(groupId, thread.lines.map { it.text }, silent, thread.replyQuoteId, thread.maxNotificationId)
        }
        override fun cancel(groupId: Int) { cancelled += groupId }
        override fun recover(groupId: Int) = restored[groupId].orEmpty()
        override suspend fun appendToExisting(groupId: Int, text: String, silent: Boolean, replacing: String?) { appended += text }
        override fun cleared(groupIds: Set<Int>) = Unit
        override fun chatLocked(chatId: Long, groupIds: Set<Int>) = Unit
    }

    /** V testu se volá jen [updates], [hasPendingNotifications] a [isUnread]. */
    private class FakeRepository : NotificationRepository {
        val flow = MutableSharedFlow<NotificationUpdate>()
        override val updates = flow
        override val hasPendingNotifications = MutableStateFlow(false)
        var unread: Boolean? = null
        override suspend fun isUnread(chatId: Long, messageId: Long) = unread
        override suspend fun registerDevice(token: PushToken, otherUserIds: List<Long>) = TODO()
        override suspend fun processPush(payload: String) = TODO()
        override suspend fun awaitIncomingCall(timeout: Duration) = TODO()
        override suspend fun awaitDelivered(timeout: Duration) = TODO()
        override suspend fun declineCall(callId: Int, isVideo: Boolean) = TODO()
        override suspend fun dismissGroup(groupId: Int, maxNotificationId: Int) = TODO()
    }

    private fun note(id: Int, messageId: Long, text: String, time: Int = id, silent: Boolean = false, sender: String? = null, push: Boolean = false) = ChatNotification(
        groupId = GROUP, notificationId = id, messageId = messageId, chatId = CHAT, chatTitle = "Chat",
        senderName = sender, text = text, isSilent = silent, timestamp = time, avatarPath = null, chatAvatarPath = null,
        isTemporary = push,
    )

    private fun TestScope.threads(sink: FakeSink, maxLines: Int = 10, now: () -> Long = { testScheduler.currentTime }): Pair<NotificationThreads<Unit>, FakeRepository> {
        val repository = FakeRepository()
        val threads = NotificationThreads(
            scope = backgroundScope,
            sink = sink,
            maxLines = maxLines,
            replyFailedText = { "Neodesláno: $it" },
            elapsedMs = now,
            wallMs = now,
            dispatcher = StandardTestDispatcher(testScheduler),
        )
        threads.start(repository)
        testScheduler.runCurrent()
        return threads to repository
    }

    private suspend fun TestScope.emit(repository: FakeRepository, update: NotificationUpdate) {
        repository.flow.emit(update)
        testScheduler.runCurrent()
    }

    @Test
    fun linesAreSortedByTimeAndCapped() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink, maxLines = 2)
        emit(repository, NotificationUpdate.Added(listOf(note(2, 20, "druhá", time = 2), note(1, 10, "první", time = 1), note(3, 30, "třetí", time = 3))))
        assertEquals(listOf("druhá", "třetí"), sink.shown.last().lines)
    }

    /** Push nahradí dočasnou notifikaci skutečnou: odebrání a přidání téže zprávy je tiché. */
    @Test
    fun replacementOfTheSameMessageIsSilent() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe"))))
        assertFalse(sink.shown.last().silent)
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        emit(repository, NotificationUpdate.Added(listOf(note(2, 10, "skutečná"))))
        assertTrue(sink.shown.last().silent)
        assertEquals(listOf("skutečná"), sink.shown.last().lines)
        // Mezi odebráním a náhradou se prázdná notifikace nezrušila.
        advanceTimeBy(5_000)
        assertTrue(sink.cancelled.isEmpty())
    }

    @Test
    fun emptyNotificationIsCancelledOnlyAfterAWhile() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "zpráva"))))
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        assertTrue(sink.cancelled.isEmpty())
        advanceTimeBy(1_500)
        assertEquals(listOf(GROUP), sink.cancelled)
    }

    /**
     * Účet je online jinde: TDLib dočasnou notifikaci z pushe odebere hned, skutečnou pošle až
     * po 30s odkladu. Karta mezitím zůstane a náhrada ji potichu přepíše — dřív se po sekundě
     * zrušila a za půl minuty se notifikace vrátila bez upozornění.
     */
    @Test
    fun temporaryNotificationWaitsForDelayedReplacement() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe", push = true))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(30_000)
        assertTrue(sink.cancelled.isEmpty())
        emit(repository, NotificationUpdate.Added(listOf(note(2, 10, "skutečná"))))
        repository.hasPendingNotifications.value = false
        assertTrue(sink.shown.last().silent)
        assertEquals(listOf("skutečná"), sink.shown.last().lines)
        advanceTimeBy(60_000)
        assertTrue(sink.cancelled.isEmpty())
    }

    /** Zpráva přečtená jinde během odkladu: TDLib odloženou zahodí a notifikace zmizí. */
    @Test
    fun temporaryNotificationGoesWhenTdlibDropsTheDelayedOne() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe", push = true))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(10_000)
        assertTrue(sink.cancelled.isEmpty())
        repository.hasPendingNotifications.value = false
        advanceTimeBy(1_500)
        assertEquals(listOf(GROUP), sink.cancelled)
    }

    /** TDLib drží odložené jiného chatu a stav zprávy zjistit nejde: po stropu se notifikace zruší. */
    @Test
    fun temporaryNotificationWaitIsCapped() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe", push = true))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(40_000)
        assertTrue(sink.cancelled.isEmpty())
        advanceTimeBy(10_000)
        assertEquals(listOf(GROUP), sink.cancelled)
    }

    /**
     * TDLib drží odložené jiného chatu, zpráva z pushe je nepřečtená: po stropu notifikace
     * zůstane a pozdní náhrada ji potichu přepíše (karta už upozornila).
     */
    @Test
    fun unreadTemporaryNotificationOutlivesTheCap() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        repository.unread = true
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe", push = true))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(80_000)
        assertTrue(sink.cancelled.isEmpty())
        emit(repository, NotificationUpdate.Added(listOf(note(2, 10, "skutečná"))))
        assertTrue(sink.shown.last().silent)
        assertEquals(listOf("skutečná"), sink.shown.last().lines)
    }

    /** Po stropu se zpráva přečetla jinde: notifikace zmizí při další kontrole. */
    @Test
    fun temporaryNotificationGoesOnceTheMessageIsRead() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        repository.unread = true
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "z pushe", push = true))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(60_000)
        assertTrue(sink.cancelled.isEmpty())
        repository.unread = false
        advanceTimeBy(45_000)
        assertEquals(listOf(GROUP), sink.cancelled)
    }

    /** Přečtení jinde ruší skutečnou notifikaci hned, i když TDLib drží odložené jiného chatu. */
    @Test
    fun readElsewhereIsNotDelayedByPendingNotifications() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "zpráva"))))
        repository.hasPendingNotifications.value = true
        emit(repository, NotificationUpdate.Removed(GROUP, listOf(1)))
        advanceTimeBy(1_500)
        assertEquals(listOf(GROUP), sink.cancelled)
    }

    /** Ticho podle NEJNOVĚJŠÍ zprávy (hodinky dřív podle všech v dávce). */
    @Test
    fun silenceFollowsTheNewestMessage() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "tichá", time = 1, silent = true), note(2, 20, "nahlas", time = 2))))
        assertFalse(sink.shown.last().silent)
    }

    @Test
    fun linesLeftInTheBarAreRecoveredAfterProcessDeath() = runTest {
        val restored = ThreadLine<Unit>(notificationId = null, sender = null, text = "z minula", timestampMs = 0)
        val sink = FakeSink(restored = mapOf(GROUP to listOf(restored)))
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "nová", time = 1))))
        assertEquals(listOf("z minula", "nová"), sink.shown.last().lines)
    }

    @Test
    fun groupReplyQuotesTheNewestMessageAndDismissCoversAllLines() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "a", time = 1, sender = "Jana"), note(2, 20, "b", time = 2, sender = "Petr"))))
        assertEquals(20L, sink.shown.last().replyQuoteId)
        assertEquals(2, sink.shown.last().maxNotificationId)
    }

    @Test
    fun privateChatReplyDoesNotQuote() = runTest {
        val sink = FakeSink()
        val (_, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "ahoj"))))
        assertNull(sink.shown.last().replyQuoteId)
    }

    @Test
    fun failedReplyReplacesTheOwnLineAndAlerts() = runTest {
        val sink = FakeSink()
        val (threads, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "otázka"))))
        threads.ownReply(GROUP, "odpověď")
        assertTrue(sink.shown.last().silent)
        threads.ownReplyFailed(GROUP, "odpověď")
        assertEquals(listOf("otázka", "Neodesláno: odpověď"), sink.shown.last().lines)
        assertFalse(sink.shown.last().silent)
    }

    @Test
    fun replyToNotificationFromPreviousRunGoesToThePlatform() = runTest {
        val sink = FakeSink()
        val (threads, _) = threads(sink)
        threads.ownReply(GROUP, "odpověď")
        assertEquals(listOf("odpověď"), sink.appended)
    }

    /** Odhrnutá notifikace se s další zprávou nevrátí. */
    @Test
    fun dismissedLinesDoNotComeBack() = runTest {
        val sink = FakeSink()
        val (threads, repository) = threads(sink)
        emit(repository, NotificationUpdate.Added(listOf(note(1, 10, "stará"))))
        threads.dismissed(GROUP)
        emit(repository, NotificationUpdate.Added(listOf(note(2, 20, "nová", time = 2))))
        assertEquals(listOf("nová"), sink.shown.last().lines)
    }

    private companion object {
        const val GROUP = 7
        const val CHAT = 42L
    }
}

