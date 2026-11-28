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
