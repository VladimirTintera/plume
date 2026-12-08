package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatSummary

/**
 * Výsledky hledání chatů ze serveru za lokální, bez duplicit — telefon, televize i hodinky.
 * Lokální pořadí zůstává: výsledky, které uživatel už vidí, se nesmí po odpovědi serveru
 * přeskládat pod prstem.
 */
fun mergeChatResults(local: List<ChatSummary>, server: List<ChatSummary>): List<ChatSummary> {
    val seen = local.mapTo(HashSet()) { it.id }
    return local + server.filter { seen.add(it.id) }
}

/**
 * Veřejné výsledky ([global], `searchPublicChats`) bez chatů, které jsou už mezi vlastními
 * výsledky [chats] — server je vynechává jen u chatů v seznamu, ne u všech známých, takže
 * by tentýž kanál stál ve výsledcích dvakrát. Telefon i televize (ta to dřív nedělala).
 */
fun publicOnly(global: List<ChatSummary>, chats: List<ChatSummary>): List<ChatSummary> {
    val known = chats.mapTo(HashSet()) { it.id }
    return global.filter { it.id !in known }
}
