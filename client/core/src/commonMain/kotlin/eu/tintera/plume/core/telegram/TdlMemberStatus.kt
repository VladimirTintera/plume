package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatMemberStatus
import dev.g000sha256.tdl.dto.ChatMemberStatusAdministrator
import dev.g000sha256.tdl.dto.ChatMemberStatusBanned
import dev.g000sha256.tdl.dto.ChatMemberStatusCreator
import dev.g000sha256.tdl.dto.ChatMemberStatusLeft
import dev.g000sha256.tdl.dto.ChatMemberStatusMember
import dev.g000sha256.tdl.dto.ChatMemberStatusRestricted
import dev.g000sha256.tdl.dto.ChatPermissions
import dev.g000sha256.tdl.toResult

/** Práva na druhy obsahu z `ChatPermissions`. Bere se jen to, co aplikace umí poslat. */
internal fun ChatPermissions.toContentAccess(): ContentAccess = ContentAccess(
    photos = canSendPhotos,
    videos = canSendVideos,
    documents = canSendDocuments,
    audios = canSendAudios,
    voiceNotes = canSendVoiceNotes,
    videoNotes = canSendVideoNotes,
    stickers = canSendOtherMessages,
    polls = canSendPolls,
    // „True, if the user can send polls and checklists" — jedno právo pro obojí.
    checklists = canSendPolls,
)

/**
 * Vlastní postavení ve skupině nebo kanálu; `null` v soukromém chatu i tam, kde ho zjistit nejde.
 * Oba dotazy jsou lokální — TDLib skupinu zná, když zná chat.
 */
internal suspend fun TdlClient.ownMemberStatus(chat: Chat): OwnMemberStatus? = when (val type = chat.type) {
    is ChatTypeSupergroup -> getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.status?.toOwn()
    // Převedená skupina (`isActive == false`) žije dál jako supergroup; do té staré se nepíše.
    is ChatTypeBasicGroup -> getBasicGroup(basicGroupId = type.basicGroupId).toResult().getOrNull()
        ?.let { group -> if (group.isActive) group.status.toOwn() else OwnMemberStatus.Left }
    else -> null
}

/** Je uživatel členem (i omezený nebo vlastník, který ze skupiny neodešel)? */
internal fun OwnMemberStatus?.isMember(): Boolean = when (this) {
    is OwnMemberStatus.Creator -> isMember
    is OwnMemberStatus.Admin, OwnMemberStatus.Member -> true
    is OwnMemberStatus.Restricted -> isMember
    OwnMemberStatus.Left, OwnMemberStatus.Banned, null -> false
}

/** Postavení uživatele ve skupině; `when` bez `else`, takže nový stav v TDLib rozbije překlad. */
private fun ChatMemberStatus.toOwn(): OwnMemberStatus = when (this) {
    is ChatMemberStatusCreator -> OwnMemberStatus.Creator(isMember = isMember)
    is ChatMemberStatusAdministrator -> OwnMemberStatus.Admin(
        canPostMessages = rights.canPostMessages,
        canChangeInfo = rights.canChangeInfo,
        canRestrictMembers = rights.canRestrictMembers,
        canPromoteMembers = rights.canPromoteMembers,
        canManageTags = rights.canManageTags,
        canInviteUsers = rights.canInviteUsers,
        canManageTopics = rights.canManageTopics,
        canDeleteMessages = rights.canDeleteMessages,
        canSendWelcomeMessages = rights.canSendWelcomeMessages,
    )
    is ChatMemberStatusMember -> OwnMemberStatus.Member
    is ChatMemberStatusRestricted -> OwnMemberStatus.Restricted(
        isMember = isMember,
        canSendMessages = permissions.canSendBasicMessages,
        content = permissions.toContentAccess(),
        canChangeInfo = permissions.canChangeInfo,
        canInviteUsers = permissions.canInviteUsers,
        canCreateTopics = permissions.canCreateTopics,
    )
    is ChatMemberStatusLeft -> OwnMemberStatus.Left
    is ChatMemberStatusBanned -> OwnMemberStatus.Banned
}
