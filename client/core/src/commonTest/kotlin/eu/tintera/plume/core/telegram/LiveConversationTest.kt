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
        assertEquals(listOf(5L, 4L, 3L), repo.read)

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
    fun liveMessagesRespectAcceptsNew() = runTest {
        var accepts = true
        val repo = FakeConversations(listOf(testMessage(1)))
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test", acceptsNew = { accepts })
        live.subscribe(backgroundScope)
        live.loadLatest()
        runCurrent()

        repo.incoming.emit(testMessage(2))
        runCurrent()
        assertEquals(listOf(1L, 2L), live.messages?.map { it.id })
        assertTrue(2L in repo.read)

        accepts = false
        repo.incoming.emit(testMessage(3))
        runCurrent()
        assertEquals(listOf(1L, 2L), live.messages?.map { it.id })
    }

    @Test
    fun confirmedMessageReplacesTemporaryId() = runTest {
        val repo = FakeConversations(listOf(testMessage(1)))
        var confirmed: Pair<Long, Long>? = null
        val live = LiveConversation(CHAT, repo, pageSize = 10, logTag = "Test", onConfirmed = { old, new -> confirmed = old to new })
        live.subscribe(backgroundScope)
        live.loadLatest()
        runCurrent()
        live.upsert(testMessage(1_000, outgoing = true))

        repo.sent.emit(SentMessageUpdate.Succeeded(oldMessageId = 1_000, message = testMessage(2, outgoing = true)))
        runCurrent()
        assertEquals(listOf(1L, 2L), live.messages?.map { it.id })
        assertEquals(1_000L to 2L, confirmed)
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
        override suspend fun history(chatId: Long, fromMessageId: Long, limit: Int, offset: Int): Result<List<ChatMessage>> {
            historyCalls++
            return Result.success(all.filter { fromMessageId == 0L || it.id < fromMessageId }.take(limit))
        }
        override fun newMessages(chatId: Long): Flow<ChatMessage> = incoming
        override fun editedMessages(chatId: Long): Flow<ChatMessage> = edited
        override fun deletedMessages(chatId: Long): Flow<List<Long>> = deleted
        override fun interactionUpdates(chatId: Long): Flow<MessageInteractions> = emptyFlow()
        override fun sentMessageUpdates(chatId: Long): Flow<SentMessageUpdate> = sent
        override fun readOutboxUpdates(chatId: Long): Flow<Long> = emptyFlow()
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
