package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

/**
 * Dialog s adresou (odkaz ve formátování zprávy, odkaz u odpovědi ankety). Potvrdit jde jen
 * adresu, ze které [target] udělá platný cíl (bez schématu dostane `https://`); [onRemove]
 * přidá vedle Zrušit tlačítko Odebrat, když už odkaz je.
 *
 * Pole je `OutlinedTextField` jako v ostatních `AlertDialog`ech (heslo při převodu vlastnictví,
 * štítek člena).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UrlDialog(
    title: String,
    hint: String,
    confirmLabel: String,
    target: (String) -> String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val url = target(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(hint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = url != null, onClick = { url?.let(onConfirm) }, shapes = ButtonDefaults.shapes()) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            Row {
                if (onRemove != null && removeLabel != null) {
                    TextButton(onClick = onRemove, shapes = ButtonDefaults.shapes()) { Text(removeLabel) }
                }
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_cancel)) }
            }
        },
    )
}
