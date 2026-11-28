package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageReaction

/**
 * Údaje o zprávě, které se kreslí MIMO bublinu (pravidlo pro všechny klienty: bublina nese obsah,
 * metadata leží na ploše). Kreslí si je každá platforma po svém — telefon čas odkrývá tahem,
 * televize ho ukazuje u zaostřené zprávy, hodinky v předělech —, ale CO se ukáže, je jednou.
 */
data class MessageMeta(
    /** Čas položky; u alba nejnovější zprávy. */
    val timestamp: Int,
    /** Upravená zpráva (u alba kterákoli jeho zpráva) — „upraveno" se ukazuje trvale. */
    val edited: Boolean,
    /** Skutečný stav doručení (pro čtečku obrazovky a nabídku); u alba ten „nejhorší". */
    val delivery: Delivery?,
    /** Co ukázat pod zprávou: „přečteno" jen u položky s odznakem ([conversationPlacements]). */
    val badge: Delivery?,
    /** Reakce; u alba je nese jedna z jeho zpráv (ta, na kterou se reagovalo). */
    val reactions: List<MessageReaction>,
)

/**
 * Metadata položky konverzace — samostatné zprávy, nebo celého alba ([messages] v libovolném pořadí).
 *
 * - **Stav doručení alba je ten „nejhorší"**: album je odeslané, až když jsou odeslané všechny jeho
 *   zprávy (nezdar > odesílá se > odesláno > přečteno). Dřív to televize počítala sama
 *   (`albumDelivery`) a hodinky alba neměly.
 * - **„Přečteno" jen s [readBadge]**, u ostatních přečtených položek žádný odznak (pravidlo
 *   [readBadgeItems]); ostatní stavy zůstávají v [MessageMeta.badge] u každé položky — platforma
 *   rozhodne, které z nich kreslí.
 */
fun messageMeta(messages: List<ChatMessage>, lastReadOutboxMessageId: Long?, readBadge: Boolean): MessageMeta {
    val states = messages.mapNotNull { it.delivery(lastReadOutboxMessageId) }
    val delivery = when {
        Delivery.Failed in states -> Delivery.Failed
        Delivery.Sending in states -> Delivery.Sending
        Delivery.Sent in states -> Delivery.Sent
        else -> states.firstOrNull()
    }
    return MessageMeta(
        timestamp = messages.maxOf { it.timestamp },
        edited = messages.any { it.isEdited },
        delivery = delivery,
        badge = delivery?.takeIf { it != Delivery.Read || readBadge },
        reactions = messages.firstOrNull { it.reactions.isNotEmpty() }?.reactions.orEmpty(),
    )
}
