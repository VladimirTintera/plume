package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.StoryContentPhoto
import dev.g000sha256.tdl.dto.StoryContentVideo
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.dto.CollectibleItemTypePhoneNumber
import dev.g000sha256.tdl.dto.CollectibleItemTypeUsername
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.Supergroup
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult

/** Související chaty nad TDLib; [TdlProfileRepository] na ni deleguje [RelatedChatsActions]. */
internal class TdlRelatedChatsActions(private val holder: TelegramClientHolder) : RelatedChatsActions {
    private val client: TdlClient get() = holder.client

    override suspend fun commonGroups(userId: Long): Result<List<RelatedChat>> = runCatching {
        val found = client.getGroupsInCommon(userId = userId, offsetChatId = 0, limit = RELATED_CHATS_LIMIT)
            .toResult().getOrThrow()
        found.chatIds.toList().mapNotNull { relatedChat(it) }
    }

    override suspend fun similarChannels(chatId: Long): Result<List<RelatedChat>> = runCatching {
        val found = client.getChatSimilarChats(chatId = chatId).toResult().getOrThrow()
        found.chatIds.toList().take(RELATED_CHATS_LIMIT).mapNotNull { relatedChat(it) }
    }

    override suspend fun similarBots(botUserId: Long): Result<List<RelatedChat>> = runCatching {
        val found = client.getBotSimilarBots(botUserId = botUserId).toResult().getOrThrow()
        found.userIds.toList().take(RELATED_CHATS_LIMIT).mapNotNull { id ->
            val user = client.getUser(userId = id).toResult().getOrNull() ?: return@mapNotNull null
            RelatedChat(
                chatId = user.id,
                title = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" "),
                photoFileId = user.profilePhoto?.small?.id,
                // Měsíční uživatelé; nula znamená „server nevydal", ne „nikdo".
                memberCount = (user.type as? UserTypeBot)?.activeUserCount?.takeIf { it > 0 },
                isChannel = false,
                isBot = true,
            )
        }
    }

    override suspend fun similarOpened(sourceId: Long, openedId: Long, bots: Boolean) {
        val result = if (bots) {
            client.openBotSimilarBot(botUserId = sourceId, openedBotUserId = openedId)
        } else {
            client.openChatSimilarChat(chatId = sourceId, openedChatId = openedId)
        }
        result.toResult().onFailure { Logger.withTag("Profile").w(it) { "Otevření podobného $openedId u $sourceId TDLib nepřijal." } }
    }

    /** Obsah ukázky je tentýž `StoryContent` jako u příběhu; živé vysílání ukázka být nemůže. */
    override suspend fun botMediaPreviews(botUserId: Long): Result<List<MessageMedia>> =
        client.getBotMediaPreviews(botUserId = botUserId).toResult()
            .map { found ->
                found.previews.filterNotNull().mapNotNull { preview ->
                    when (val content = preview.content) {
                        is StoryContentPhoto -> content.photo.toMedia()
                        is StoryContentVideo -> content.video.toMedia()
                        else -> null
                    }
                }
            }

    override suspend fun collectibleInfo(item: CollectibleItem): Result<CollectibleInfo> =
        client.getCollectibleItemInfo(
            type = when (item) {
                is CollectibleItem.Username -> CollectibleItemTypeUsername(username = item.username)
                is CollectibleItem.Phone -> CollectibleItemTypePhoneNumber(phoneNumber = item.phone.removePrefix("+"))
            },
        ).toResult()
            .map { info ->
                CollectibleInfo(
                    purchaseDate = info.purchaseDate,
                    price = Price(amount = info.amount, currency = info.currency),
                    cryptocurrency = info.cryptocurrency,
                    cryptocurrencyAmount = info.cryptocurrencyAmount,
                    url = info.url,
                )
            }
            .onFailure { Logger.withTag("Profile").w(it) { "Údaje z Fragmentu ($item) se nepodařilo načíst." } }

    /** Chat do záložky: název, fotka a počet členů. Chat, který se načíst nedá, se vynechá. */
    private suspend fun relatedChat(chatId: Long): RelatedChat? {
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return null
        val count = when (val type = chat.type) {
            is ChatTypeSupergroup -> client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.memberCount
            is ChatTypeBasicGroup -> client.getBasicGroup(basicGroupId = type.basicGroupId).toResult().getOrNull()?.memberCount
            else -> null
        }
        return RelatedChat(
            chatId = chat.id,
            title = chat.title,
            photoFileId = chat.photo?.small?.id,
            // Supergroup bez načtených údajů hlásí nulu; „0 členů" by lhalo.
            memberCount = count?.takeIf { it > 0 },
            isChannel = (chat.type as? ChatTypeSupergroup)?.isChannel == true,
        )
    }
}
