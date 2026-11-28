package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_delivery_failed
import eu.tintera.plume.resources.conversation_delivery_read
import eu.tintera.plume.resources.conversation_delivery_sending
import eu.tintera.plume.resources.conversation_delivery_sent
import org.jetbrains.compose.resources.StringResource

/**
 * Stav doručení odchozí zprávy: hodiny (odesílá se), fajfka (na serveru), dvojitá fajfka
 * (protějšek přečetl), vykřičník (selhalo). Jak se kreslí, je věc platformy.
 */
enum class Delivery { Sending, Sent, Read, Failed }

/** Stav slovem — popis ikony i stav zprávy pro čtečku obrazovky. */
val Delivery.label: StringResource
    get() = when (this) {
        Delivery.Sending -> Res.string.conversation_delivery_sending
        Delivery.Sent -> Res.string.conversation_delivery_sent
        Delivery.Read -> Res.string.conversation_delivery_read
        Delivery.Failed -> Res.string.conversation_delivery_failed
    }

/**
 * Skutečný stav doručení odchozí zprávy; `null` u příchozí.
 *
 * „Přečteno" není ve zprávě, ale na chatu (`lastReadOutboxMessageId`): posuvný ukazatel, pod
 * který spadají všechny odchozí zprávy s menším id. **Dokud ukazatel neznáme (`null`), je stav
 * odeslané zprávy neznámý taky** — „odesláno" by mohlo být „přečteno" a za chvíli přeskočit.
 * Hodinky začínaly s ukazatelem 0, takže každá odeslaná zpráva po otevření chatu na chvíli
 * ukázala jednu fajfku a pak dvě.
 */
fun ChatMessage.delivery(lastReadOutboxMessageId: Long?): Delivery? = sendState?.let { sendState ->
    when {
        sendState == SendState.Failed -> Delivery.Failed
        sendState == SendState.Sending -> Delivery.Sending
        lastReadOutboxMessageId == null -> null
        id <= lastReadOutboxMessageId -> Delivery.Read
        else -> Delivery.Sent
    }
}

/**
 * Stav doručení vlastní poslední zprávy v seznamu chatů, nebo `null`.
 *
 * Uložené zprávy ho nemají (nikdo jiný je nečte) a kanál jen hodiny a vykřičník: „přečteno"
 * tam nic neříká, protože čtenářů je víc a každý jindy.
 */
fun ChatSummary.previewDelivery(isSavedMessages: Boolean): Delivery? {
    if (!lastMessageOutgoing || isSavedMessages) return null
    return when (lastMessageSendState) {
        SendState.Sending -> Delivery.Sending
        SendState.Failed -> Delivery.Failed
        SendState.Sent -> when {
            kind == ChatKind.Channel -> null
            lastMessageRead -> Delivery.Read
            else -> Delivery.Sent
        }
        null -> null
    }
}

/**
 * Položky konverzace, u kterých se hlásí „přečteno" (telefon, televize, hodinky).
 *
 * Automaticky stačí **nejnovější zpráva chatu**, a jen když je moje: přečtením té poslední jsou
 * přečtené i všechny před ní, takže dvojitá fajfka u celé historie byla řada stejných odznaků
 * bez informace. A **když po mojí zprávě napsal protějšek, je přečtení dokázané samo** —
 * odznak už nemá co dodat. Proto se hledá nejnovější zpráva, ne nejnovější odchozí: vyjde-li
 * příchozí, nehlásí přečteno nikdo.
 *
 * [revealedMessageId] je zpráva, u které si odznak **vyžádal uživatel** (telefon ťuknutím). Je
 * to výjimka z pravidla výš, ne jeho přepsání: kdo chce ubezpečení u jedné konkrétní zprávy,
 * dostane ho, a automatický odznak u nejnovější zprávy zůstává. Rozhoduje se to tady, na jednom
 * místě — v bublině by to byla druhá podmínka o témže a ty dvě by se časem rozešly.
 *
 * Servisní oznámení se přeskakují. „X se přidal do skupiny" nedokazuje, že si někdo něco přečetl,
 * takže by odznak schovalo neprávem.
 *
 * Generické nad položkou, protože každá platforma má vlastní: telefon řádek konverzace, televize
 * skupinu z [groupAlbums], hodinky jednu zprávu. [messagesOf] vrací zprávy položky (album jich
 * má víc); o straně a servisnosti rozhoduje první z nich — album je celé od jednoho odesílatele
 * a servisní oznámení v albu není. [items] jde jako seznam konverzace, tedy **od nejnovější**.
 */
fun <T> readBadgeItems(
    items: List<T>,
    revealedMessageId: Long? = null,
    messagesOf: (T) -> List<ChatMessage>,
): List<T> {
    fun T.lead(): ChatMessage? = messagesOf(this).firstOrNull()
    val automatic = items.firstOrNull { it.lead()?.isService == false }?.takeIf { it.lead()?.isOutgoing == true }

    val revealed = revealedMessageId
        ?.let { id -> items.firstOrNull { item -> messagesOf(item).any { it.id == id } } }
        ?.takeIf { it.lead()?.let { lead -> lead.isOutgoing && !lead.isService } == true }

    return if (revealed == null || revealed === automatic) {
        listOfNotNull(automatic)
    } else {
        listOfNotNull(automatic, revealed)
    }
}
