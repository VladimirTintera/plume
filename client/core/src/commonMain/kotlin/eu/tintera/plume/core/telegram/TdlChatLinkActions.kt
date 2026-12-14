package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatMemberStatusAdministrator
import dev.g000sha256.tdl.dto.InternalLinkTypeBotStartInGroup
import dev.g000sha256.tdl.dto.LoginUrlInfoRequestConfirmation
import dev.g000sha256.tdl.dto.LoginUrlInfoOpen
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.MessageSenderUser
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** Otevírání a zakládání chatů z odkazů a uživatelských jmen nad TDLib; [TdlChatRepository] na ni deleguje [ChatLinkActions]. */
internal class TdlChatLinkActions(private val holder: TelegramClientHolder) : ChatLinkActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Chats")

    /** `when` bez `else`: nový druh odpovědi v novější TDLib má rozbít překlad. */
    override suspend fun externalLinkInfo(url: String): Result<LoginUrlPrompt> = runCatching {
        when (val info = client.getExternalLinkInfo(link = url).toResult().getOrThrow()) {
            is LoginUrlInfoOpen -> LoginUrlPrompt.Open(url = info.url, skipConfirmation = info.skipConfirmation)
            is LoginUrlInfoRequestConfirmation -> LoginUrlPrompt.Confirm(
                url = info.url,
                domain = info.domain,
                botName = client.botDisplayName(info.botUserId),
                requestWriteAccess = info.requestWriteAccess,
            )
        }
    }

    override suspend fun externalLoginUrl(url: String, allowWriteAccess: Boolean): Result<String> =
        client.getExternalLink(link = url, allowWriteAccess = allowWriteAccess).toResult().map { it.url }

    override suspend fun joinByInvite(link: String): Result<JoinResult> =
        client.joinChatByInviteLink(inviteLink = link).toResult().map { it.toJoinResult() }

    override suspend fun addFolderByInvite(link: String, chatIds: List<Long>): Result<Unit> =
        client.addChatFolderByInviteLink(inviteLink = link, chatIds = chatIds.toLongArray()).toResult().map { }
            .onFailure { logger.w(it) { "Sdílenou složku se nepodařilo přidat." } }

    override suspend fun chatByUsername(username: String): Result<Long> =
        client.searchPublicChat(username = username).toResult().map { it.id }

    override suspend fun supportChat(): Result<Long> =
        client.getSupportUser().toResult()
            .onFailure { logger.w(it) { "Uživatele podpory se nepodařilo zjistit." } }
            .mapCatching { user -> client.createPrivateChat(userId = user.id, force = false).toResult().getOrThrow().id }

    override suspend fun privateChat(userId: Long): Result<Long> =
        client.createPrivateChat(userId = userId, force = false).toResult().map { it.id }

    override suspend fun createSecretChat(userId: Long): Result<Long> =
        client.createNewSecretChat(userId = userId).toResult().map { it.id }

    override suspend fun closeSecretChat(chatId: Long): Result<Unit> = runCatching {
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSecret
            ?: error("Chat $chatId není tajný.")
        client.closeSecretChat(secretChatId = type.secretChatId).toResult().getOrThrow()
        Unit
    }

    override suspend fun addBotToGroup(url: String, groupChatId: Long): Result<Unit> = runCatching {
        val link = client.getInternalLinkType(link = url).toResult().getOrThrow() as? InternalLinkTypeBotStartInGroup
            ?: error("Odkaz nepřidává bota do skupiny.")
        val bot = client.searchPublicChat(username = link.botUsername).toResult().getOrThrow()
        val botUserId = (bot.type as? ChatTypePrivate)?.userId ?: error("Odkaz nevede na bota.")
        val rights = link.administratorRights
        if (rights != null) {
            // V základní skupině jmenovat jde jen člena; supergroupa bota přidá rovnou se jmenováním.
            val basicGroup = client.getChat(chatId = groupChatId).toResult().getOrThrow().type is ChatTypeBasicGroup
            if (basicGroup) {
                client.addChatMember(chatId = groupChatId, userId = botUserId, forwardLimit = 0).toResult().getOrThrow()
            }
            // Práva přesně z odkazu: bot si o ně řekl a uživatel je v potvrzení viděl jako „správce".
            client.setChatMemberStatus(
                chatId = groupChatId,
                memberId = MessageSenderUser(userId = botUserId),
                status = ChatMemberStatusAdministrator(canBeEdited = true, rights = rights),
            ).toResult().getOrThrow()
        } else {
            client.addChatMember(chatId = groupChatId, userId = botUserId, forwardLimit = 0).toResult().getOrThrow()
        }
        client.sendBotStartMessage(botUserId = botUserId, chatId = groupChatId, parameter = link.startParameter)
            .toResult().getOrThrow()
        Unit
    }

    override suspend fun inviteUsersToBot(botUserId: Long, userIds: List<Long>): Result<Unit> =
        client.inviteUsersToBot(botUserId = botUserId, userIds = userIds.toLongArray()).toResult().map { }
}

/** Bot jako „@jméno", jinak celé jméno; lokální dotaz, TDLib ho zná s odpovědí. */
internal suspend fun TdlClient.botDisplayName(userId: Long): String =
    getUser(userId = userId).toResult().getOrNull()?.let { user ->
        user.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }
            ?: listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ")
    }.orEmpty()
