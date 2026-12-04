package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.toResult

/**
 * Jméno a fotka odesílatele ve skupinovém hovoru — zprávy a reakce ve vysílání příběhu
 * ([TdlLiveStoryRepository]) i účastníci videochatu ([TdlVideoChatRepository]). Updaty téhož
 * člověka chodí pořád dokola, proto mezipaměť na klienta ([ClientCache]).
 */
internal class GroupCallSenders(holder: TelegramClientHolder) {

    class Sender(val name: String, val avatarFileId: Int?)

    private val cache = ClientCache<Long, Sender>(holder)

    /** Odesílatel [id]; `null`, když ho TDLib nevydá (nepamatuje se, zkusí se příště znovu). */
    suspend fun of(id: MessageSender): Sender? =
        cache.getOrLoad(id.plainId()) { client ->
            when (id) {
                is MessageSenderUser -> client.getUser(userId = id.userId).toResult().getOrNull()?.let { user ->
                    Sender(listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" "), user.profilePhoto?.small?.id)
                }
                is MessageSenderChat -> client.getChat(chatId = id.chatId).toResult().getOrNull()?.let { chat ->
                    Sender(chat.title, chat.photo?.small?.id)
                }
            }
        }
}
