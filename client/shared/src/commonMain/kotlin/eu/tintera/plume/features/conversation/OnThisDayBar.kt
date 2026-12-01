package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.ui.ExpressiveMenu
import eu.tintera.plume.core.ui.MenuAction
import eu.tintera.plume.features.conversation.items.summaryLine
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.history_24dp
import eu.tintera.plume.resources.history_toggle_off_24dp
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.on_this_day_hide_chat
import eu.tintera.plume.resources.on_this_day_hide_today
import eu.tintera.plume.resources.on_this_day_menu
import eu.tintera.plume.resources.on_this_day_preview
import eu.tintera.plume.resources.on_this_day_title
import eu.tintera.plume.resources.on_this_day_turn_off
import eu.tintera.plume.resources.sender_you
import eu.tintera.plume.resources.statistics_sender_messages
import eu.tintera.plume.resources.visibility_off_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Pruh „Před rokem" ([OnThisDay]) ve skladbě ostatních pilulek nad konverzací: nadpis „Před
 * rokem" / „Před 3 lety", pod ním „N zpráv · Kdo: první zpráva" (v kanálu bez „Kdo:" — autorem
 * je kanál sám). Ťuknutí skočí na začátek toho dne.
 *
 * **⋮ místo křížku**: skrýt na dnešek, nezobrazovat v tomto chatu a vypnout všude. Jen křížek
 * nestačil — chat s bolestnými vzpomínkami (zemřelý člověk, rozchod) by připomínku ukazoval
 * každý den znovu a jediná cesta ven bylo vypnout funkci v Nastavení pro všechny chaty.
 * Obě trvalé volby jdou vrátit ze snackbaru (`ConversationSnackbars`).
 */
@Composable
internal fun OnThisDayBar(
    memory: OnThisDay,
    /** Kdo píše v soukromém chatu, kde zpráva odesílatele nenese; v kanálu `null`. */
    partnerName: String?,
    /** Kanál: příspěvky píše kanál sám, jméno před ukázkou by jen opakovalo hlavičku. */
    isChannel: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onHideInChat: () -> Unit,
    onTurnOff: () -> Unit,
    glass: Modifier,
    modifier: Modifier = Modifier,
) {
    val preview = memory.preview
    val sender = when {
        isChannel -> null
        preview.isOutgoing -> stringResource(Res.string.sender_you)
        else -> preview.senderName ?: partnerName
    }
    val text = preview.summaryLine()
    val line = if (sender.isNullOrBlank()) text else stringResource(Res.string.on_this_day_preview, sender, text)
    val count = if (memory.capped) "${memory.count}$PLUS" else memory.count.toString()
    BarPill(
        title = pluralStringResource(Res.plurals.on_this_day_title, memory.yearsAgo, memory.yearsAgo),
        // Počet napřed: ukázka je dlouhá a na jeden řádek se nevejde, počet by se usekl (viděno na emulátoru).
        subtitle = listOf(pluralStringResource(Res.plurals.statistics_sender_messages, memory.count, count), line)
            .filter { it.isNotBlank() }
            .joinToString(SEPARATOR),
        onClick = onOpen,
        glass = glass,
        modifier = modifier,
        leading = { BarBadge(Res.drawable.history_24dp) },
        trailing = {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.more_vert_24dp), contentDescription = stringResource(Res.string.on_this_day_menu))
                }
                ExpressiveMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    groups = listOf(
                        listOf(
                            MenuAction(stringResource(Res.string.on_this_day_hide_today), Res.drawable.close_24dp, onClick = onDismiss),
                        ),
                        // Trvalé volby zvlášť: vrátit je jde jen ze snackbaru nebo z Nastavení.
                        listOf(
                            MenuAction(stringResource(Res.string.on_this_day_hide_chat), Res.drawable.visibility_off_24dp, onClick = onHideInChat),
                            MenuAction(stringResource(Res.string.on_this_day_turn_off), Res.drawable.history_toggle_off_24dp, onClick = onTurnOff),
                        ),
                    ),
                )
            }
        },
    )
}

private const val PLUS = "+"
private const val SEPARATOR = " · "
