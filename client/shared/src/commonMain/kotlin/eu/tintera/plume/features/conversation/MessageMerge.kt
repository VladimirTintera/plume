package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ChatMessage

/**
 * Sloučí novou dávku do stávajícího seznamu.
 *
 * Deduplikuje podle id (překryv stránek i editace přijdou jako tatáž zpráva) a udrží řazení
 * od nejnovější. Novější verze téže zprávy přebíjí starší.
 */
internal fun merge(current: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
    if (incoming.isEmpty()) return current

    val byId = LinkedHashMap<Long, ChatMessage>(current.size + incoming.size)
    current.forEach { byId[it.id] = it }
    incoming.forEach { byId[it.id] = it }

    return byId.values.sortedByDescending { it.id }
}

/**
 * Nová zpráva (`newMessages`) do seznamu — jen když tam ještě není. `updateNewMessage` je u zprávy
 * PRVNÍ update (TDLib ho pošle jednou, při přidání do chatu; odeslaná dostane nové id), takže
 * cokoli s tímtéž id už v seznamu je novější: úprava, která se přečetla dřív, než se nová zpráva
 * zpracovala (odběry nemají pořadí), nebo stránka historie. Dřív nová zpráva úpravu přepsala
 * původním textem a ten zůstal do další úpravy.
 */
internal fun ConversationState.mergedNew(message: ChatMessage): List<ChatMessage> =
    if (messages.any { it.id == message.id }) messages else mergedWith(listOf(message))

/**
 * [merge] do [base] (výchozí jsou načtené zprávy) bez zpráv, které mezitím zmizely
 * ([ConversationState.deletedIds]). **Každý zápis do seznamu zpráv jde tudy.**
 *
 * Smazání, nová zpráva, úprava a potvrzení odeslání chodí čtyřmi samostatnými odběry a pořadí
 * mezi nimi neplatí; úprava si navíc zprávu dočítá (`getMessage`) a stránka historie je snímek
 * z doby dotazu. Kdo z nich doběhl až po smazání, vrátil smazanou zprávu do seznamu a ta tam
 * visela až do znovuotevření chatu — stejná past jako u smazaného chatu v seznamu chatů
 * („Akce nad chatem" v `docs/poznatky/seznam-chatu.md`). Id zprávy se po smazání znovu
 * nepoužije, takže si stačí pamatovat smazaná id.
 */
internal fun ConversationState.mergedWith(
    incoming: List<ChatMessage>,
    base: List<ChatMessage> = messages,
): List<ChatMessage> = merge(base, if (deletedIds.isEmpty()) incoming else incoming.filterNot { it.id in deletedIds })
