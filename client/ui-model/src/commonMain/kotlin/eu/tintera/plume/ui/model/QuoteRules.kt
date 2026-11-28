package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_reply
import eu.tintera.plume.resources.sender_you

/**
 * Autor citované zprávy — telefon, televize i hodinky: u vlastní „Vy", ve skupině jméno, které
 * nese zpráva, v soukromém chatu protějšek ([chatTitle] — zpráva tam jméno nenese), a když nejde
 * nic z toho, „Odpověď".
 *
 * Dřív měla každá platforma vlastní: televize „Ty" místo „Vy", hodinky a televize bez zálohy
 * „Odpověď" (prázdný název chatu dal prázdné jméno).
 */
fun ChatMessage.quoteAuthor(chatTitle: String?): UiText = when {
    isOutgoing -> UiText(Res.string.sender_you)
    else -> (senderName ?: chatTitle)?.takeIf { it.isNotBlank() }?.let(UiText::Raw) ?: UiText(Res.string.conversation_reply)
}

/**
 * Řádek citace: úryvek, který odpovídající vybral ([snippet] = `replyQuote` odpovědi), jinak
 * citovaná zpráva jedním řádkem ([summaryText] — popis přílohy, zamaskovaný spoiler). Dřív úryvek
 * bral jen telefon; televize a hodinky ukázaly začátek celé zprávy, i když se citovala jen věta
 * z jejího konce.
 */
fun ChatMessage.quoteLine(snippet: String?): UiText =
    snippet?.takeIf { it.isNotBlank() }?.let(UiText::Raw) ?: summaryText()
