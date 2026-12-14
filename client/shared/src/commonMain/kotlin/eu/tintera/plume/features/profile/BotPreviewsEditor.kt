package eu.tintera.plume.features.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.OwnBotPreview
import eu.tintera.plume.core.ui.ConfirmDialog
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.add_24dp
import eu.tintera.plume.resources.bot_edit_preview_add
import eu.tintera.plume.resources.bot_edit_preview_delete
import eu.tintera.plume.resources.bot_edit_preview_delete_body
import eu.tintera.plume.resources.bot_edit_previews_help
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.delete_24dp
import eu.tintera.plume.resources.edit_profile_delete_photo_confirm
import eu.tintera.plume.resources.profile_app_previews
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Ukázky mini aplikace v úpravě vlastního bota (`addBotMediaPreview`, `deleteBotMediaPreviews`):
 * tatáž řada jako v profilu ([AppPreviewTile]), na začátku dlaždice Přidat (nová ukázka jde na
 * začátek, jako u serveru) a u každé křížek se smazáním po potvrzení. Jen u bota s mini aplikací.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BotPreviewsEditor(viewModel: BotEditViewModel) {
    val previews = viewModel.previews ?: return
    val picker = rememberAttachmentPicker(onPicked = viewModel::addPreview, onError = viewModel::reportError)
    var deleting by remember { mutableStateOf<OwnBotPreview?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.profile_app_previews),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp).semantics { heading() },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "add") {
                val label = stringResource(Res.string.bot_edit_preview_add)
                AppPreviewTile(media = null, modifier = Modifier.clickable(enabled = !viewModel.previewsBusy, onClickLabel = label) { picker.pickMedia() }) {
                    if (viewModel.previewsBusy) LoadingIndicator() else Icon(painterResource(Res.drawable.add_24dp), contentDescription = label)
                }
            }
            items(previews, key = { it.fileId }) { preview ->
                AppPreviewTile(preview.media) {
                    FilledTonalIconButton(
                        onClick = { deleting = preview },
                        enabled = !viewModel.previewsBusy,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp),
                    ) {
                        Icon(painterResource(Res.drawable.close_24dp), contentDescription = stringResource(Res.string.bot_edit_preview_delete))
                    }
                }
            }
        }
        Text(
            stringResource(Res.string.bot_edit_previews_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    deleting?.let { preview ->
        ConfirmDialog(
            title = stringResource(Res.string.bot_edit_preview_delete),
            text = stringResource(Res.string.bot_edit_preview_delete_body),
            confirmLabel = stringResource(Res.string.edit_profile_delete_photo_confirm),
            onConfirm = {
                deleting = null
                viewModel.deletePreview(preview.fileId)
            },
            onDismiss = { deleting = null },
            icon = Res.drawable.delete_24dp,
            destructive = true,
        )
    }
}
