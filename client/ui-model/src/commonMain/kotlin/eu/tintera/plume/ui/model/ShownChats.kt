package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatSummary

/**
 * Které chaty seznam ukáže — seznam chatů na telefonu, televizi a hodinkách, widget a dlaždice
 * nedávných chatů. Liší se jen tím, co klient umí jinak:
 *
 * - **Uložené zprávy** ([savedMessagesChatId]) se vynechají, pokud nejsou připnuté, jen když je
 *   klient otevírá odjinud ([savedMessagesElsewhere]: telefon z menu v horní liště, jako
 *   oficiální klienti). Připnutí je výslovné přání a schovat připnutý chat by působilo jako
 *   chyba. Televize a hodinky jiný vstup nemají, Uložené jsou u nich v seznamu vždycky.
 * - **Sponzorovaný chat** ([ChatSummary.sponsor]: kanál od proxy, oznámení Telegramu) ukáže
 *   jen klient, který ho umí označit a vysvětlit ([withSponsored]: seznam na telefonu, blok
 *   nahoře se štítkem). Widget, dlaždice, televize ani hodinky to neumí — bez štítku by vypadal
 *   jako chat, který si uživatel vybral sám. Dřív ho televize a hodinky ukazovaly mezi chaty.
 */
fun shownChats(
    chats: List<ChatSummary>,
    savedMessagesChatId: Long?,
    savedMessagesElsewhere: Boolean,
    withSponsored: Boolean,
): List<ChatSummary> = chats.filter { chat ->
    (withSponsored || chat.sponsor == null) &&
        (!savedMessagesElsewhere || chat.id != savedMessagesChatId || chat.isPinned)
}
