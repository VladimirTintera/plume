package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.navigation.PerChatRequests

/** Požadavek dát do pole chatu [chatId] inline dotaz `@bot query`. */
data class InlineQueryRequest(val chatId: Long, val bot: String, val query: String)

/**
 * Inline dotaz z tlačítka bota do chatu, který si uživatel vybral (`switchInline`).
 *
 * Stav, ne událost, jako [ConversationReplyRequests]: vybraná konverzace se teprve skládá, a i když
 * už otevřená je, dotaz musí počkat na obnovení konceptu — jinak by ho koncept přepsal.
 */
class InlineQueryRequests : PerChatRequests<InlineQueryRequest>({ it.chatId }) {
    fun request(chatId: Long, bot: String, query: String) = post(InlineQueryRequest(chatId, bot, query))
}
