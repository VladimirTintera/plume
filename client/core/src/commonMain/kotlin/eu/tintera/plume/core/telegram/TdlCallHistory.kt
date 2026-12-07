package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageCall
import dev.g000sha256.tdl.dto.MessageGroupCall
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/**
 * Historie hovorů pro [TdlChatRepository]: stránky zpráv o hovorech napříč chaty a jejich mazání.
 * Chaty skládá [summariesFor].
 */
internal class TdlCallHistory(
    private val holder: TelegramClientHolder,
    private val logger: Logger,
    /** Chaty podle id, bez zamčených (`TdlChatRepository.summariesFor`). */
    private val summariesFor: suspend (LongArray) -> List<ChatSummary>,
) {
    private val client: TdlClient get() = holder.client

    /**
     * Zprávy o hovorech napříč chaty. Jména a fotky chatů se dočtou lokálně ([summariesFor]); hovor
     * z chatu, který TDLib nezná, ze stránky vypadne. Zpátky jde volat jen protějšku soukromého
     * chatu — jeho id je id uživatele.
     */
    suspend fun callHistory(offset: String, onlyMissed: Boolean): Result<CallHistoryPage> =
        client.searchCallMessages(offset = offset, limit = CALL_HISTORY_PAGE, onlyMissed = onlyMissed).toResult()
            .onFailure { logger.w(it) { "Historii hovorů se nepodařilo načíst." } }
            .map { found ->
                val messages = found.messages.filterNotNull()
                val chats = summariesFor(messages.map { it.chatId }.distinct().toLongArray()).associateBy { it.id }
                val entries = messages.mapNotNull { message ->
                    val chat = chats[message.chatId] ?: return@mapNotNull null
                    when (val content = message.content) {
                        is MessageCall -> CallHistoryEntry(
                            chat = chat,
                            messageId = message.id,
                            outcome = content.outcome(message.isOutgoing),
                            isVideo = content.isVideo,
                            durationSeconds = content.duration,
                            isGroup = false,
                            date = message.date,
                            callUserId = chat.id.takeIf { chat.kind == ChatKind.Private },
                        )
                        is MessageGroupCall -> CallHistoryEntry(
                            chat = chat,
                            messageId = message.id,
                            outcome = content.outcome(message.isOutgoing),
                            isVideo = content.isVideo,
                            durationSeconds = content.duration,
                            isGroup = true,
                            date = message.date,
                            callUserId = null,
                        )
                        else -> null
                    }
                }
                CallHistoryPage(entries, found.nextOffset)
            }

    suspend fun deleteCallHistory(revoke: Boolean): Result<Unit> =
        client.deleteAllCallMessages(revoke = revoke).toResult().map { }
            .onFailure { logger.w(it) { "Historii hovorů se nepodařilo smazat." } }

    suspend fun deleteCallEntries(chatId: Long, messageIds: List<Long>, revoke: Boolean): Result<Unit> =
        client.deleteMessages(chatId = chatId, messageIds = messageIds.toLongArray(), revoke = revoke).toResult().map { }
            .onFailure { logger.w(it) { "Hovory ${messageIds} v chatu $chatId se nepodařilo smazat." } }
}

/** Kolik hovorů se čte naráz; TDLib jich vrátí, kolik uzná za vhodné (do stovky). */
private const val CALL_HISTORY_PAGE = 50
