package eu.tintera.plume.features.profile

import eu.tintera.plume.core.navigation.PerChatRequests
import eu.tintera.plume.core.telegram.SharedMediaKind

/**
 * Požadavek „otevři profil chatu na záložce sdíleného obsahu" zvenčí — z prohlížeče médií
 * („Všechna média").
 *
 * Stav, ne událost, ze stejného důvodu jako `ConversationJumpRequests`: prohlížeč se zavírá
 * a profil se teprve skládá, a záložky v něm přibývají, jak dorážejí počty. Profil si požadavek
 * pro svůj chat vyzvedne, až záložku má. Routa profilu záložku nenese schválně: `ChatProfileRoute`
 * se porovnává celá (otevřený profil, profil vedle konverzace) a pole navíc by ty rovnosti
 * rozbilo.
 */
class ProfileTabRequests : PerChatRequests<Pair<Long, SharedMediaKind>>({ it.first }) {
    fun request(chatId: Long, kind: SharedMediaKind) = post(chatId to kind)
}
