package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.navigation.PerChatRequests
import kotlinx.coroutines.flow.StateFlow

/**
 * Požadavek odpovědět na zprávu [messageId] v chatu [chatId]. S [fromChatId] je zpráva
 * z jiného chatu („Odpovědět v jiném chatu"), jinak z [chatId].
 */
data class ReplyRequest(val chatId: Long, val messageId: Long, val fromChatId: Long? = null)

/**
 * Požadavek „připrav v konverzaci odpověď" zvenčí — z tlačítka Odpovědět v prohlížeči médií
 * a z výběru chatu „Odpovědět v jiném chatu".
 *
 * Stav, ne událost, ze stejného důvodu jako [ConversationSearchRequests]: prohlížeč se zavírá
 * a konverzace pod ním se teprve znovu skládá, takže v okamžiku ťuknutí nemusí být komu doručit.
 * ViewModel konverzace si požadavek pro svůj chat vyzvedne, jakmile ho odebírá.
 */
class ConversationReplyRequests : PerChatRequests<ReplyRequest>({ it.chatId }) {
    fun request(chatId: Long, messageId: Long, fromChatId: Long? = null) = post(ReplyRequest(chatId, messageId, fromChatId))

    private val sentReplies = PerChatRequests<ReplyRequest> { it.chatId }

    val sent: StateFlow<ReplyRequest?> = sentReplies.request

    fun replySent(chatId: Long, messageId: Long) = sentReplies.post(ReplyRequest(chatId, messageId))

    fun consumeSent(chatId: Long) = sentReplies.consume(chatId)
}
