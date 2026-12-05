package eu.tintera.plume.features.conversation

import eu.tintera.plume.resources.push_pin_24dp
import eu.tintera.plume.core.ui.DialogCheckRow
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.core.ui.ConfirmDialog
import androidx.compose.animation.animateContentSize
import eu.tintera.plume.core.telegram.ModerationChoice
import eu.tintera.plume.resources.delete_moderation_sender
import eu.tintera.plume.resources.delete_moderation_report_spam
import eu.tintera.plume.resources.delete_moderation_delete_all
import eu.tintera.plume.resources.delete_moderation_delete_reactions
import eu.tintera.plume.resources.delete_moderation_ban
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_delete_selected_title
import eu.tintera.plume.resources.delete_message_choice
import eu.tintera.plume.resources.delete_message_for_all
import eu.tintera.plume.resources.delete_message_for_partner
import eu.tintera.plume.resources.delete_message_for_partner_named
import eu.tintera.plume.resources.delete_message_for_self
import eu.tintera.plume.resources.delete_message_title
import eu.tintera.plume.resources.delete_messages_choice
import eu.tintera.plume.resources.delete_messages_for_all
import eu.tintera.plume.resources.delete_messages_for_self
import eu.tintera.plume.resources.menu_delete
import eu.tintera.plume.resources.menu_pin
import eu.tintera.plume.resources.pin_message_title
import eu.tintera.plume.resources.pin_option_notify_channel
import eu.tintera.plume.resources.pin_option_notify_group
import eu.tintera.plume.resources.pin_option_private
import eu.tintera.plume.resources.pin_option_private_named
import eu.tintera.plume.resources.pin_scope_channel
import eu.tintera.plume.resources.pin_scope_group
import eu.tintera.plume.resources.pin_scope_private
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Potvrzení smazání zprávy.
 *
 * Text pojmenovává **konkrétní následek**, ne obecné „opravdu?". Smazat u sebe a smazat u všech
 * jsou dvě různé věci a uživatel musí vědět, kterou zrovna dělá — proto je volba zaškrtávátkem
 * a ne dvěma tlačítky vedle sebe, u kterých se dá přehlédnout, na které se ťuklo.
 *
 * Když server dovoluje jen jednu z nich, volba se nenabízí a text rovnou říká, co se stane.
 *
 * **Správce, který maže cizí zprávy jednoho člena**, dostane pod textem volby navíc
 * ([PendingDelete.moderation]): nahlásit spam, smazat všechny zprávy autora, smazat jeho nedávné
 * reakce a vyhodit ho. Jsou
 * zaškrtávátka, ne další tlačítka — kombinují se, jako u oficiálních klientů. Dočítají se až
 * po otevření dialogu, takže do něj přibudou se zpožděním (`animateContentSize`).
 */
@Composable
fun MessageDeleteDialog(
    pending: PendingDelete,
    partnerName: String?,
    onConfirm: (revoke: Boolean, choice: ModerationChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    // Ve skupinách a kanálech je smazání u všech jediná možnost, takže se zaškrtávátko
    // nenabízí a `revoke` je dané.
    val choice = pending.canDeleteForAll && pending.canDeleteForSelf
    var forEveryone by rememberSaveable { mutableStateOf(false) }
    val revoke = if (choice) forEveryone else pending.canDeleteForAll
    var reportSpam by rememberSaveable { mutableStateOf(false) }
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    var deleteReactions by rememberSaveable { mutableStateOf(false) }
    var ban by rememberSaveable { mutableStateOf(false) }
    val rights = pending.moderation?.rights

    ConfirmDialog(
        title = if (pending.count > 1) {
            pluralStringResource(Res.plurals.conversation_delete_selected_title, pending.count, pending.count)
        } else {
            stringResource(Res.string.delete_message_title)
        },
        text = null,
        confirmLabel = stringResource(Res.string.menu_delete),
        onConfirm = {
            val picked = if (rights == null) {
                ModerationChoice()
            } else {
                ModerationChoice(
                    deleteAll = deleteAll && rights.canDeleteAll,
                    deleteReactions = deleteReactions && rights.canDeleteReactions,
                    reportSpam = reportSpam && rights.canReportSpam,
                    ban = ban && rights.canBan,
                )
            }
            onConfirm(revoke, picked)
        },
        onDismiss = onDismiss,
        icon = Res.drawable.delete_24dp,
        destructive = true,
    ) {
        // Věta i volby v jednom sloupci, který se při rozbalení moderace plynule natáhne.
        Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Vyjmenované varianty místo plurálů: čeština i angličtina mění v těch větách
            // víc než jedno slovo, takže „%1$d zpráv" by z nich udělalo kostrbatinu.
            val many = pending.count > 1
            Text(
                stringResource(
                    when {
                        choice && many -> Res.string.delete_messages_choice
                        choice -> Res.string.delete_message_choice
                        pending.canDeleteForAll && many -> Res.string.delete_messages_for_all
                        pending.canDeleteForAll -> Res.string.delete_message_for_all
                        many -> Res.string.delete_messages_for_self
                        else -> Res.string.delete_message_for_self
                    },
                ),
            )

            if (choice) {
                DialogCheckRow(
                    label = partnerName?.let { stringResource(Res.string.delete_message_for_partner_named, it) }
                        ?: stringResource(Res.string.delete_message_for_partner),
                    checked = forEveryone,
                    onChange = { forEveryone = it },
                )
            }

            val moderation = pending.moderation
            if (moderation != null && rights != null) {
                Column {
                    Text(
                        stringResource(Res.string.delete_moderation_sender, moderation.name),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                    if (rights.canReportSpam) {
                        DialogCheckRow(stringResource(Res.string.delete_moderation_report_spam), reportSpam) { reportSpam = it }
                    }
                    if (rights.canDeleteAll) {
                        DialogCheckRow(stringResource(Res.string.delete_moderation_delete_all), deleteAll) { deleteAll = it }
                    }
                    if (rights.canDeleteReactions) {
                        DialogCheckRow(stringResource(Res.string.delete_moderation_delete_reactions), deleteReactions) {
                            deleteReactions = it
                        }
                    }
                    if (rights.canBan) {
                        DialogCheckRow(stringResource(Res.string.delete_moderation_ban), ban) { ban = it }
                    }
                }
            }
        }
    }
}

/**
 * Potvrzení připnutí.
 *
 * Nejde o nevratnou akci (odepnout jde kdykoli), ale připnutí má jednu volbu, která mění,
 * koho se dotkne — a ta se musí dát najevo DŘÍV, než se stane: upozornění členům už nikdo
 * nevezme zpátky. Výchozí stavy odpovídají Telegramu: upozornit ano, připnout i protějšku ano.
 */
@Composable
fun PinMessageDialog(
    pending: PendingPin,
    partnerName: String?,
    onConfirm: (option: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var option by rememberSaveable { mutableStateOf(true) }

    val (description, optionLabel) = when (pending.scope) {
        PinScope.Private ->
            // Jméno v 1. pádu: skloňovat cizí jména neumíme a „i u Petr Novák" zní rozbitě.
            stringResource(Res.string.pin_scope_private) to (
                partnerName?.let { stringResource(Res.string.pin_option_private_named, it) }
                    ?: stringResource(Res.string.pin_option_private)
                )
        PinScope.Group ->
            stringResource(Res.string.pin_scope_group) to stringResource(Res.string.pin_option_notify_group)
        PinScope.Channel ->
            stringResource(Res.string.pin_scope_channel) to stringResource(Res.string.pin_option_notify_channel)
    }

    ConfirmDialog(
        title = stringResource(Res.string.pin_message_title),
        text = description,
        confirmLabel = stringResource(Res.string.menu_pin),
        onConfirm = { onConfirm(option) },
        onDismiss = onDismiss,
        icon = Res.drawable.push_pin_24dp,
    ) {
        DialogCheckRow(label = optionLabel, checked = option, onChange = { option = it })
    }
}
