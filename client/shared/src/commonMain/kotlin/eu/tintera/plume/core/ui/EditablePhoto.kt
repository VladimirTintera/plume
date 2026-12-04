package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.edit_profile_change_photo
import eu.tintera.plume.resources.emoji_photo_open
import eu.tintera.plume.resources.mood_24dp
import eu.tintera.plume.resources.photo_camera_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Fotka v úpravě profilu nebo skupiny a kanálu: [avatar] o velikosti [avatarSize], přes něj
 * během nahrávání vlnité kolečko (jako průběh nahrávání přílohy), pod ním tlačítka Změnit fotku
 * ([onPick]), Fotka z emoji ([onEmoji]) a s [onDelete] smazání s popiskem [deleteLabel]. Během
 * nahrávání ([busy]) jsou tlačítka zakázaná.
 *
 * Kreslí dva prvky přímo do sloupce volajícího (fotku a řadu tlačítek), takže mezi nimi platí
 * jeho rozestup. Tři tlačítka se na úzký telefon nevejdou vedle sebe — co přeteče, jde pod.
 * [pickModifier] patří tlačítku Změnit fotku (cíl hledání v Nastavení).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun EditablePhoto(
    busy: Boolean,
    avatarSize: Dp,
    onPick: () -> Unit,
    onEmoji: () -> Unit,
    onDelete: (() -> Unit)?,
    deleteLabel: String,
    pickModifier: Modifier = Modifier,
    avatar: @Composable () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        avatar()
        if (busy) CircularWavyProgressIndicator(Modifier.size(avatarSize))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        TextButton(onClick = onPick, enabled = !busy, shapes = ButtonDefaults.shapes(), modifier = pickModifier) {
            Icon(painterResource(Res.drawable.photo_camera_24dp), contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(Res.string.edit_profile_change_photo))
        }
        TextButton(onClick = onEmoji, enabled = !busy, shapes = ButtonDefaults.shapes()) {
            Icon(painterResource(Res.drawable.mood_24dp), contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(Res.string.emoji_photo_open))
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete, enabled = !busy, shapes = ButtonDefaults.shapes()) {
                Text(deleteLabel)
            }
        }
    }
}
