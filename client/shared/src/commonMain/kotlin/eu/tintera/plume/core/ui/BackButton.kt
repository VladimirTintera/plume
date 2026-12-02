package eu.tintera.plume.core.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.arrow_back_24dp
import eu.tintera.plume.resources.common_back
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Šipka zpět — v horní liště obrazovky, v hlavičce sheetu nebo nad médiem. Tvar se při stisku
 * mění jako u ostatních ikonových tlačítek (`IconButtonDefaults.shapes()`), čtečka slyší „Zpět".
 * Dřív byla jako kopie ve dvaceti osmi souborech.
 *
 * V horní liště ji obaluje volající `WindowControlsSpace` (místo pro tlačítka okna desktopu,
 * hlídá `verifyWindowControls`). [contentDescription] jen tam, kde šipka zavírá něco jiného než
 * obrazovku (hledání v chatu); [enabled] `false`, dokud běží akce, kterou odchod nesmí přerušit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(Res.string.common_back),
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, shapes = IconButtonDefaults.shapes()) {
        Icon(painterResource(Res.drawable.arrow_back_24dp), contentDescription = contentDescription)
    }
}
