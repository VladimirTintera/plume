package eu.tintera.plume.core.telegram

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveConversationTest {

    @Test
    fun pagesHistoryFromNewestAndStopsAtStart() = runTest {
        val repo = FakeConversations((1L..5L).map { testMessage(it) })
        val live = LiveConversation(CHAT, repo, pageSize = 3, logTag = "Test")
        live.subscribe(backgroundScope)

        live.loadLatest()
        assertEquals(listOf(3L, 4L, 5L), live.messages?.map { it.id })
        // Načtení stránky nic nečte — přečtené hlásí obrazovka podle toho, co je vidět.
        assertEquals(emptyList(), repo.read)
        live.markViewed(setOf(4L, 5L))
        assertEquals(listOf(4L, 5L), repo.read)

        live.loadOlder()
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), live.messages?.map { it.id })
        live.loadOlder()
        val calls = repo.historyCalls
        // Prázdná stránka = začátek chatu; další dočtení se už neptá.
        live.loadOlder()
        assertEquals(calls, repo.historyCalls)
        assertFalse(live.loadingOlder)
    }

    @Test
    fun pagesPastPageOfOwnMessages() = runTest {
        // Vlastní kanál nebo Uložené zprávy: celá stránka jsou vlastní doručené zprávy (`Sent`).
        val repo = FakeConversations((1L..6L).map { testMessage(it, outgoing = true) })
        val live = LiveConversation(CHAT, repo, pageSize = 3, logTag = "Test")
        live.subscribe(backgroundScope)

        live.loadLatest()
        live.loadOlder()
        assertEquals((1L..6L).toList(), live.messages?.map { it.id })
    }

    @Test
    fun windowPagesBothWaysAndKeepsForeignNewMessagesOut() = runTest {
        val repo = FakeConversations((1L..20L).map { testMessage(it) })
        val live = LiveConversation(CHAT, repo, pageSize = 6, logTag = "Test")
        live.subscribe(backgroundScope)
        live.loadLatest()

        assertTrue(live.loadAround(10))
        assertEquals((7L..12L).toList(), live.messages?.map { it.id })
        assertTrue(live.hasNewer)

        // Cizí nová zpráva by za oknem udělala díru; dorazí se stránkováním.
        repo.incoming.emit(testMessage(21))
        runCurrent()
        assertFalse(21L in live.messages.orEmpty().map { it.id })

        live.loadNewer()
        assertEquals((7L..16L).toList(), live.messages?.map { it.id })
        live.loadNewer()
        live.loadNewer()
        assertFalse(live.hasNewer)
        live.loadOlder()
        assertEquals((1L..20L).toList(), live.messages?.map { it.id })
    }

    /** Odeslání z okna: seznam začne od odesílané zprávy a starší se dočtou i po jejím potvrzení. */
    @Test
    fun sendingFromWindowReturnsToPresent() = runTest {
        val repo = FakeConversations((1L..20L).map { testMessage(it) })
        val live = LiveConversation(CHAT, repo, pageSize = 6, logTag = "Test")
        live.subscribe(backgroundScope)
        runCurrent()
        live.loadAround(10)

        live.add(testMessage(1_000, outgoing = true).copy(sendState = SendState.Sending))
        assertEquals(listOf(1_000L), live.messages?.map { it.id })
        assertFalse(live.hasNewer)

        repo.sent.emit(SentMessageUpdate.Succeeded(oldMessageId = 1_000, message = testMessage(21, outgoing = true)))
        runCurrent()
        live.loadOlder()
        assertEquals((15L..21L).toList(), live.messages?.map { it.id })
        assertEquals(1_000L, live.timeline.keyOf(live.messages!!.last()))
    }

    @Test
    fun confirmedMessageReplacesTemporaryId() = runTest {
        val repo = FakeConversations(listOf(testMessage(1)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test")
        live.subscribe(backgroundScope)
        live.loadLatest()
        runCurrent()
        live.add(testMessage(1_000, outgoing = true).copy(sendState = SendState.Sending))

        repo.sent.emit(SentMessageUpdate.Succeeded(oldMessageId = 1_000, message = testMessage(2, outgoing = true)))
        runCurrent()
        assertEquals(listOf(1L, 2L), live.messages?.map { it.id })
        // Klíč položky zůstává dočasný, ať fokus na televizi neodskočí.
        assertEquals(1_000L, live.timeline.keyOf(live.messages!!.last()))
    }

    @Test
    fun messageDeletedBeforeFirstPageStaysDeleted() = runTest {
        val repo = FakeConversations(listOf(testMessage(1), testMessage(2)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test")
        live.subscribe(backgroundScope)
        runCurrent()
        // Smazání doběhlo dřív než stránka historie, která zprávu ještě nese.
        repo.deleted.emit(listOf(2L))
        runCurrent()
        live.loadLatest()
        assertEquals(listOf(1L), live.messages?.map { it.id })
    }

    @Test
    fun lateNewMessageDoesNotResurrectDeletedOne() = runTest {
        val repo = FakeConversations(listOf(testMessage(1)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test")
        live.subscribe(backgroundScope)
        live.loadLatest()
        runCurrent()
        // Odběry nových a smazaných zpráv běží zvlášť; smazání se zpracovalo napřed.
        repo.deleted.emit(listOf(2L))
        runCurrent()
        repo.incoming.emit(testMessage(2))
        runCurrent()
        assertEquals(listOf(1L), live.messages?.map { it.id })
    }

    @Test
    fun editBeforeItsNewMessageIsKept() = runTest {
        val repo = FakeConversations(listOf(testMessage(1)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test")
        live.subscribe(backgroundScope)
        live.loadLatest()
        runCurrent()
        // Úprava a nová zpráva jdou různými odběry; úprava se zpracovala první.
        repo.edited.emit(testMessage(2).copy(text = "upraveno"))
        runCurrent()
        repo.incoming.emit(testMessage(2))
        runCurrent()
        assertEquals("upraveno", live.messages?.first { it.id == 2L }?.text)
    }

    @Test
    fun fetchesQuotedMessagesMissingFromHistory() = runTest {
        val repo = FakeConversations(listOf(testMessage(5).copy(replyToMessageId = 2), testMessage(6).copy(replyToMessageId = 5)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test")
        live.subscribe(backgroundScope)
        runCurrent()
        live.loadLatest()
        Snapshot.sendApplyNotifications()
        runCurrent()

        assertEquals(listOf(2L), repo.fetched)
        assertEquals(2L, live.quote(2)?.id)
        assertEquals(5L, live.quote(5)?.id)
        assertNull(live.quote(99))
    }

    private class FakeConversations(history: List<ChatMessage>) : UnimplementedConversationRepository() {
        private val all = history.sortedByDescending { it.id }
        val incoming = MutableSharedFlow<ChatMessage>()
        val sent = MutableSharedFlow<SentMessageUpdate>()
        val deleted = MutableSharedFlow<List<Long>>()
        val edited = MutableSharedFlow<ChatMessage>()
        val read = mutableListOf<Long>()
        val fetched = mutableListOf<Long>()
        var historyCalls = 0

        override suspend fun openChat(chatId: Long) = Result.success(Unit)
        /** Jako `getChatHistory`: záporný [offset] přidá tolik novějších zpráv (i tu výchozí). */
        override suspend fun history(chatId: Long, fromMessageId: Long, limit: Int, offset: Int): Result<List<ChatMessage>> {
            historyCalls++
            val newer = if (offset < 0) all.filter { it.id >= fromMessageId }.sortedBy { it.id }.take(-offset) else emptyList()
            val older = all.filter { fromMessageId == 0L || it.id < fromMessageId }
            return Result.success((newer + older).sortedByDescending { it.id }.take(limit))
        }
        override fun newMessages(chatId: Long): Flow<ChatMessage> = incoming
        override fun editedMessages(chatId: Long): Flow<ChatMessage> = edited
        override fun deletedMessages(chatId: Long): Flow<List<Long>> = deleted
        override fun interactionUpdates(chatId: Long): Flow<MessageInteractions> = emptyFlow()
        override fun sentMessageUpdates(chatId: Long): Flow<SentMessageUpdate> = sent
        override fun readOutboxUpdates(chatId: Long): Flow<Long> = emptyFlow()
        override fun accessUpdates(chatId: Long): Flow<ChatAccess> = emptyFlow()
        override suspend fun chatInfo(chatId: Long): Result<ChatInfo> = Result.failure(UnsupportedOperationException())
        override suspend fun markRead(chatId: Long, messageIds: List<Long>): Result<Unit> {
            read += messageIds
            return Result.success(Unit)
        }
        override suspend fun message(chatId: Long, messageId: Long): Result<ChatMessage> {
            fetched += messageId
            return Result.success(testMessage(messageId))
        }
    }

    private companion object {
        const val CHAT = 42L
    }
}
