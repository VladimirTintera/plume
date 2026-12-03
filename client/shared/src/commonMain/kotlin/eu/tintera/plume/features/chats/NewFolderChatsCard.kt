package eu.tintera.plume.features.chats

import eu.tintera.plume.core.ui.NoticeTone
import eu.tintera.plume.core.ui.NoticeCard
import eu.tintera.plume.core.ui.GroupActionText
import eu.tintera.plume.core.ui.GroupAction
import eu.tintera.plume.core.ui.ActionButtonGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.ui.FolderChatsSheet
import eu.tintera.plume.core.ui.folderIcon
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.folder_invite_join
import eu.tintera.plume.resources.folder_new_chats_hide
import eu.tintera.plume.resources.folder_new_chats_sheet
import eu.tintera.plume.resources.folder_new_chats_show
import eu.tintera.plume.resources.folder_new_chats_text
import eu.tintera.plume.resources.folder_new_chats_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Karta nad seznamem přidané sdílené složky: autor do ní přidal chaty. Stejný tvar a barvy jako
 * karta aktualizace — je to oznámení, které nic neblokuje. „Skrýt" nové chaty vezme jako viděné
 * (server je pak znovu nevydá), „Zobrazit" otevře výběr, ke kterým se připojit.
 */
@Composable
fun NewFolderChatsCard(
    state: NewFolderChats,
    onShow: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NoticeCard(
        tone = NoticeTone.Primary,
        icon = folderIcon(state.iconName),
        title = stringResource(Res.string.folder_new_chats_title),
        text = pluralStringResource(Res.plurals.folder_new_chats_text, state.chats.size, state.chats.size, state.title),
        modifier = modifier,
    ) { notice ->
        val accent = notice.accent
        val onAccent = notice.onAccent
        val hide = stringResource(Res.string.folder_new_chats_hide)
        val show = stringResource(Res.string.folder_new_chats_show)
        val hideColors = ButtonDefaults.textButtonColors(contentColor = accent)
        val showColors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent)
        ActionButtonGroup(
            listOf(
                GroupAction(hide, onHide, !state.busy, compressionLimit = ButtonDefaults.TextButtonContentPadding) { modifier, source ->
                    TextButton(onClick = onHide, modifier = modifier, enabled = !state.busy, colors = hideColors, interactionSource = source, shapes = ButtonDefaults.shapes()) {
                        GroupActionText(hide)
                    }
                },
                GroupAction(show, onShow, !state.busy) { modifier, source ->
                    Button(onClick = onShow, modifier = modifier, enabled = !state.busy, colors = showColors, interactionSource = source, shapes = ButtonDefaults.shapes()) {
                        GroupActionText(show)
                    }
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Výběr nových chatů složky, ke kterým se připojit — tentýž sheet jako náhled sdílené složky. */
@Composable
fun NewFolderChatsSheet(
    state: NewFolderChats,
    onToggle: (Long) -> Unit,
    onJoin: () -> Unit,
    onDismiss: () -> Unit,
) {
    FolderChatsSheet(
        iconName = state.iconName,
        title = state.title,
        titleEntities = state.titleEntities,
        description = stringResource(Res.string.folder_new_chats_sheet),
        chats = state.chats,
        selected = state.selected,
        onToggle = onToggle,
        footnote = null,
        confirmLabel = pluralStringResource(Res.plurals.folder_invite_join, state.selected.size, state.selected.size),
        confirmEnabled = state.selected.isNotEmpty(),
        busy = state.busy,
        onConfirm = onJoin,
        onDismiss = onDismiss,
    )
}
