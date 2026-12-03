package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.navigation.PerChatRequests

/** Požadavek otevřít odkaz reklamy [url] v konverzaci chatu [chatId]. */
data class SponsoredLinkRequest(val chatId: Long, val url: String)

/**
 * Odkaz reklamy z tlačítka v prohlížeči médií (video reklamy na celé obrazovce).
 *
 * Odkaz otevírá konverzace, ne prohlížeč: odkaz do Telegramu jde do aplikace a cizí web až po
 * potvrzení (`ConversationLinks.openLink`) — to všechno žije v konverzaci. Prohlížeč kliknutí
 * nahlásí sám, zavře se a odkaz předá sem.
 *
 * Stav, ne událost, ze stejného důvodu jako [ConversationReplyRequests]: konverzace pod
 * zavíraným prohlížečem se teprve znovu skládá, takže v okamžiku ťuknutí nemusí být komu doručit.
 */
class SponsoredLinkRequests : PerChatRequests<SponsoredLinkRequest>({ it.chatId }) {
    fun request(chatId: Long, url: String) = post(SponsoredLinkRequest(chatId, url))
}
