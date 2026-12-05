package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ReactionTypeCustomEmoji
import dev.g000sha256.tdl.dto.ReactionTypeEmoji
import dev.g000sha256.tdl.dto.ChatAvailableReactionsSome
import dev.g000sha256.tdl.dto.ChatAvailableReactionsAll
import dev.g000sha256.tdl.dto.ChatAvailableReactions
import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ChatPermissions

/** Nastavení skupiny a kanálu nad TDLib; [TdlProfileRepository] na ni deleguje [GroupSettingsActions]. */
internal class TdlGroupSettingsActions(private val holder: TelegramClientHolder) : GroupSettingsActions {
    private val client: TdlClient get() = holder.client

    override suspend fun setTitle(chatId: Long, title: String): Result<Unit> =
        client.setChatTitle(chatId = chatId, title = title).toResult().map { }

    override suspend fun setDescription(chatId: Long, description: String): Result<Unit> =
        client.setChatDescription(chatId = chatId, description = description).toResult().map { }

    override suspend fun setPhoto(chatId: Long, photo: ProfilePhotoFile): Result<Unit> =
        client.setChatPhoto(chatId = chatId, photo = photo.toInputChatPhoto()).toResult().map { }

    /** `photo = null` fotku odebere — jiné volání na to TDLib nemá. */
    override suspend fun deletePhoto(chatId: Long): Result<Unit> =
        client.setChatPhoto(chatId = chatId, photo = null).toResult().map { }

    override suspend fun setUsername(chatId: Long, username: String): Result<Unit> = runCatching {
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup
            ?: error("Veřejné jméno má jen supergroupa nebo kanál.")
        client.setSupergroupUsername(supergroupId = type.supergroupId, username = username).toResult().getOrThrow()
        Unit
    }

    override suspend fun checkUsername(chatId: Long, username: String): Result<UsernameCheck> {
        // Základní skupinu TDLib nebere — ta veřejné jméno dostane až jako supergroupa, a pro
        // chat, který ještě není, se ptá nulou (stejně jako při zakládání).
        val basic = chatId != 0L && client.getChat(chatId = chatId).toResult().getOrNull()?.type is ChatTypeBasicGroup
        return client.checkChatUsername(chatId = if (basic) 0 else chatId, username = username)
            .toResult().map { it.toUsernameCheck() }
    }

    override suspend fun setPermissions(chatId: Long, permissions: GroupPermissions): Result<Unit> = runCatching {
        // Celým objektem: co aplikace nenabízí, se přenese z aktuálního stavu.
        val current = client.getChat(chatId = chatId).toResult().getOrThrow().permissions
        client.setChatPermissions(chatId = chatId, permissions = current.merged(permissions))
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun setSlowMode(chatId: Long, seconds: Int): Result<Unit> =
        client.setChatSlowModeDelay(chatId = chatId, slowModeDelay = seconds).toResult().map { }

    override suspend fun setReactions(chatId: Long, reactions: ChatReactions): Result<Unit> = runCatching {
        val current = client.getChat(chatId = chatId).toResult().getOrThrow().availableReactions
        val available = if (reactions.all) {
            ChatAvailableReactionsAll(maxReactionCount = current.maxReactionCount())
        } else {
            // Vlastní emoji reakce aplikace vybrat neumí, takže je nesmí ani smazat.
            val custom = (current as? ChatAvailableReactionsSome)?.reactions?.filterIsInstance<ReactionTypeCustomEmoji>().orEmpty()
            ChatAvailableReactionsSome(
                reactions = (reactions.emojis.map { ReactionTypeEmoji(emoji = it) } + custom).toTypedArray(),
                maxReactionCount = current.maxReactionCount(),
            )
        }
        client.setChatAvailableReactions(chatId = chatId, availableReactions = available).toResult().getOrThrow()
        Unit
    }

    override suspend fun setGroupToggle(chatId: Long, toggle: GroupToggle, value: Boolean): Result<Unit> = runCatching {
        if (toggle == GroupToggle.ProtectedContent) {
            client.toggleChatHasProtectedContent(chatId = chatId, hasProtectedContent = value).toResult().getOrThrow()
            return@runCatching
        }
        if (toggle == GroupToggle.DirectMessages) {
            // Placené zprávy aplikace neumí poslat ani nastavit, takže se zapíná zdarma.
            client.setChatDirectMessagesGroup(chatId = chatId, isEnabled = value, paidMessageStarCount = 0)
                .toResult().getOrThrow()
            return@runCatching
        }
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup
            ?: error("Chat $chatId není supergroup ani kanál.")
        val id = type.supergroupId
        val result = when (toggle) {
            GroupToggle.AllHistory -> client.toggleSupergroupIsAllHistoryAvailable(supergroupId = id, isAllHistoryAvailable = value)
            GroupToggle.JoinToSend -> client.toggleSupergroupJoinToSendMessages(supergroupId = id, joinToSendMessages = value)
            // Bez strážního bota a bez zásahu do existujících pozvánek — ty mají schvalování vlastní.
            GroupToggle.JoinByRequest -> client.toggleSupergroupJoinByRequest(
                supergroupId = id,
                joinByRequest = value,
                guardBotUserId = 0,
                applyToInviteLinks = false,
            )
            GroupToggle.HiddenMembers -> client.toggleSupergroupHasHiddenMembers(supergroupId = id, hasHiddenMembers = value)
            GroupToggle.AggressiveAntiSpam ->
                client.toggleSupergroupHasAggressiveAntiSpamEnabled(supergroupId = id, hasAggressiveAntiSpamEnabled = value)
            GroupToggle.SignMessages, GroupToggle.ShowMessageSender -> {
                val current = client.getSupergroup(supergroupId = id).toResult().getOrThrow()
                val sign = if (toggle == GroupToggle.SignMessages) value else current.signMessages
                // Profily autorů bez podpisů nedávají smysl; vypnuté podpisy je vypnou taky.
                val show = sign && (if (toggle == GroupToggle.ShowMessageSender) value else current.showMessageSender)
                client.toggleSupergroupSignMessages(supergroupId = id, signMessages = sign, showMessageSender = show)
            }
            GroupToggle.ProtectedContent, GroupToggle.DirectMessages -> error("vyřízeno výš")
        }
        result.toResult().getOrThrow()
        Unit
    }

    override suspend fun setStickerSet(chatId: Long, setId: Long?): Result<Unit> = runCatching {
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup
            ?: error("Sadu samolepek má jen supergroupa.")
        client.setSupergroupStickerSet(supergroupId = type.supergroupId, stickerSetId = setId ?: 0)
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun setDiscussionGroup(channelId: Long, groupId: Long?): Result<Unit> =
        client.setChatDiscussionGroup(chatId = channelId, discussionChatId = groupId ?: 0).toResult().map { }

    override suspend fun setUnrestrictBoostCount(chatId: Long, count: Int): Result<Unit> = runCatching {
        client.setSupergroupUnrestrictBoostCount(supergroupId = supergroupIdOf(chatId), unrestrictBoostCount = count)
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun setSponsoredMessages(chatId: Long, enabled: Boolean): Result<Unit> = runCatching {
        client.toggleSupergroupCanHaveSponsoredMessages(supergroupId = supergroupIdOf(chatId), canHaveSponsoredMessages = enabled)
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun setMainProfileTab(chatId: Long, tab: ProfileMainTab): Result<Unit> = runCatching {
        client.setSupergroupMainProfileTab(supergroupId = supergroupIdOf(chatId), mainProfileTab = tab.toTdl())
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun upgradeToSupergroup(chatId: Long): Result<Long> =
        client.upgradeBasicGroupChatToSupergroupChat(chatId = chatId).toResult().map { it.id }

    override suspend fun convertToBroadcastGroup(supergroupId: Long): Result<Unit> =
        client.toggleSupergroupIsBroadcastGroup(supergroupId = supergroupId).toResult().map { }

    override suspend fun deleteChatForAll(chatId: Long): Result<Unit> =
        client.deleteChat(chatId = chatId).toResult().map { }

    private suspend fun supergroupIdOf(chatId: Long): Long =
        (client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup)?.supergroupId
            ?: error("Chat $chatId není supergroup ani kanál.")

    private fun ChatAvailableReactions.maxReactionCount(): Int = when (this) {
        is ChatAvailableReactionsAll -> maxReactionCount
        is ChatAvailableReactionsSome -> maxReactionCount
    }
}

/**
 * Nová práva nad těmi současnými. Pojmenované argumenty, jako u všeho generovaného: upstream
 * do `ChatPermissions` přidává pole a poziční volání by se tiše rozsypalo.
 */
internal fun ChatPermissions.merged(next: GroupPermissions) = ChatPermissions(
    canSendBasicMessages = next.sendMessages,
    canSendAudios = canSendAudios,
    canSendDocuments = next.sendDocuments,
    canSendPhotos = next.sendPhotos,
    canSendVideos = next.sendVideos,
    canSendVideoNotes = next.sendVideoNotes,
    canSendVoiceNotes = next.sendVoiceNotes,
    canSendPolls = next.sendPolls,
    canSendOtherMessages = next.sendStickers,
    canAddLinkPreviews = canAddLinkPreviews,
    canReactToMessages = next.react,
    canEditTag = canEditTag,
    canChangeInfo = next.changeInfo,
    canInviteUsers = next.inviteUsers,
    canPinMessages = next.pinMessages,
    canCreateTopics = canCreateTopics,
)
