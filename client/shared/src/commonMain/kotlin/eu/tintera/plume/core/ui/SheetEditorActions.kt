package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

/**
 * Tlačítka pod editorem v sheetu (textová zkratka, štítek chatu): vlevo Smazat v chybové barvě,
 * jen když se upravuje existující položka ([onDelete] není `null`; potvrzení si řeší volající),
 * vpravo Zrušit a Uložit, které zašedne, dokud [saveEnabled] neplatí.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SheetEditorActions(
    saveLabel: String,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    deleteLabel: String,
    onDelete: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(deleteLabel) }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_cancel)) }
            FilledTonalButton(
                onClick = onSave,
                enabled = saveEnabled,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text(saveLabel) }
        }
    }
}
