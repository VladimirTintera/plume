package eu.tintera.plume.video

import eu.tintera.plume.core.settings.sync.OnDemandSync
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.FakeChatRepository
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.UnimplementedConversationRepository
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/** Rozkoukaná videa: jedno pravidlo pro telefon i televizi (`ContinueWatching`). */
class ContinueWatchingTest {

    private class Store(initial: List<VideoPosition>) : VideoPositionList {
        override val all = MutableStateFlow(initial)
        override fun update(transform: (List<VideoPosition>) -> List<VideoPosition>) {
            all.value = transform(all.value)
        }
        override fun of(key: String): VideoPosition? = all.value.firstOrNull { it.key == key }
        override fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?) = Unit
    }

    /** Zprávy s videem podle id; počítá dotazy, ať je vidět, že se zpráva čte jednou. */
    private class Messages(private val videos: Set<Long>) : UnimplementedConversationRepository() {
        var reads = 0
        override suspend fun message(chatId: Long, messageId: Long): Result<ChatMessage> {
            reads++
            if (messageId !in videos && messageId != NO_VIDEO) return Result.failure(IllegalStateException("smazaná"))
            val video = MessageMedia.Video(fileId = messageId.toInt(), thumbnailFileId = null, width = 1, height = 1, durationSeconds = 600)
            return Result.success(testMessage(messageId).copy(media = video.takeIf { messageId != NO_VIDEO }))
        }
    }

    private fun position(key: String, chatId: Long, messageId: Long, account: Long = ACCOUNT) =
        VideoPosition(key, positionMs = 60_000, durationMs = 600_000, source = VideoSource(account, chatId, messageId))

    private fun watching(store: Store, messages: Messages = Messages(emptySet()), locked: Set<Long>? = emptySet(), account: Long? = ACCOUNT) =
        ContinueWatching(
            store = store,
            chats = object : FakeChatRepository() {
                override val savedMessagesChatId: StateFlow<Long?> = MutableStateFlow(account)
            },
            conversations = messages,
            locked = flowOf(locked),
        )

    @Test
    fun onlyThisAccountAndNoLockedChats() = runTest {
        val store = Store(listOf(position("a", 1, 10), position("b", 2, 20), position("c", 1, 30, account = 5), VideoPosition("d", 1, 2)))
        assertEquals(listOf("a"), watching(store, locked = setOf(2L)).positions.first().map { it.key })
    }

    @Test
    fun nothingUntilAccountAndLockedChatsAreKnown() = runTest {
        val store = Store(listOf(position("a", 1, 10)))
        assertEquals(emptyList(), watching(store, locked = null).positions.first())
        assertEquals(emptyList(), watching(store, account = null).positions.first())
    }

    @Test
    fun messageIsReadOnceAndMissingOrNonVideoIsSkipped() = runTest {
        val store = Store(listOf(position("a", 1, 10), position("b", 1, 20), position("c", 1, NO_VIDEO)))
        val messages = Messages(videos = setOf(10L))
        val items = watching(store, messages).items()
        val emitted = mutableListOf<List<WatchingItem>>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            items.take(2).toList(emitted)
        }
        // Přehrávač přepíše pozici: zpráva se nečte znovu.
        store.update { list -> list.map { if (it.key == "a") it.copy(positionMs = 90_000) else it } }
        job.join()
        assertEquals(listOf("a"), emitted.last().map { it.key })
        assertEquals(90_000, emitted.last().single().position.positionMs)
        assertEquals(3, messages.reads)
    }

    @Test
    fun removedComesBackToItsPlace() = runTest {
        val store = Store(listOf(position("a", 1, 10), position("b", 1, 20), position("c", 1, 30)))
        val watching = watching(store)
        val removed = watching.remove("b")!!
        assertEquals(listOf("a", "c"), store.all.value.map { it.key })
        watching.restore(removed)
        assertEquals(listOf("a", "b", "c"), store.all.value.map { it.key })
        assertNull(watching.remove("nic"))
    }

    @Test
    fun savedMessagesAreTheAccountChat() = runTest {
        val store = Store(listOf(position("a", ACCOUNT, 10)))
        val item = watching(store, Messages(setOf(10L))).items().first().single()
        assertEquals(true, item.isSavedMessages)
    }

    @Test
    fun ownTextIsTheCaption() = runTest {
        val store = Store(listOf(position("a", 1, 10)))
        assertEquals("zpráva 10", watching(store, Messages(setOf(10L))).items().first().single().caption)
    }

    /** Video ve třetí položce alba, popisek u druhé — řádek ukáže popisek alba. */
    @Test
    fun albumCaptionComesFromTheCaptionedItem() = runTest {
        val video = MessageMedia.Video(fileId = 1, thumbnailFileId = null, width = 1, height = 1, durationSeconds = 600)
        val album = listOf(
            testMessage(9, text = "jiný příspěvek"),
            testMessage(10, text = "", album = 5).copy(media = video),
            testMessage(11, text = "Popisek alba", album = 5).copy(media = video),
            testMessage(12, text = "", album = 5).copy(media = video),
        )
        val messages = object : UnimplementedConversationRepository() {
            override suspend fun message(chatId: Long, messageId: Long) = Result.success(album.first { it.id == messageId })
            override suspend fun history(chatId: Long, fromMessageId: Long, limit: Int, offset: Int) = Result.success(album)
        }
        val store = Store(listOf(position("a", 1, 12)))
        val item = ContinueWatching(
            store = store,
            chats = object : FakeChatRepository() {
                override val savedMessagesChatId: StateFlow<Long?> = MutableStateFlow(ACCOUNT)
            },
            conversations = messages,
        ).items().first().single()
        assertEquals("Popisek alba", item.caption)
        assertEquals(12, item.messageId)
    }

    /** Otevřený seznam si říká o synchronizaci hned a pak pravidelně, dokud ho někdo sleduje. */
    @Test
    fun openListRefreshesFromOtherDevices() = runTest {
        var refreshes = 0
        val watching = ContinueWatching(
            store = Store(listOf(position("a", 1, 10))),
            chats = object : FakeChatRepository() {
                override val savedMessagesChatId: StateFlow<Long?> = MutableStateFlow(ACCOUNT)
            },
            conversations = Messages(setOf(10L)),
            sync = object : OnDemandSync {
                override suspend fun syncNow(): Boolean {
                    refreshes++
                    return true
                }
            },
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { watching.items().collect {} }
        assertEquals(1, refreshes)
        advanceTimeBy(65_000)
        assertEquals(3, refreshes)
        job.cancel()
        advanceTimeBy(65_000)
        assertEquals(3, refreshes)
    }

    private companion object {
        const val ACCOUNT = 999L
        const val NO_VIDEO = 77L
    }
}
