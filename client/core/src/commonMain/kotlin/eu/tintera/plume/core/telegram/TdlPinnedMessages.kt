package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageTopic
import dev.g000sha256.tdl.dto.SearchMessagesFilterPinned
import dev.g000sha256.tdl.dto.UpdateMessageIsPinned
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map


/**
 * Připnuté zprávy pro [TdlConversationRepository] ([PinActions]): jejich seznam, připnutí,
 * odepnutí jedné i všech a změny. V tématu jen připnuté z tématu.
 */
internal class TdlPinnedMessages(
    private val holder: TelegramClientHolder,
    private val converter: TdlMessageConverter,
    /** Téma skupiny, na které je konverzace zúžená, viz [TdlConversationRepository]. */
    private val forumTopicId: Int?,
    /** Téma Uložených zpráv, na které je konverzace zúžená. */
    private val savedTopicId: Long?,
    /** Vlákno přímých zpráv kanálu, na které je konverzace zúžená. */
    private val directTopicId: Long?,
    /** Téma pro čtení (i téma Uložených zpráv), `null` = celý chat. */
    private val readTopic: MessageTopic?,
) {
    private val client: TdlClient get() = holder.client

    private suspend fun Message.toChatMessage(isGroup: Boolean): ChatMessage = converter.chatMessage(this, isGroup)

    private suspend fun isGroup(chatId: Long): Boolean = converter.isGroup(chatId)

    /**
     * Připnuté zprávy přes vyhledávání s filtrem, ne `getChatPinnedMessage` — to vrací jen nejnovější.
     *
     * Vyhledávání stránkuje po stovce; víc než [MAX_PINNED_PAGES] stránek připnutých zpráv v chatu
     * nebývá a dál se nečte. Právo odepínat se zjistí z první zprávy (`canBePinned`): v chatu je
     * jedno pro všechny zprávy, takže dotaz na každou by byl zbytečný.
     */
    suspend fun pinnedMessages(chatId: Long): Result<PinnedMessages> {
        /*
         * V tématu Uložených zpráv pruh připnutých NENÍ. Připnuté v Uložených patří celému chatu:
         * server u hledání připnutých téma (`saved_peer_id`) ignoruje a TDLib výsledek nefiltruje,
         * takže zpráva připnutá v Mých poznámkách vyskočila v pruhu každého tématu. Oficiální
         * Android klient v tématu Uložených pruh nekreslí ani připnout nedovolí (`ChatActivity`,
         * `chatMode == MODE_SAVED`). Připnuté jsou vidět v Uložených jako celku.
         */
        if (savedTopicId != null) return Result.success(PinnedMessages(messages = emptyList(), canUnpin = false))
        val isGroup = isGroup(chatId)
        // Stránkování po `nextFromMessageId` (`searchPages`, Paging.kt): i s pojistkou proti
        // pokračování, které se nehne — dřív tu chyběla.
        val paged = searchPages(maxPages = MAX_PINNED_PAGES) { from ->
            client.searchChatMessages(
                chatId = chatId,
                topicId = readTopic,
                query = "",
                senderId = null,
                fromMessageId = from,
                offset = 0,
                limit = PINNED_PAGE_SIZE,
                filter = SearchMessagesFilterPinned(),
            ).toResult().map { SearchPage(it.messages.filterNotNull(), it.nextFromMessageId) }
        }
        paged.failure?.let { return Result.failure(it) }
        val found = paged.items

        val canUnpin = found.firstOrNull()
            ?.let { client.getMessageProperties(chatId = chatId, messageId = it.id).toResult().getOrNull() }
            ?.canBePinned == true

        return Result.success(
            PinnedMessages(
                // Vyhledávání vrací od nejnovější; pro jistotu se to neodvozuje z pořadí stránek.
                messages = found.distinctBy { it.id }.sortedByDescending { it.id }.map { it.toChatMessage(isGroup) },
                canUnpin = canUnpin,
            ),
        )
    }

    suspend fun unpin(chatId: Long, messageId: Long): Result<Unit> =
        client.unpinChatMessage(chatId = chatId, messageId = messageId).toResult().map { }

    suspend fun unpinAll(chatId: Long): Result<Unit> {
        // V tématu Uložených zpráv se sem nedojde: pruh připnutých tam není (viz [pinnedMessages]).
        val result = when {
            forumTopicId != null -> client.unpinAllForumTopicMessages(chatId = chatId, forumTopicId = forumTopicId)
            directTopicId != null -> client.unpinAllDirectMessagesChatTopicMessages(chatId = chatId, topicId = directTopicId)
            else -> client.unpinAllChatMessages(chatId = chatId)
        }
        return result.toResult().map { }
    }

    suspend fun pin(
        chatId: Long,
        messageId: Long,
        notify: Boolean,
        onlyForSelf: Boolean,
    ): Result<Unit> =
        client.pinChatMessage(
            chatId = chatId,
            messageId = messageId,
            disableNotification = !notify,
            onlyForSelf = onlyForSelf,
        ).toResult().map { }

    fun pinnedMessageChanges(chatId: Long): Flow<Unit> =
        holder.changes { it is UpdateMessageIsPinned && it.chatId == chatId }
}

/** Připnutých zpráv na jeden dotaz. Víc TDLib nedovolí. */
private const val PINNED_PAGE_SIZE = 100

/** Strop stránek připnutých zpráv. Pět set připnutých v jednom chatu je víc než dost. */
private const val MAX_PINNED_PAGES = 5
