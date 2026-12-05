package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.common_try_again
import org.jetbrains.compose.resources.stringResource

/**
 * Obsah sekce Nastavení (Zařízení, Úložiště) se nenačetl: [text] a „Zkusit znovu" ([onRetry]).
 * Sekce zůstává na místě, chyba je jen v jejím těle — proto blok, ne prázdný stav obrazovky.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SectionLoadFailed(text: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.common_try_again)) }
    }
}

/** Obsah sekce Nastavení se načítá ([SectionLoadFailed], když se to nepovede). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SectionLoading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}
