package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.SendState

/**
 * Stav doručení odchozí zprávy: hodiny (odesílá se), fajfka (na serveru), dvojitá fajfka
 * (protějšek přečetl), vykřičník (selhalo). Jak se kreslí, je věc platformy.
 */
enum class Delivery { Sending, Sent, Read, Failed }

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
