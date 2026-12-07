package eu.tintera.plume.features.share

import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.core.ui.IntroShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.share_access_denied_gallery
import eu.tintera.plume.resources.share_access_denied_pick
import eu.tintera.plume.resources.share_access_denied_picker
import eu.tintera.plume.resources.share_access_denied_title
import eu.tintera.plume.resources.share_preparing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Soubory se kopírují do cache aplikace; velké video to chvíli trvá. */
@Composable
internal fun Preparing() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LoadingIndicator(color = LocalContentColor.current)
        Text(stringResource(Res.string.share_preparing), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Sdílený snímek nejde přečíst: aplikace, ze které se sdílelo, k němu Plume nepustila.
 *
 * Tak dopadne screenshot sdílený z náhledu po vyfocení obrazovky rovnou na kontakt — intent
 * posílá Android System Intelligence bez oprávnění ke snímku (viz `ShareRequests.prepared`).
 * Snímek je ale v galerii nejnovější, takže stačí ťuknout na první fotku dole; kde vestavěná
 * galerie není, otevře se systémový výběr.
 */
@Composable
internal fun AccessDenied(inGallery: Boolean, onPick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Úvodní tvar prázdných stavů, jen menší: celoobrazovkový `IntroEmptyState` se mezi
        // hlavičku a galerii nevejde, ale bez tvaru byl stav holý text na černé ploše.
        IntroShape(shapeSize = ACCESS_DENIED_SHAPE, modifier = Modifier.padding(bottom = 12.dp)) {
            Icon(
                painterResource(Res.drawable.image_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(ACCESS_DENIED_SHAPE / 3),
            )
        }
        Text(
            stringResource(Res.string.share_access_denied_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(
                if (inGallery) Res.string.share_access_denied_gallery else Res.string.share_access_denied_picker,
            ),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (!inGallery) {
            FilledTonalButton(onClick = onPick, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.share_access_denied_pick)) }
        }
    }
}

private val ACCESS_DENIED_SHAPE = 96.dp
