package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger

private val logger = Logger.withTag("MusicNext")

/**
 * Skladba, která hraje po dohrání zprávy [messageId] — JEDNO pravidlo pro telefon a televizi.
 *
 * Sousední skladby z celého chatu ([ConversationRepository.musicNeighbors]) se dohledávají až
 * po spuštění skladby. **Když skladba dohraje dřív, než dorazí ([known] je `null`), počká se na
 * ně** — skladba kratší než dotaz by jinak skončila bez navázání. Televize to tak dělala: frontu
 * po dohrání ukončila, pokud v ní další skladba ještě nebyla. Zpráva bez skladby = konec hudby.
 */
suspend fun ConversationRepository.musicAfter(chatId: Long, messageId: Long, known: MusicNeighbors? = null): ChatMessage? {
    val neighbors = known ?: musicNeighbors(chatId, messageId)
        .onFailure { logger.w(it) { "Další skladbu po zprávě $messageId nejde najít." } }
        .getOrNull()
    return neighbors?.next?.takeIf { it.media is MessageMedia.Audio }
}
