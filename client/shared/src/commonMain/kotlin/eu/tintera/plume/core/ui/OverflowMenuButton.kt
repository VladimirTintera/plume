package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.more_vert_24dp
import eu.tintera.plume.resources.profile_more
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Tlačítko ⋮ s nabídkou ([ExpressiveMenu]) — v horní liště, v řádku (sada samolepek, proxy),
 * v pruhu nad konverzací. Stav otevření drží samo a nabídka se po výběru položky zavře sama,
 * takže položky v [groups] nic zavírat nemusí. Dřív bylo ve čtrnácti obrazovkách jako kopie
 * i se stavem `expanded` a `expanded = false` v každé položce.
 *
 * [contentDescription] říká, nad čím nabídka je, když to z místa není jasné („Možnosti sady
 * Kočky"); [withTooltip] přidá bublinu s týmž textem tam, kde tlačítko stojí bez souvislosti
 * (výsledek hledání). [enabled] `false`, dokud běží akce, kterou by nabídka přerušila.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OverflowMenuButton(
    groups: List<List<MenuAction>>,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(Res.string.profile_more),
    withTooltip: Boolean = false,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        val button: @Composable () -> Unit = {
            IconButton(onClick = { expanded = true }, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.more_vert_24dp), contentDescription = contentDescription)
            }
        }
        if (withTooltip) WithTooltip(contentDescription) { button() } else button()
        ExpressiveMenu(expanded = expanded, onDismiss = { expanded = false }, groups = groups)
    }
}
