package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.PinnedMessages
import eu.tintera.plume.core.telegram.UnimplementedConversationRepository
import eu.tintera.plume.core.telegram.testMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationPinnedTest {

    private class FakeRepository(
        var pinned: List<ChatMessage>,
        private val unpinResult: Result<Unit> = Result.success(Unit),
    ) : UnimplementedConversationRepository() {
        val repinned = mutableListOf<Long>()

        override suspend fun pinnedMessages(chatId: Long): Result<PinnedMessages> =
            Result.success(PinnedMessages(messages = pinned, canUnpin = true))

        override suspend fun unpin(chatId: Long, messageId: Long): Result<Unit> = unpinResult

        override suspend fun unpinAll(chatId: Long): Result<Unit> = unpinResult

        override suspend fun pin(chatId: Long, messageId: Long, notify: Boolean, onlyForSelf: Boolean): Result<Unit> {
            repinned += messageId
            return Result.success(Unit)
        }
    }

    private val state = testState()

    private fun pinnedBar(scope: CoroutineScope, repository: FakeRepository) =
        ConversationPinned(TEST_CHAT, state, scope, repository, testLogger)

    private fun showPinned(vararg ids: Long) {
        state.update { it.copy(pinned = ids.map { id -> testMessage(id) }) }
    }

    @Test
    fun odepnutaZmiziHnedAPakNabidneVratit() = runTest {
        val bar = pinnedBar(this, FakeRepository(emptyList()))
        showPinned(5, 6)

        bar.unpin(testMessage(5))
        assertEquals(listOf(6L), state.value.pinned.map { it.id })
        advanceUntilIdle()

        assertEquals(5L, state.value.unpinned?.id)
        bar.consumeUnpinned()
        assertNull(state.value.unpinned)
    }

    @Test
    fun priSelhaniSeSeznamPrectezNovuAZpravaSeVrati() = runTest {
        val repository = FakeRepository(
            pinned = listOf(testMessage(5), testMessage(6)),
            unpinResult = Result.failure(IllegalStateException("test")),
        )
        val bar = pinnedBar(this, repository)
        showPinned(5, 6)

        bar.unpin(testMessage(5))
        advanceUntilIdle()

        assertEquals(listOf(5L, 6L), state.value.pinned.map { it.id })
        assertNotNull(state.value.error)
        assertNull(state.value.unpinned)
    }

    @Test
    fun odepnutiVsechVyprazdniPruhHned() = runTest {
        val bar = pinnedBar(this, FakeRepository(emptyList()))
        showPinned(5, 6)

        bar.unpinAll()

        assertEquals(emptyList(), state.value.pinned)
    }

    @Test
    fun vratitZpravuZnovuPripne() = runTest {
        val repository = FakeRepository(emptyList())
        val bar = pinnedBar(this, repository)

        bar.undoUnpin(testMessage(5))
        advanceUntilIdle()

        assertEquals(listOf(5L), repository.repinned)
    }
}
