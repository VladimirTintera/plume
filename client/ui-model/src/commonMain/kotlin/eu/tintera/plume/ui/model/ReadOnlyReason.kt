package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.WriteAccess
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_deleted_account
import eu.tintera.plume.resources.conversation_not_member
import eu.tintera.plume.resources.conversation_paid_messages
import eu.tintera.plume.resources.conversation_premium_only
import eu.tintera.plume.resources.conversation_secret_closed
import eu.tintera.plume.resources.conversation_secret_pending
import eu.tintera.plume.resources.conversation_topic_closed
import eu.tintera.plume.resources.conversation_write_restricted
import eu.tintera.plume.resources.saved_topic_read_only
import org.jetbrains.compose.resources.StringResource

/**
 * Proč do chatu psát nejde — věta místo vstupního pole (telefon) nebo tlačítka Odpovědět
 * (hodinky). Jedna tabulka pro všechny klienty; ZDA psát lze, říká `canWriteTo` z `core`.
 *
 * `null` u [WriteAccess.Allowed] a u [WriteAccess.ChannelReadOnly]: v kanálu je čtení samozřejmé
 * a telefon místo věty nabízí ztlumení. Téma Uložených zpráv má větu pro případ, kdy zdrojový
 * chat neznáme (telefon jinak nabídne jeho otevření).
 */
fun readOnlyReason(access: WriteAccess?): StringResource? = when (access) {
    WriteAccess.Restricted -> Res.string.conversation_write_restricted
    WriteAccess.NotMember -> Res.string.conversation_not_member
    WriteAccess.TopicClosed -> Res.string.conversation_topic_closed
    WriteAccess.SecretPending -> Res.string.conversation_secret_pending
    WriteAccess.SecretClosed -> Res.string.conversation_secret_closed
    // Protějšek zprávy nepřijímá (`canSendMessageToUser`): věta místo chyby po odeslání.
    WriteAccess.PremiumOnly -> Res.string.conversation_premium_only
    WriteAccess.DeletedAccount -> Res.string.conversation_deleted_account
    WriteAccess.PaidMessages -> Res.string.conversation_paid_messages
    WriteAccess.SavedTopic -> Res.string.saved_topic_read_only
    WriteAccess.ChannelReadOnly, WriteAccess.Allowed, null -> null
}
