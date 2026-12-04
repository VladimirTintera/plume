package eu.tintera.plume.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.components.QrCard

/**
 * QR kód na kartě telefonu ([QrCard] z `:client:ui-components` s tvarem M3), ostrý v každé
 * velikosti. Klidová zóna 16 dp — standard chce 4 moduly, u zaoblené karty stačí méně.
 */
@Composable
fun QrCode(
    content: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    QrCard(content, contentDescription, shape = MaterialTheme.shapes.large, quietZone = 16.dp, modifier = modifier)
}
