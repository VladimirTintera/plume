package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_reply
import eu.tintera.plume.resources.quote_deleted
import eu.tintera.plume.resources.sender_you

/**
 * Citace nad odpovědí [message] — telefon, televize i hodinky; `null` = žádná.
 *
 * - **Citovaná zpráva z téhož chatu**: z načtené historie nebo dočtená ([find]). Ve vlákně se
 *   kořen ([threadRootId]) necituje — odpovídá mu skoro každý komentář a citace příspěvku nad
 *   každým z nich by jen opakovala, co stojí nahoře.
 * - **Smazaná** ([isDeleted]: dočíst ji nešlo) dostane zástupnou citaci [deletedQuote] — bez ní
 *   si odpověď vynutila bublinu a citace v ní chyběla.
 * - **Odpověď na zprávu z jiného chatu nebo na příběh** nese citaci sama (`externalReply`):
 *   v historii téhle konverzace citovaná zpráva není.
 *
 * Dřív to uměl jen telefon; televize a hodinky odpověď na smazanou zprávu, na zprávu z jiného
 * chatu i na příběh ukázaly bez citace.
 */
fun replyQuote(
    message: ChatMessage,
    threadRootId: Long?,
    find: (Long) -> ChatMessage?,
    isDeleted: (Long) -> Boolean,
): ChatMessage? = message.replyToMessageId
    ?.takeIf { it != threadRootId }
    ?.let { id -> find(id) ?: deletedQuote(id).takeIf { isDeleted(id) } }
    ?: message.externalReply?.quote

/**
 * [replyQuote] nad načtenou historií [messages] a dočtenými citacemi [resolved] (`null` = dočíst
 * ji nešlo, tedy smazaná) — tak je drží `LiveConversation` televize a hodinek.
 */
fun replyQuote(message: ChatMessage, threadRootId: Long?, messages: List<ChatMessage>?, resolved: Map<Long, ChatMessage?>): ChatMessage? =
    replyQuote(
        message,
        threadRootId,
        find = { id -> messages?.firstOrNull { it.id == id } ?: resolved[id] },
        isDeleted = { id -> id in resolved && resolved[id] == null },
    )

/**
 * Zástupná citace za zprávu, kterou se dohledat nepodařilo — smazanou. Kdo psal a co, už nevíme:
 * [quoteAuthor] řekne „Smazaná zpráva" a [quoteLine] nic.
 */
fun deletedQuote(id: Long): ChatMessage = ChatMessage(
    id = id,
    isOutgoing = false,
    senderName = null,
    senderAvatarFileId = null,
    senderId = 0,
    text = "",
    entities = emptyList(),
    description = DELETED_QUOTE,
    media = null,
    linkPreview = null,
    reactions = emptyList(),
    sendState = null,
    replyToMessageId = null,
    isService = false,
    timestamp = 0,
    isEdited = false,
)

/**
 * Na kterou zprávu téhle konverzace skočí ťuknutí na citaci [quote] odpovědi [message]: na
 * citovanou, ne však na smazanou (není kam). `null` i u citace z jiného chatu — ta id v téhle
 * konverzaci nemá; kam vede ona, rozhoduje platforma (telefon otevře chat nebo příběh).
 */
fun quoteJumpTarget(message: ChatMessage, quote: ChatMessage?): Long? =
    message.replyToMessageId?.takeIf { quote?.isDeletedQuote != true }

/** Je tohle zástupná citace za smazanou zprávu ([deletedQuote])? Na ni se neskáče. */
val ChatMessage.isDeletedQuote: Boolean get() = description == DELETED_QUOTE && senderId == 0L

private val DELETED_QUOTE = UiText(Res.string.quote_deleted)

/**
 * Autor citované zprávy — telefon, televize i hodinky: u vlastní „Vy", ve skupině jméno, které
 * nese zpráva, v soukromém chatu protějšek ([chatTitle] — zpráva tam jméno nenese), a když nejde
 * nic z toho, „Odpověď".
 *
 * Dřív měla každá platforma vlastní: televize „Ty" místo „Vy", hodinky a televize bez zálohy
 * „Odpověď" (prázdný název chatu dal prázdné jméno).
 */
fun ChatMessage.quoteAuthor(chatTitle: String?): UiText = when {
    isDeletedQuote -> DELETED_QUOTE
    isOutgoing -> UiText(Res.string.sender_you)
    else -> (senderName ?: chatTitle)?.takeIf { it.isNotBlank() }?.let(UiText::Raw) ?: UiText(Res.string.conversation_reply)
}

/**
 * Řádek citace: úryvek, který odpovídající vybral ([snippet] = `replyQuote` odpovědi), jinak
 * citovaná zpráva jedním řádkem ([summaryText] — popis přílohy, zamaskovaný spoiler). Dřív úryvek
 * bral jen telefon; televize a hodinky ukázaly začátek celé zprávy, i když se citovala jen věta
 * z jejího konce. U smazané zprávy `null`: vše řekne už [quoteAuthor].
 */
fun ChatMessage.quoteLine(snippet: String?): UiText? = when {
    isDeletedQuote -> null
    else -> snippet?.takeIf { it.isNotBlank() }?.let(UiText::Raw) ?: summaryText()
}
