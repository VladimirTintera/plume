package eu.tintera.plume.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.BotButton
import eu.tintera.plume.core.telegram.BotButtonKind
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bot_link_title
import eu.tintera.plume.resources.open_in_new_24dp
import eu.tintera.plume.ui.model.BotButtonRef
import eu.tintera.plume.ui.model.BotCallbacks
import eu.tintera.plume.ui.model.botLinkNeedsConfirmation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val logger = Logger.withTag("WearBotButtons")

/**
 * Tlačítka bota v konverzaci na hodinkách. Logika je společná s telefonem (`BotCallbacks`
 * a `botLinkNeedsConfirmation` z `ui-model`): na odpověď se čeká jen u jednoho tlačítka v celé
 * konverzaci (dřív hodinky hlídaly jen tlačítka téže zprávy) a odkaz od bota mimo Telegram se
 * napřed potvrdí (dřív šel rovnou do prohlížeče v telefonu). Tady je jen to, jak to hodinky
 * ukážou: odpověď jako poznámka pod konverzací, upozornění a odkaz jako dialog.
 */
@Stable
internal class WearBotButtons(val callbacks: BotCallbacks, private val phoneOnly: String) {
    /** Odpověď bota jako poznámka pod konverzací. */
    var note by mutableStateOf<String?>(null)

    /** Upozornění od bota (`showAlert`) k potvrzení. */
    var alert by mutableStateOf<String?>(null)

    /** Odkaz od bota čekající na potvrzení. */
    var confirmLink by mutableStateOf<String?>(null)

    /** Stisk tlačítka [button]; [openLink] otevře odkaz v telefonu. */
    fun press(message: ChatMessage, row: Int, column: Int, button: BotButton, openLink: (String) -> Unit) {
        val open: (String) -> Unit = { url -> if (botLinkNeedsConfirmation(url)) confirmLink = url else openLink(url) }
        when (val kind = button.kind) {
            BotButtonKind.Callback -> callbacks.press(BotButtonRef(message.id, row, column), button.text) { result ->
                result
                    .onSuccess { outcome ->
                        outcome.alert?.let { alert = it }
                        outcome.note?.let { note = it }
                        outcome.url?.let(open)
                    }
                    .onFailure { logger.w(it) { "Tlačítko bota ve zprávě ${message.id} neprošlo." } }
            }
            is BotButtonKind.Url -> open(kind.url)
            // Mini aplikace, přihlášení na web, inline dotaz, kontakt, platba… patří na telefon.
            else -> note = phoneOnly
        }
    }
}

@Composable
internal fun rememberWearBotButtons(chatId: Long, conversations: ConversationRepository, phoneOnly: String): WearBotButtons {
    val scope = rememberCoroutineScope()
    return remember(chatId) {
        WearBotButtons(
            BotCallbacks(scope, send = { button, text -> conversations.pressBotButton(chatId, button.messageId, button.row, button.column, text) }),
            phoneOnly,
        )
    }
}

/**
 * Dialogy tlačítek bota: upozornění od bota (nadpis je bot — název chatu, delší upozornění by
 * nadpis uťal) a potvrzení odkazu s celou adresou, která na tlačítku vidět nebyla.
 */
@Composable
internal fun BotButtonDialogs(bot: WearBotButtons, title: String, openLink: (String) -> Unit) {
    bot.alert?.let { text ->
        AlertDialog(
            visible = true,
            onDismissRequest = { bot.alert = null },
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = { Text(text) },
            confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = { bot.alert = null }) },
            dismissButton = {},
        )
    }
    bot.confirmLink?.let { url ->
        AlertDialog(
            visible = true,
            onDismissRequest = { bot.confirmLink = null },
            icon = { Icon(painterResource(Res.drawable.open_in_new_24dp), contentDescription = null) },
            title = { Text(stringResource(Res.string.bot_link_title)) },
            text = { Text(url, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                AlertDialogDefaults.ConfirmButton(onClick = {
                    bot.confirmLink = null
                    openLink(url)
                })
            },
            dismissButton = { AlertDialogDefaults.DismissButton(onClick = { bot.confirmLink = null }) },
        )
    }
}
