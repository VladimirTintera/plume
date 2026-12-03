package eu.tintera.plume.features.profile

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.telegram.GroupPermissions
import eu.tintera.plume.core.ui.SwitchListItem
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.edit_chat_perm_change_info
import eu.tintera.plume.resources.edit_chat_perm_invite
import eu.tintera.plume.resources.edit_chat_perm_pin
import eu.tintera.plume.resources.edit_chat_perm_react
import eu.tintera.plume.resources.edit_chat_perm_send_documents
import eu.tintera.plume.resources.edit_chat_perm_send_messages
import eu.tintera.plume.resources.edit_chat_perm_send_photos
import eu.tintera.plume.resources.edit_chat_perm_send_polls
import eu.tintera.plume.resources.edit_chat_perm_send_stickers
import eu.tintera.plume.resources.edit_chat_perm_send_video_notes
import eu.tintera.plume.resources.edit_chat_perm_send_videos
import eu.tintera.plume.resources.edit_chat_perm_send_voice
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Přepínače práv skupiny, po řádku na právo — výchozí práva členů v úpravě skupiny i omezení
 * jednoho člena. Je to tentýž seznam, jen platí pro jiného adresáta, proto jeden výčet
 * ([Permission]); dřív byly obě obrazovky kopií dvanácti řádků. Řádky se skládají přímo do
 * bloku volajícího (`TitledGroup`, `GroupedColumn`), každý je jeden řádek bloku.
 */
@Composable
internal fun GroupPermissionSwitches(
    permissions: GroupPermissions,
    onChange: ((GroupPermissions) -> GroupPermissions) -> Unit,
) {
    Permission.entries.forEach { permission ->
        SwitchListItem(stringResource(permission.label), permissions[permission]) { value ->
            onChange { it.with(permission, value) }
        }
    }
}

/** Napřed co se smí posílat, pak co se smí dělat se skupinou — v tomhle pořadí se i ukazují. */
private enum class Permission(val label: StringResource) {
    SendMessages(Res.string.edit_chat_perm_send_messages),
    SendPhotos(Res.string.edit_chat_perm_send_photos),
    SendVideos(Res.string.edit_chat_perm_send_videos),
    SendDocuments(Res.string.edit_chat_perm_send_documents),
    SendVoiceNotes(Res.string.edit_chat_perm_send_voice),
    SendVideoNotes(Res.string.edit_chat_perm_send_video_notes),
    SendStickers(Res.string.edit_chat_perm_send_stickers),
    SendPolls(Res.string.edit_chat_perm_send_polls),
    React(Res.string.edit_chat_perm_react),
    InviteUsers(Res.string.edit_chat_perm_invite),
    PinMessages(Res.string.edit_chat_perm_pin),
    ChangeInfo(Res.string.edit_chat_perm_change_info),
}

private operator fun GroupPermissions.get(permission: Permission): Boolean = when (permission) {
    Permission.SendMessages -> sendMessages
    Permission.SendPhotos -> sendPhotos
    Permission.SendVideos -> sendVideos
    Permission.SendDocuments -> sendDocuments
    Permission.SendVoiceNotes -> sendVoiceNotes
    Permission.SendVideoNotes -> sendVideoNotes
    Permission.SendStickers -> sendStickers
    Permission.SendPolls -> sendPolls
    Permission.React -> react
    Permission.InviteUsers -> inviteUsers
    Permission.PinMessages -> pinMessages
    Permission.ChangeInfo -> changeInfo
}

private fun GroupPermissions.with(permission: Permission, value: Boolean): GroupPermissions = when (permission) {
    Permission.SendMessages -> copy(sendMessages = value)
    Permission.SendPhotos -> copy(sendPhotos = value)
    Permission.SendVideos -> copy(sendVideos = value)
    Permission.SendDocuments -> copy(sendDocuments = value)
    Permission.SendVoiceNotes -> copy(sendVoiceNotes = value)
    Permission.SendVideoNotes -> copy(sendVideoNotes = value)
    Permission.SendStickers -> copy(sendStickers = value)
    Permission.SendPolls -> copy(sendPolls = value)
    Permission.React -> copy(react = value)
    Permission.InviteUsers -> copy(inviteUsers = value)
    Permission.PinMessages -> copy(pinMessages = value)
    Permission.ChangeInfo -> copy(changeInfo = value)
}
