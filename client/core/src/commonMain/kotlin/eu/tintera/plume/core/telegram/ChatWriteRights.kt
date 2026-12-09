package eu.tintera.plume.core.telegram

/**
 * Smí se do chatu psát (vstupní pole, odpověď, hlasovka, samolepka, poloha) — JEDNO pravidlo
 * pro telefon, televizi i hodinky. Dřív měl každý klient vlastní: telefon tohle, televize jen
 * `writeAccess == Allowed` (bez „Přidat se" a blokování) a hodinky žádné — v kanálu, kam
 * psát nejde, nabízely Odpovědět, hlasovku i samolepku a ťuknutí skončilo chybou.
 *
 * - Dokud hlavička chatu ([info]) nedorazí, bere se, že ano: tlačítko, které by po otevření
 *   chatu probliklo a zmizelo, je horší než chyba jednou za čas (a server ji stejně odmítne).
 * - Chat, do kterého je potřeba se napřed přidat ([ChatInfo.canJoin]), ne.
 * - Zablokovaný protějšek ([peerBlocked]) ne — telefon místo pole nabídne „Odblokovat".
 */
fun canWriteTo(info: ChatInfo?, peerBlocked: Boolean): Boolean =
    !peerBlocked && (info == null || (!info.canJoin && info.writeAccess == WriteAccess.Allowed))

/**
 * Které druhy obsahu chat přijme ([ChatInfo.content]). Dokud hlavička nedorazí, neomezuje se
 * nic — ze stejného důvodu jako u [canWriteTo].
 */
fun contentAccessOf(info: ChatInfo?): ContentAccess = info?.content ?: ContentAccess.All

/**
 * Hlavička chatu s přístupem, jak se změnil za běhu ([ConversationRepository.accessUpdates]):
 * „Přidat se", práva psát a druhy obsahu. `chatInfo` se ptá jen lokálně a odpověď serveru
 * (protějšek přijímá nové chaty jen od kontaktů, placené zprávy) přichází až tudy — klient,
 * který ji nečte, by se o ní nedozvěděl.
 */
fun ChatInfo.withAccess(access: ChatAccess): ChatInfo =
    copy(canJoin = access.canJoin, writeAccess = access.writeAccess, content = access.content)
