package eu.tintera.plume.core.notifications

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.notification_permission_body
import eu.tintera.plume.resources.notification_permission_enable
import eu.tintera.plume.resources.notification_permission_later
import eu.tintera.plume.resources.notification_permission_title
import eu.tintera.plume.resources.notifications_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Vlastní vysvětlení před systémovým dotazem na notifikace — na Androidu i na iOS.
 *
 * Systémový dotaz dá obě platformy jen omezeně (Android dvakrát, iOS jednou napořád); vlastní
 * dialog žádný pokus nespotřebuje. [onDismiss] = „Teď ne" i zavření mimo dialog.
 */
@Composable
internal fun NotificationRationaleDialog(onEnable: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(Res.drawable.notifications_24dp), contentDescription = null) },
        title = { Text(stringResource(Res.string.notification_permission_title)) },
        text = { Text(stringResource(Res.string.notification_permission_body)) },
        confirmButton = {
            // Afirmativní akce = filled Button (konvence M3).
            Button(onClick = onEnable, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.notification_permission_enable)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.notification_permission_later)) }
        },
    )
}

/**
 * Kdy a jak se vysvětlení ([NotificationRationaleDialog]) ukáže — telefon, iOS i desktop, dřív
 * třikrát týž kód. **Ptá se jen jednou**: když povolení chybí a ještě se neptalo ([needsAsking]).
 * „Zapnout" i „Teď ne" si zapamatují, že se ptalo ([markAsked]) — další cesta vede přes Nastavení,
 * opakované vyskakování by bylo otravné. „Zapnout" pak spustí systémový dotaz ([request]).
 * [onSkipped]: dialog se neukázal, protože nebylo o co žádat (Android za ním hned zkouší další
 * výzvu). Vrací, jestli se dialog právě ukazuje.
 */
@Composable
internal fun NotificationRationalePrompt(
    needsAsking: suspend () -> Boolean,
    markAsked: () -> Unit,
    request: () -> Unit,
    onSkipped: () -> Unit = {},
): Boolean {
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (needsAsking()) showing = true else onSkipped() }
    if (!showing) return false
    NotificationRationaleDialog(
        onEnable = {
            markAsked()
            showing = false
            request()
        },
        onDismiss = {
            markAsked()
            showing = false
        },
    )
    return true
}

