package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.toResult

/**
 * Je zpráva pořád nepřečtená a nesmazaná ([NotificationRepository.isUnread])? Čte se jen
 * z lokální databáze, na server se nečeká: TDLib zprávu má (dočasnou notifikaci z pushe odebral
 * právě proto, že ji dostal), takže zpráva, která lokálně není, byla smazaná. `null`, když chat
 * TDLib nezná.
 */
internal suspend fun TdlClient.isMessageUnread(chatId: Long, messageId: Long): Boolean? {
    val chat = getChat(chatId = chatId).toResult().getOrNull() ?: return null
    if (chat.lastReadInboxMessageId >= messageId) return false
    return getMessageLocally(chatId = chatId, messageId = messageId).toResult().isSuccess
}
