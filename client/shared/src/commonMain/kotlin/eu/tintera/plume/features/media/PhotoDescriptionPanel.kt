package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_describe_disclaimer
import eu.tintera.plume.resources.media_describe_progress
import eu.tintera.plume.resources.media_describe_title
import eu.tintera.plume.resources.menu_copy
import org.jetbrains.compose.resources.stringResource

/**
 * Popis fotky od modelu v telefonu, na místě pruhu reakcí — tamtéž a stejně jako text z fotky
 * ([PhotoTextPanel]), jen se na fotce nic nezvýrazňuje.
 *
 * - **Text přibývá, jak ho model píše**; do prvního slova (model si načítá obraz, na CPU
 *   i desítky vteřin) točí indikátor s větou, co se děje.
 * - **Dopsaný popis přečte čtečka sama** (`liveRegion`): kvůli ní popis hlavně je, a kdo fotku
 *   nevidí, nemá jak poznat, že model doběhl. Během psaní se nečte — přerušovala by se
 *   každým přírůstkem.
 * - **Pod textem věta, že je to odhad modelu** — popis může minout, co na fotce podstatné je.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PhotoDescriptionPanel(
    description: PhotoDescription,
    onCopy: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PhotoPanel(stringResource(Res.string.media_describe_title), onClose, modifier) {
        val error = description.error
        when {
            error != null -> Text(
                error.resolve(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(end = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            description.text.isBlank() -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 12.dp),
            ) {
                LoadingIndicator(Modifier.size(32.dp))
                Spacer(Modifier.padding(start = 12.dp))
                Text(
                    stringResource(Res.string.media_describe_progress),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> PhotoPanelText(
                description.text,
                if (description.done) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            )
        }
        Spacer(Modifier.padding(top = 12.dp))
        Row(
            Modifier.fillMaxWidth().padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.media_describe_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (description.done) PhotoPanelCopyButton(stringResource(Res.string.menu_copy), onCopy)
        }
    }
}
