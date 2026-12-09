package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia

/** Poslední zprávy chatu pro náhled a médium z nich na pozadí. */
class ChatPreviewData(
    val chatId: Long,
    val messages: List<ChatMessage>,
    val backdropFileId: Int?,
    /** Nejnovější zpráva v načtené historii (i servisní, kterou náhled nekreslí). */
    val newestMessageId: Long?,
)

/** Kolik posledních zpráv se v náhledu ukáže. */
const val CHAT_PREVIEW_MESSAGES = 4

/**
 * Náhled chatu [chatId] z načtené historie [history]: posledních [CHAT_PREVIEW_MESSAGES] zpráv
 * s textem nebo popisem (bez servisních) a médium na pozadí. Spoiler, citlivé a mizející médium
 * na pozadí nepatří — odkrývá se vědomě u zprávy, ne tím, že fokus přejede přes chat; pozadí pak
 * dá starší médium, které skryté není. Náhled chatu v seznamu má dnes televize.
 */
fun chatPreviewOf(chatId: Long, history: List<ChatMessage>): ChatPreviewData {
    val newestFirst = history.sortedByDescending { it.id }
    val backdrop = newestFirst.firstNotNullOfOrNull { message ->
        when (val media = message.media?.takeIf { it.showsUncovered && !message.isSelfDestruct }) {
            is MessageMedia.Photo -> media.fileId
            is MessageMedia.Video -> media.thumbnailFileId
            else -> null
        }
    }
    val shown = newestFirst
        .filter { !it.isService && (it.text.isNotBlank() || it.description != null) }
        .take(CHAT_PREVIEW_MESSAGES)
        .reversed()
    return ChatPreviewData(chatId, shown, backdrop, newestMessageId = newestFirst.firstOrNull()?.id)
}
