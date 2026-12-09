package eu.tintera.plume.core.navigation

/**
 * Skok do konverzace z panelu nad historií chatu ([route]: statistika, místa), který se otevřel
 * z ⋮ profilu ([fromProfile]); `null` = panel otevřený z konverzace, výchozí chování obrazovky
 * (vedle konverzace zůstane, sám se zavře).
 *
 * Z profilu musí zmizet panel i profil a konverzace téhož chatu se ukáže, nebo otevře — jako
 * zpráva z profilu (`showMessageBelowProfile`). Jinak by se na telefonu po zavření panelu
 * ukázal profil, ne konverzace, která skočila, a vedle profilu člena otevřeného ze skupiny
 * stojí konverzace JINÉHO chatu, kde by skok nebyl vidět.
 */
fun ChatsEntryScope.jumpOverProfile(route: ChatBranchRoute, fromProfile: Boolean): (() -> Unit)? {
    if (!fromProfile) return null
    return {
        back(route)
        back(ChatProfileRoute(route.slot, route.chatId, archive = route.archive))
        openConversationAbove(route.slot, route.chatId, route.archive)
    }
}
