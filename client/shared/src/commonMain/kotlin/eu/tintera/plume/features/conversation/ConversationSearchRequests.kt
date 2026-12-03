package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.navigation.PerChatRequests

/**
 * Požadavek „otevři v konverzaci hledání" zvenčí — z tlačítka Hledat v profilu chatu.
 *
 * Stav, ne událost, ze stejného důvodu jako `ChatOpenRequests`: profil se zavírá a konverzace
 * pod ním se teprve znovu skládá, takže v okamžiku ťuknutí nemusí být komu doručit. ViewModel
 * konverzace si požadavek pro svůj chat vyzvedne, jakmile ho odebírá.
 */
class ConversationSearchRequests : PerChatRequests<Long>({ it }) {
    fun request(chatId: Long) = post(chatId)
}
