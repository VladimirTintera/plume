package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger

import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import dev.g000sha256.tdl.dto.UpdateNewMessage
import dev.g000sha256.tdl.dto.StoryContent
import dev.g000sha256.tdl.dto.StoryContentPhoto
import dev.g000sha256.tdl.dto.StoryContentVideo
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.BotSetting
import dev.g000sha256.tdl.dto.BotSettingAllowsUsersToCreateTopics
import dev.g000sha256.tdl.dto.BotSettingCanConnectToBusiness
import dev.g000sha256.tdl.dto.BotSettingCanJoinGroups
import dev.g000sha256.tdl.dto.BotSettingCanManageBots
import dev.g000sha256.tdl.dto.BotSettingCanReadAllGroupMessages
import dev.g000sha256.tdl.dto.BotSettingHasTopicSidebar
import dev.g000sha256.tdl.dto.BotSettingHasTopics
import dev.g000sha256.tdl.dto.BotSettingInlineQueryPlaceholder
import dev.g000sha256.tdl.dto.BotSettingIsGuard
import dev.g000sha256.tdl.dto.BotSettingIsInline
import dev.g000sha256.tdl.dto.BotSettingNeedLocation
import dev.g000sha256.tdl.dto.BotSettingSupportsGuestQueries
import dev.g000sha256.tdl.dto.UpdateUser
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [BotManagement] nad TDLib; [TdlProfileRepository] na ni deleguje. */
internal class TdlBotManagement(private val holder: TelegramClientHolder) : BotManagement {
    private val client: TdlClient get() = holder.client

    override suspend fun ownedBots(): Result<List<OwnedBot>> = runCatching {
        client.getOwnedBots().toResult().getOrThrow().userIds.toList().mapNotNull { userId ->
            val user = client.getUser(userId = userId).toResult().getOrNull() ?: return@mapNotNull null
            val chatId = client.createPrivateChat(userId = userId, force = false).toResult().getOrNull()?.id ?: userId
            OwnedBot(
                userId = userId,
                chatId = chatId,
                name = user.fullName(),
                username = user.usernames?.activeUsernames?.firstOrNull(),
                avatarFileId = user.profilePhoto?.small?.id,
            )
        }
    }

    override fun ownedBotsLive(): Flow<Result<List<OwnedBot>>> = flow {
        // Chat s BotFatherem se zjistí jednou; nenajde-li se, zůstane jen první čtení.
        val botFather = botFatherChatId()
        emitAll(
            holder.changes { it is UpdateNewMessage && it.message.chatId == botFather && !it.message.isOutgoing }
                .map { ownedBots() },
        )
    }

    override suspend fun botFatherChatId(): Long? =
        client.searchPublicChat(username = BOT_FATHER_USERNAME).toResult()
            .onFailure { Logger.withTag("Bots").w(it) { "Chat s BotFatherem se nepodařilo najít." } }
            .getOrNull()?.id

    override suspend fun ownBot(botUserId: Long): Result<OwnBot> = runCatching {
        coroutineScope {
            val name = async { client.getBotName(botUserId = botUserId, languageCode = "").toResult().getOrThrow().text }
            val about = async { client.getBotInfoShortDescription(botUserId = botUserId, languageCode = "").toResult().getOrThrow().text }
            val description = async { client.getBotInfoDescription(botUserId = botUserId, languageCode = "").toResult().getOrThrow().text }
            val settings = settings(botUserId) ?: error("Bota $botUserId účet nevlastní.")
            val info = client.getUserFullInfo(userId = botUserId).toResult().getOrNull()?.botInfo
            val editUrl = info?.editCommandsLink?.let { client.getInternalLink(type = it, isHttp = true).toResult().getOrNull()?.url }
            OwnBot(
                texts = OwnBotTexts(name.await(), about.await(), description.await()),
                settings = settings,
                commands = info?.commands?.filterNotNull()?.map { OwnBotCommand(it.command, it.description) }.orEmpty(),
                editCommandsUrl = editUrl ?: BOT_FATHER_URL,
                editCommandsDirect = editUrl != null,
                hasMainWebApp = (client.getUser(userId = botUserId).toResult().getOrNull()?.type as? UserTypeBot)?.hasMainWebApp == true,
            )
        }
    }

    /** Jako pruh nad konverzací: odběr před prvním čtením, po updatu se bot čte znovu. */
    override fun ownBotSettings(botUserId: Long): Flow<OwnBotSettings?> =
        holder.changes { it is UpdateUser && it.user.id == botUserId }
            .map { settings(botUserId) }
            .distinctUntilChanged()

    override suspend fun setBotTexts(botUserId: Long, before: OwnBotTexts, after: OwnBotTexts): Result<Unit> = runCatching {
        if (after.name != before.name) {
            client.setBotName(botUserId = botUserId, languageCode = "", name = after.name).toResult().getOrThrow()
        }
        if (after.about != before.about) {
            client.setBotInfoShortDescription(botUserId = botUserId, languageCode = "", shortDescription = after.about)
                .toResult().getOrThrow()
        }
        if (after.description != before.description) {
            client.setBotInfoDescription(botUserId = botUserId, languageCode = "", description = after.description)
                .toResult().getOrThrow()
        }
    }

    override fun ownBotPhoto(botUserId: Long): Flow<OwnBotPhoto?> =
        holder.changes { it is UpdateUser && it.user.id == botUserId }
            .map {
                client.getUser(userId = botUserId).toResult().getOrNull()?.profilePhoto
                    ?.let { OwnBotPhoto(fileId = it.big.id, thumbnailFileId = it.small.id) }
            }
            .distinctUntilChanged()

    override suspend fun setBotPhoto(botUserId: Long, photo: ProfilePhotoFile?): Result<Unit> =
        client.setBotProfilePhoto(botUserId = botUserId, photo = photo?.toInputChatPhoto()).toResult().map { }

    override suspend fun ownBotPreviews(botUserId: Long): Result<List<OwnBotPreview>> =
        client.getBotMediaPreviews(botUserId = botUserId).toResult().map { found ->
            found.previews.filterNotNull().mapNotNull { it.content.toOwnPreview() }
        }

    override suspend fun addBotPreview(botUserId: Long, media: StoryMedia): Result<Unit> =
        client.addBotMediaPreview(botUserId = botUserId, languageCode = "", content = media.toInput()).toResult().map { }

    override suspend fun deleteBotPreview(botUserId: Long, fileId: Int): Result<Unit> =
        client.deleteBotMediaPreviews(botUserId = botUserId, languageCode = "", fileIds = intArrayOf(fileId)).toResult().map { }

    override suspend fun setBotSetting(botUserId: Long, change: OwnBotSetting): Result<Unit> =
        client.setBotSettings(botUserId = botUserId, settings = arrayOf(change.toTdl())).toResult().map { }

    /** `null` = není to bot, nebo ho účet nevlastní. */
    private suspend fun settings(botUserId: Long): OwnBotSettings? =
        (client.getUser(userId = botUserId).toResult().getOrNull()?.type as? UserTypeBot)
            ?.takeIf { it.canBeEdited }
            ?.let { bot ->
                OwnBotSettings(
                    canJoinGroups = bot.canJoinGroups,
                    canReadAllGroupMessages = bot.canReadAllGroupMessages,
                    isGuard = bot.isGuard,
                    isInline = bot.isInline,
                    inlinePlaceholder = bot.inlineQueryPlaceholder,
                    needLocation = bot.needLocation,
                    supportsGuestQueries = bot.supportsGuestQueries,
                    hasTopics = bot.hasTopics,
                    allowsUsersToCreateTopics = bot.allowsUsersToCreateTopics,
                    hasTopicSidebar = bot.hasTopicSidebar,
                    canConnectToBusiness = bot.canConnectToBusiness,
                    canManageBots = bot.canManageBots,
                )
            }
}

/** Bez `else`: nové nastavení v doméně musí rozbít překlad, ne tiše nic neposlat. */
private fun OwnBotSetting.toTdl(): BotSetting = when (this) {
    is OwnBotSetting.JoinGroups -> BotSettingCanJoinGroups(canJoinGroups = on)
    is OwnBotSetting.ReadAllGroupMessages -> BotSettingCanReadAllGroupMessages(canReadAllGroupMessages = on)
    is OwnBotSetting.Guard -> BotSettingIsGuard(isGuard = on)
    is OwnBotSetting.Inline -> BotSettingIsInline(isInline = on)
    is OwnBotSetting.InlinePlaceholder -> BotSettingInlineQueryPlaceholder(placeholder = text)
    is OwnBotSetting.NeedLocation -> BotSettingNeedLocation(needLocation = on)
    is OwnBotSetting.GuestQueries -> BotSettingSupportsGuestQueries(supportsGuestQueries = on)
    is OwnBotSetting.Topics -> BotSettingHasTopics(hasTopics = on)
    is OwnBotSetting.UsersCreateTopics -> BotSettingAllowsUsersToCreateTopics(allowsUsersToCreateTopics = on)
    is OwnBotSetting.TopicSidebar -> BotSettingHasTopicSidebar(hasTopicSidebar = on)
    is OwnBotSetting.ConnectToBusiness -> BotSettingCanConnectToBusiness(canConnectToBusiness = on)
    is OwnBotSetting.ManageBots -> BotSettingCanManageBots(canManageBots = on)
}

/**
 * Ukázka s id souboru, které `deleteBotMediaPreviews` čeká: u fotky největší velikost, u videa
 * samotné video (TDLib je bere jako hlavní soubor obsahu). Živé vysílání ukázka být nemůže.
 */
private fun StoryContent.toOwnPreview(): OwnBotPreview? = when (this) {
    is StoryContentPhoto -> photo.sizes.filterNotNull().maxByOrNull { it.width * it.height }?.let { largest ->
        photo.toMedia()?.let { OwnBotPreview(largest.photo.id, it) }
    }
    is StoryContentVideo -> OwnBotPreview(video.video.id, video.toMedia())
    else -> null
}
