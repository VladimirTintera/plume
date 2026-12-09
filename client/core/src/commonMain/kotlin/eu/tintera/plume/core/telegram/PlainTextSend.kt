package eu.tintera.plume.core.telegram

import eu.tintera.plume.core.url.UrlCleaner

/**
 * Pošle napsaný nebo nadiktovaný holý text (televize, hodinky) jako zprávu, s odkazy bez
 * sledovacích parametrů ([UrlCleaner.cleanTextUrls]) — jako telefon ve výchozím nastavení
 * (`stripTrackingParameters`; televize a hodinky volbu nemají). Dřív televize i hodinky posílaly
 * odkazy, jak přišly, takže tentýž odkaz odešel z telefonu čistý a z hodinek s `utm_…`.
 */
suspend fun ConversationRepository.sendPlainText(chatId: Long, text: String, replyToMessageId: Long?): Result<ChatMessage> =
    send(chatId, UrlCleaner.cleanTextUrls(text), replyToMessageId = replyToMessageId)
