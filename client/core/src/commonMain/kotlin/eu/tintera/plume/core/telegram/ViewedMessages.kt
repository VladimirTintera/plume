package eu.tintera.plume.core.telegram

/**
 * Hlášení přečtení — JEDNO pravidlo pro telefon, televizi i hodinky.
 *
 * Hlásí se jen zprávy, které jsou VIDĚT (klíče viditelných položek seznamu, po chvíli klidu
 * `ReportViewed` z `:client:ui-components`). Televize a hodinky dřív hlásily celou načtenou
 * stránku (`LiveConversation` při otevření, dočtení i skoku): otevření chatu na televizi
 * přečetlo až 40 zpráv, které uživatel nikdy neviděl, a telefon to dělal jinak.
 */

/** Zprávy, jejichž zhlédnutí něco přečte — nepřečtená reakce nebo hlas v anketě. */
fun unreadMarkedIds(messages: List<ChatMessage>): Set<Long> =
    messages.filter { it.hasUnreadReactions || it.hasUnreadPollVotes }.mapTo(HashSet()) { it.id }

/**
 * Které zprávy z viditelných položek ([visibleKeys] jsou KLÍČE položek, ne id — u odeslané
 * zprávy se liší, viz `MessageTimeline.itemKeys`; [keyOf] je převádí) se hlásí jako zhlédnuté.
 *
 * Cizí zprávy vždycky; album celé, protože je v seznamu jednou položkou s klíčem nejstarší
 * zprávy a ostatní fotky by jinak zůstaly v počtu nepřečtených napořád. Vlastní zprávu tehdy,
 * když nese nepřečtené reakce nebo hlasy v anketě — přečte je právě zhlédnutí —, **když leží
 * nad hranicí nepřečtených** ([unreadBoundaryId]), **nebo když nese počty příspěvku**
 * ([ChatMessage.postStats]).
 *
 * Hranice je kvůli tématům: server v tématu počítá jako nepřečtené i VLASTNÍ zprávy nad
 * hranicí (servisní „přibyli členové" po přidání, zpráva poslaná z jiného zařízení). Cizí zpráva
 * nad hranicí žádná nebyla, takže se nehlásilo nic, hranice stála a odznak „2" u tématu zůstal
 * napořád, i když v něm uživatel četl a psal. Nahlášená vlastní zpráva hranici posune přes ni.
 *
 * Počty příspěvku (zhlédnutí, přeposlání, komentáře) TDLib obnovuje jen u zpráv, které mu
 * hlásíme jako zhlédnuté (`getMessagesViews` za `viewMessages`). Ve VLASTNÍM kanálu jsou
 * příspěvky odchozí, takže se nehlásily a počet zůstal, jak ho TDLib znal naposledy: po smazání
 * komentáře svítilo „2 komentáře" u příspěvku s jedním, zatímco oficiální klient ukazoval 1.
 */
fun viewedMessageIds(
    messages: List<ChatMessage>,
    visibleKeys: Set<Long>,
    unreadBoundaryId: Long?,
    keyOf: (ChatMessage) -> Long = { it.id },
): List<Long> {
    val albums = messages
        .filter { keyOf(it) in visibleKeys }
        .map { it.mediaAlbumId }
        .filter { it != 0L }
        .toSet()
    return messages
        .filter {
            (
                !it.isOutgoing || it.hasUnreadReactions || it.hasUnreadPollVotes || it.postStats != null ||
                    it.id > (unreadBoundaryId ?: Long.MAX_VALUE)
                ) &&
                (keyOf(it) in visibleKeys || it.mediaAlbumId in albums)
        }
        .map { it.id }
}

/**
 * Hranice nepřečtených při otevření chatu: poslední přečtená zpráva, když chat nepřečtené měl.
 * Zachytí se JEDNOU při otevření a už se nemění — předěl „Nepřečtené zprávy" by jinak utíkal
 * pod rukama a pravidlo [viewedMessageIds] by hlásilo jinak, než co uživatel vidí.
 */
fun unreadBoundaryOf(info: ChatInfo): Long? =
    info.lastReadInboxMessageId.takeIf { info.unreadCount > 0 && it != 0L }
