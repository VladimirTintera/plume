package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.CanTransferOwnershipResultOk
import dev.g000sha256.tdl.dto.CanTransferOwnershipResultPasswordNeeded
import dev.g000sha256.tdl.dto.CanTransferOwnershipResultPasswordTooFresh
import dev.g000sha256.tdl.dto.CanTransferOwnershipResultSessionTooFresh
import dev.g000sha256.tdl.dto.ChatMemberStatusMember
import dev.g000sha256.tdl.dto.ChatMemberStatusRestricted
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Duration
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatMemberStatusAdministrator
import dev.g000sha256.tdl.dto.ChatMemberStatusLeft
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ChatAdministratorRights

/** Správa členů nad TDLib; [TdlProfileRepository] na ni deleguje [MemberManagementActions]. */
internal class TdlMemberManagementActions(private val holder: TelegramClientHolder) : MemberManagementActions {
    private val client: TdlClient get() = holder.client

    override suspend fun setAdminRights(chatId: Long, userId: Long, rights: AdminRights): Result<Unit> = runCatching {
        val memberId = MessageSenderUser(userId = userId)
        val status = if (rights.any) {
            // Celým objektem: co aplikace nenabízí, se přenese ze současných práv správce.
            val current = client.getChatMember(chatId = chatId, memberId = memberId).toResult()
                .getOrNull()?.status as? ChatMemberStatusAdministrator
            ChatMemberStatusAdministrator(
                canBeEdited = current?.canBeEdited ?: true,
                rights = (current?.rights ?: emptyAdministratorRights()).merged(rights),
            )
        } else {
            // Bez jediného práva je to sesazení na běžného člena; vlastní volání na to není.
            ChatMemberStatusMember(memberUntilDate = FOREVER)
        }
        client.setChatMemberStatus(chatId = chatId, memberId = memberId, status = status).toResult().getOrThrow()
        Unit
    }

    override suspend fun restrictMember(
        chatId: Long,
        userId: Long,
        permissions: GroupPermissions,
        duration: Duration?,
        keepUntil: Int?,
    ): Result<Unit> = runCatching {
        val memberId = MessageSenderUser(userId = userId)
        val now = Clock.System.now().epochSeconds
        // Základ jsou jeho současná práva (u neomezeného výchozí práva skupiny), aby se
        // nepřepsalo to, co aplikace nenabízí — stejně jako u `setPermissions`.
        val current = (client.getChatMember(chatId = chatId, memberId = memberId).toResult()
            .getOrNull()?.status as? ChatMemberStatusRestricted)?.permissions
            ?: client.getChat(chatId = chatId).toResult().getOrThrow().permissions
        client.setChatMemberStatus(
            chatId = chatId,
            memberId = memberId,
            status = ChatMemberStatusRestricted(
                // Omezený člen ve skupině zůstává; vyhození je `banMember`.
                isMember = true,
                restrictedUntilDate = keepUntil?.let { keptUntilDate(it, now) } ?: untilDate(duration, now),
                permissions = current.merged(permissions),
            ),
        ).toResult().getOrThrow()
        Unit
    }

    /** Návrat mezi běžné členy: od té chvíle platí výchozí práva skupiny. */
    override suspend fun unrestrictMember(chatId: Long, userId: Long): Result<Unit> =
        client.setChatMemberStatus(
            chatId = chatId,
            memberId = MessageSenderUser(userId = userId),
            status = ChatMemberStatusMember(memberUntilDate = FOREVER),
        ).toResult().map { }

    /**
     * `banChatMember`, ne `setChatMemberStatus` — jen ono umí dobu a rozhodnutí o zprávách.
     * `revokeMessages = false`: co po něm zůstalo, zůstane. Mazání celé historie je jiná věc
     * a v nabídce hned vedle vyhození by se na něj dalo ťuknout omylem.
     */
    override suspend fun banMember(chatId: Long, userId: Long, duration: Duration?): Result<Unit> =
        client.banChatMember(
            chatId = chatId,
            memberId = MessageSenderUser(userId = userId),
            bannedUntilDate = untilDate(duration, Clock.System.now().epochSeconds),
            revokeMessages = false,
        ).toResult().map { }

    /** Zpět na „opustil": vyhození přestane platit, ale do skupiny se tím nikdo nepřidá. */
    override suspend fun unbanMember(chatId: Long, userId: Long): Result<Unit> =
        client.setChatMemberStatus(
            chatId = chatId,
            memberId = MessageSenderUser(userId = userId),
            status = ChatMemberStatusLeft(),
        ).toResult().map { }

    override suspend fun setMemberTag(chatId: Long, userId: Long, tag: String): Result<Unit> =
        client.setChatMemberTag(chatId = chatId, userId = userId, tag = tag).toResult().map { }

    override suspend fun canTransferOwnership(): Result<OwnershipTransferCheck> =
        client.canTransferOwnership().toResult().map { result ->
            // Bez `else`: nový důvod v novější TDLib má rozbít překlad, ne tiše projít jako „jde to".
            when (result) {
                is CanTransferOwnershipResultOk -> OwnershipTransferCheck.Ready
                is CanTransferOwnershipResultPasswordNeeded -> OwnershipTransferCheck.PasswordNeeded
                is CanTransferOwnershipResultPasswordTooFresh ->
                    OwnershipTransferCheck.TooFresh(result.retryAfter)
                is CanTransferOwnershipResultSessionTooFresh ->
                    OwnershipTransferCheck.TooFresh(result.retryAfter)
            }
        }

    /** Heslo jde rovnou do TDLib a nikde se nedrží — ani v logu, ani ve stavu obrazovky. */
    override suspend fun transferOwnership(chatId: Long, userId: Long, password: String): Result<Unit> =
        client.transferChatOwnership(chatId = chatId, userId = userId, password = password).toResult().map { }

    override suspend fun addMembers(chatId: Long, userIds: List<Long>): Result<List<Long>> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val failed = if (chat.type is ChatTypeBasicGroup) {
            // Základní skupina bere jen po jednom; první chyba (ne soukromí) zastaví zbytek a ohlásí se.
            userIds.flatMap { userId ->
                client.addChatMember(chatId = chatId, userId = userId, forwardLimit = BASIC_GROUP_HISTORY)
                    .toResult().getOrThrow().failedToAddMembers.toList()
            }
        } else {
            client.addChatMembers(chatId = chatId, userIds = userIds.toLongArray())
                .toResult().getOrThrow().failedToAddMembers.toList()
        }
        failed.filterNotNull().map { it.userId }
    }

    override suspend fun botsAmong(userIds: List<Long>): List<Long> = userIds.filter { userId ->
        client.getUser(userId = userId).toResult().getOrNull()?.type is UserTypeBot
    }

    override suspend fun sendInviteLink(userIds: List<Long>, link: String): Result<Unit> = runCatching {
        // Server odkaz v textu sám neoznačí; bez entity by u příjemce nešel ťuknout.
        val entities = client.getTextEntities(text = link).toResult().getOrNull()?.entities ?: emptyArray()
        userIds.forEach { userId ->
            val chat = client.createPrivateChat(userId = userId, force = false).toResult().getOrThrow()
            client.sendMessage(
                chatId = chat.id,
                topicId = null,
                replyTo = null,
                options = null,
                replyMarkup = null,
                inputMessageContent = InputMessageText(
                    text = FormattedText(text = link, entities = entities),
                    linkPreviewOptions = null,
                    clearDraft = false,
                ),
            ).toResult().getOrThrow()
        }
    }
}

/** Nový správce: všechno vypnuté, a teprve na to se položí vybraná práva. */
private fun emptyAdministratorRights() = ChatAdministratorRights(
    canManageChat = false,
    canChangeInfo = false,
    canPostMessages = false,
    canEditMessages = false,
    canDeleteMessages = false,
    canInviteUsers = false,
    canRestrictMembers = false,
    canPinMessages = false,
    canManageTopics = false,
    canPromoteMembers = false,
    canManageVideoChats = false,
    canPostStories = false,
    canEditStories = false,
    canDeleteStories = false,
    canManageDirectMessages = false,
    canManageTags = false,
    canSendWelcomeMessages = false,
    isAnonymous = false,
)

/**
 * Vybraná práva nad těmi současnými. Pojmenované argumenty, jako u všeho generovaného.
 *
 * `canManageChat` je v Telegramu implicitní právo každého správce (přístup ke statistikám
 * a k seznamu členů), takže se drží podle toho, jestli správcem vůbec zůstává.
 */
private fun ChatAdministratorRights.merged(next: AdminRights) = ChatAdministratorRights(
    canManageChat = next.any,
    canChangeInfo = next.changeInfo,
    canPostMessages = next.postMessages,
    canEditMessages = next.editMessages,
    canDeleteMessages = next.deleteMessages,
    canInviteUsers = next.inviteUsers,
    canRestrictMembers = next.restrictMembers,
    canPinMessages = next.pinMessages,
    canManageTopics = next.manageTopics,
    canPromoteMembers = next.promoteMembers,
    canManageVideoChats = canManageVideoChats,
    canPostStories = canPostStories,
    canEditStories = canEditStories,
    canDeleteStories = canDeleteStories,
    canManageDirectMessages = canManageDirectMessages,
    canManageTags = canManageTags,
    canSendWelcomeMessages = canSendWelcomeMessages,
    isAnonymous = next.anonymous,
)
