package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ForwardOrigin

/**
 * Údaj o původu zprávy nad jejím obsahem: „Přeposláno od …" a „přes @bot". Obojí je údaj O ZPRÁVĚ
 * a stojí na témže místě — v hlavičce karty ([MessageCardParts]).
 */
sealed interface MessageOrigin {
    /** Přeposlaná zpráva; [origin] nese i to, kam ťuknutí vede (telefon). */
    data class Forwarded(val origin: ForwardOrigin) : MessageOrigin

    /** Zpráva poslaná přes inline bota (`@gif`). */
    data class ViaBot(val username: String) : MessageOrigin
}

/** Údaje o původu zprávy v pořadí, v jakém se kreslí: přeposlání, pak bot. */
fun ChatMessage.origins(): List<MessageOrigin> = listOfNotNull(
    forwardOrigin?.let(MessageOrigin::Forwarded),
    viaBot?.let(MessageOrigin::ViaBot),
)

/**
 * Díly karty zprávy — totéž na telefonu, televizi i hodinkách.
 *
 * Karta má tři díly: **hlavičku** (jméno odesílatele, značky původu, citace), **kotvu** (médium od
 * kraje ke kraji, bez vlastního zaoblení — ořezává ho celá karta) a **tělo** (popisek, text,
 * řádky souboru či hlasovky). Hlavička a tělo leží přesně v šířce média (`SameWidthStack`
 * z `ui-components`), takže zpráva působí jako jedna karta, ne fotka v rámečku.
 *
 * Kresba dílů (barvy tónového dílu citace, odsazení, písmo) zůstává po platformě.
 */
data class MessageCardParts(
    /** Kreslí se citace ([showsQuote]) — horní, tónový díl hlavičky. */
    val quote: Boolean,
    /** Značky původu ([origins]). */
    val origins: List<MessageOrigin>,
) {
    /**
     * Má karta hlavičku? Pak do ní patří i jméno odesílatele (jako první řádek bubliny); holý snímek
     * bez hlavičky má jméno nad sebou — přidat hlavičku jen kvůli jménu by z fotky udělalo kartu.
     */
    val hasHeader: Boolean get() = quote || origins.isNotEmpty()
}

/** Díly karty pro zprávu; [threadRootId] je kořen vlákna komentářů, jehož citace se nekreslí. */
fun messageCardParts(message: ChatMessage, threadRootId: Long? = null): MessageCardParts =
    MessageCardParts(quote = message.showsQuote(threadRootId), origins = message.origins())

/**
 * Ukáže se u zprávy jméno odesílatele — telefon, televize i hodinky.
 *
 * Jen tam, kde ho `core` vyplní (cizí zpráva ve skupině; v soukromém chatu je odesílatel název
 * chatu a u kanálu chat sám), a **jen u první zprávy bloku**: [joinsOlder] = navazuje na starší
 * zprávu téhož bloku (`ConversationPlacement.joinsOlder`), další bubliny téhož člověka se pod ni
 * řadí bez jména. Anonymní správce skupiny píše pod jménem skupiny a to se ukáže, jako na
 * oficiálních klientech. Dřív televize jméno opakovala nad každou bublinou a hodinky i televize
 * skrývaly jméno rovné názvu chatu.
 */
fun ChatMessage.showsSenderName(joinsOlder: Boolean): Boolean = senderName != null && !isOutgoing && !joinsOlder
