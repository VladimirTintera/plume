package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.SupergroupFullInfo
import dev.g000sha256.tdl.dto.Supergroup
import dev.g000sha256.tdl.dto.ReactionTypeEmoji
import dev.g000sha256.tdl.dto.ChatAvailableReactionsSome
import dev.g000sha256.tdl.dto.ChatAvailableReactionsAll
import dev.g000sha256.tdl.dto.ChatAvailableReactions
import kotlinx.coroutines.flow.filter
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.SupergroupMembersFilterBanned
import dev.g000sha256.tdl.dto.SupergroupMembersFilterRestricted
import dev.g000sha256.tdl.toResult

/** Údaje pro úpravu chatu nad TDLib; [TdlProfileRepository] na ni deleguje [ChatEditingQueries]. */
internal class TdlChatEditingQueries(private val holder: TelegramClientHolder) : ChatEditingQueries {
    private val client: TdlClient get() = holder.client

    override suspend fun editableChat(chatId: Long): Result<EditableChat> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val isChannel = (chat.type as? ChatTypeSupergroup)?.isChannel == true
        val supergroup = (chat.type as? ChatTypeSupergroup)?.let {
            client.getSupergroup(supergroupId = it.supergroupId).toResult().getOrNull()
        }
        val supergroupInfo = (chat.type as? ChatTypeSupergroup)?.let {
            client.getSupergroupFullInfo(supergroupId = it.supergroupId).toResult().getOrNull()
        }
        val description = when (val type = chat.type) {
            is ChatTypeBasicGroup ->
                client.getBasicGroupFullInfo(basicGroupId = type.basicGroupId).toResult().getOrNull()?.description
            is ChatTypeSupergroup -> supergroupInfo?.description
            else -> null
        }
        val linkedChat = supergroupInfo?.linkedChatId?.takeIf { it != 0L }?.let { linkedId ->
            client.getChat(chatId = linkedId).toResult().getOrNull()
                ?.let { LinkedChat(chatId = it.id, title = it.title, photoFileId = it.photo?.small?.id) }
        }
        val stickerSet = supergroupInfo?.stickerSetId?.takeIf { it != 0L }?.let { setId ->
            client.getStickerSet(setId = setId).toResult().getOrNull()?.let { set ->
                StickerSetSummary(
                    id = set.id,
                    title = set.title,
                    cover = set.stickers.filterNotNull().firstOrNull()?.toMedia(),
                    size = set.stickers.size,
                )
            }
        }
        val isBasicGroup = chat.type is ChatTypeBasicGroup
        // Převedená základní skupina (`isActive == false`) se hlásí jako opuštěná, takže `owner`
        // u ní vyjde `false` — upravuje se už ta nová.
        val own = client.ownMemberStatus(chat)
        val owner = (supergroup != null || isBasicGroup) && (own as? OwnMemberStatus.Creator)?.isMember == true
        val rights = chatEditRights(
            isChannel = isChannel,
            status = own,
            membersCanChangeInfo = chat.permissions.canChangeInfo,
        )
        EditableChat(
            chatId = chatId,
            title = chat.title,
            description = description.orEmpty(),
            photoFileId = chat.photo?.big?.id,
            photoThumbnailFileId = chat.photo?.small?.id,
            isChannel = isChannel,
            rights = rights,
            permissions = chat.permissions.toGroupPermissions(),
            isForum = supergroup?.isForum == true,
            canToggleForum = owner && !isChannel && supergroup?.hasLinkedChat != true,
            isBasicGroup = isBasicGroup,
            username = supergroup?.usernames?.editableUsername.orEmpty(),
            canChangeUsername = owner,
            linkedChat = linkedChat,
            canSetDiscussion = isChannel && rights.canChangeInfo,
            stickerSet = stickerSet,
            canSetStickerSet = !isChannel && supergroupInfo?.canSetStickerSet == true,
            canDeleteForAll = chat.canBeDeletedForAllUsers,
            canViewEventLog = supergroup != null && (own is OwnMemberStatus.Admin || (own as? OwnMemberStatus.Creator)?.isMember == true),
            canGetStatistics = supergroupInfo?.canGetStatistics == true,
            supergroupId = (chat.type as? ChatTypeSupergroup)?.supergroupId?.takeIf { !isChannel },
            isOwner = owner,
            isBroadcastGroup = supergroup?.isBroadcastGroup == true,
            settings = chat.memberGroupKind()?.let { kind ->
                groupSettings(chat, kind, own, supergroup, supergroupInfo, sponsoredBoosts = { sponsoredBoostLevels(chat.id) })
            } ?: GroupSettings(),
            moderation = (chat.type as? ChatTypeSupergroup)?.takeIf { own.canModerate() }?.let { type ->
                MemberModeration(
                    restrictedCount = if (isChannel) null else removedCount(type.supergroupId, MemberFilter.Restricted),
                    bannedCount = removedCount(type.supergroupId, MemberFilter.Banned),
                )
            },
        )
    }

    /**
     * Kolik je omezených / vyhozených — `totalCount` téhož dotazu, jakým se čte seznam.
     * **`SupergroupFullInfo.restrictedCount` / `bannedCount` NE**: TDLib ho drží v keši
     * a po omezení člena ukazoval „Nikdo" ještě minutu, zatímco seznam už člověka měl.
     */
    private suspend fun removedCount(supergroupId: Long, filter: MemberFilter): Int =
        client.getSupergroupMembers(
            supergroupId = supergroupId,
            filter = if (filter == MemberFilter.Banned) SupergroupMembersFilterBanned(query = "") else SupergroupMembersFilterRestricted(query = ""),
            offset = 0,
            limit = 1,
        ).toResult().getOrNull()?.totalCount ?: 0

    /**
     * Současná úroveň kanálu a úroveň, od které jdou vypnout reklamy — dva dotazy, proto jen
     * pro vlastníka kanálu ([groupSettings] je volá, až když se reklamy nabízejí). `null` =
     * server neodpověděl; vypnutí se pak nenabídne.
     */
    private suspend fun sponsoredBoostLevels(chatId: Long): Pair<Int, Int>? {
        val level = client.getChatBoostStatus(chatId = chatId).toResult().getOrNull()?.level ?: return null
        val min = client.getChatBoostFeatures(isChannel = true).toResult().getOrNull()
            ?.minSponsoredMessageDisableBoostLevel ?: return null
        return level to min
    }

    /** Současné nastavení, zúžené na to, co [groupSettingsOffer] nabídne. */
    private suspend fun groupSettings(
        chat: Chat,
        kind: MemberGroupKind,
        own: OwnMemberStatus?,
        supergroup: Supergroup?,
        info: SupergroupFullInfo?,
        sponsoredBoosts: suspend () -> Pair<Int, Int>?,
    ): GroupSettings {
        val offer = groupSettingsOffer(
            kind = kind,
            own = own,
            isPublic = supergroup?.usernames?.activeUsernames?.any { it.isNotEmpty() } == true,
            hasLinkedChat = supergroup?.hasLinkedChat == true,
            joinToSendMessages = supergroup?.joinToSendMessages == true,
            canHideMembers = info?.canHideMembers == true,
            canToggleAntiSpam = info?.canToggleAggressiveAntiSpam == true,
        )
        fun value(toggle: GroupToggle): Boolean = when (toggle) {
            GroupToggle.AllHistory -> info?.isAllHistoryAvailable == true
            GroupToggle.JoinToSend -> supergroup?.joinToSendMessages == true
            GroupToggle.JoinByRequest -> supergroup?.joinByRequest == true
            GroupToggle.HiddenMembers -> info?.hasHiddenMembers == true
            GroupToggle.AggressiveAntiSpam -> info?.hasAggressiveAntiSpamEnabled == true
            GroupToggle.SignMessages -> supergroup?.signMessages == true
            GroupToggle.ShowMessageSender -> supergroup?.showMessageSender == true
            GroupToggle.DirectMessages -> supergroup?.hasDirectMessagesGroup == true
            GroupToggle.ProtectedContent -> chat.hasProtectedContent
        }
        return GroupSettings(
            slowModeDelay = info?.slowModeDelay?.takeIf { offer.slowMode },
            toggles = offer.toggles.associateWith(::value),
            reactions = chat.availableReactions.toChatReactions().takeIf { offer.reactions },
            unrestrictBoostCount = info?.unrestrictBoostCount?.takeIf { offer.unrestrictBoosts },
            sponsoredMessages = if (offer.sponsoredMessages && info != null) {
                val levels = sponsoredBoosts()
                SponsoredMessagesSetting(
                    enabled = info.canHaveSponsoredMessages,
                    level = levels?.first ?: 0,
                    // Neznámá mez = vypnout nejde (úroveň 0 by ji jinak „splnila").
                    minLevel = levels?.second ?: Int.MAX_VALUE,
                )
            } else null,
            mainTab = MainTabSetting(info?.mainProfileTab?.toDomain()).takeIf { offer.mainTab && info != null },
        )
    }

    private fun ChatAvailableReactions.toChatReactions(): ChatReactions = when (this) {
        is ChatAvailableReactionsAll -> ChatReactions(all = true)
        is ChatAvailableReactionsSome -> ChatReactions(
            all = false,
            emojis = reactions.mapNotNull { (it as? ReactionTypeEmoji)?.emoji },
        )
    }

    /** Smí číst a rušit omezení a vyhození — stejné právo, jaké chce `banChatMember`. */
    private fun OwnMemberStatus?.canModerate(): Boolean = when (this) {
        is OwnMemberStatus.Creator -> isMember
        is OwnMemberStatus.Admin -> canRestrictMembers
        else -> false
    }
}

/** Druh chatu z pohledu správy členů; `null` = soukromý chat, tam se nespravuje nic. */
internal fun Chat.memberGroupKind(): MemberGroupKind? = when (val type = type) {
    is ChatTypeBasicGroup -> MemberGroupKind.BasicGroup
    is ChatTypeSupergroup -> if (type.isChannel) MemberGroupKind.Channel else MemberGroupKind.Supergroup
    is ChatTypePrivate, is ChatTypeSecret -> null
}
