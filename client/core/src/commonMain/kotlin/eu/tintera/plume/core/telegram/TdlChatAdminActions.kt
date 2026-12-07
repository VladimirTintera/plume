package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatBoostSourceGiftCode
import dev.g000sha256.tdl.dto.ChatBoostSourceGiveaway
import dev.g000sha256.tdl.dto.ChatBoostSourcePremium
import dev.g000sha256.tdl.dto.Chat
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatMemberStatusCreator
import dev.g000sha256.tdl.dto.ChatEventMessageDeleted
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.SupergroupMembersFilterAdministrators
import dev.g000sha256.tdl.toResult

/** Deník správců, správci a boosty nad TDLib; [TdlProfileRepository] na ni deleguje [ChatAdminActions]. */
internal class TdlChatAdminActions(private val holder: TelegramClientHolder) : ChatAdminActions {
    private val client: TdlClient get() = holder.client

    override suspend fun eventLog(chatId: Long, fromEventId: Long, filter: ChatLogFilter): Result<ChatLogPage> = runCatching {
        val events = client.getChatEventLog(
            chatId = chatId,
            query = filter.query.trim(),
            fromEventId = fromEventId,
            limit = CHAT_LOG_PAGE,
            filters = filter.categories.toTdlFilters(),
            userIds = filter.userIds.toLongArray(),
        ).toResult().getOrThrow().events.filterNotNull()
        // Jména se čtou jednou za stránku: jeden správce bývá autorem desítek událostí.
        val senders = mutableMapOf<Long, SenderInfo>()
        suspend fun sender(id: MessageSender): SenderInfo = when (id) {
            is MessageSenderUser -> senders.getOrPut(id.userId) {
                client.memberInfo(id.userId)?.first ?: SenderInfo(id = id.userId, title = "", avatarFileId = null)
            }
            is MessageSenderChat -> senders.getOrPut(id.chatId) {
                client.getChat(chatId = id.chatId).toResult().getOrNull()
                    ?.let { SenderInfo(id = it.id, title = it.title, avatarFileId = it.photo?.small?.id) }
                    ?: SenderInfo(id = id.chatId, title = "", avatarFileId = null)
            }
        }
        ChatLogPage(
            events = events.map { event ->
                val text = event.action.toEventText { sender(it).title }
                ChatLogEvent(
                    id = event.id,
                    date = event.date,
                    actor = sender(event.memberId),
                    description = text.description,
                    detail = text.detail,
                    antiSpamMessageId = (event.action as? ChatEventMessageDeleted)
                        ?.takeIf { it.canReportAntiSpamFalsePositive }
                        ?.message?.id,
                )
            },
            // Plná stránka = možná je další; pokračuje se od nejstarší vrácené (TDLib ji vynechá).
            nextFromEventId = events.lastOrNull()?.id?.takeIf { events.size == CHAT_LOG_PAGE },
        )
    }

    override suspend fun reportAntiSpamFalsePositive(chatId: Long, messageId: Long): Result<Unit> = runCatching {
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup
            ?: error("Chat $chatId není supergroup, antispam v něm není.")
        client.reportSupergroupAntiSpamFalsePositive(supergroupId = type.supergroupId, messageId = messageId)
            .toResult().getOrThrow()
    }

    override suspend fun administrators(chatId: Long): Result<List<SenderInfo>> = runCatching {
        val type = client.getChat(chatId = chatId).toResult().getOrThrow().type as? ChatTypeSupergroup
            ?: return@runCatching emptyList()
        client.getSupergroupMembers(
            supergroupId = type.supergroupId,
            filter = SupergroupMembersFilterAdministrators(),
            offset = 0,
            limit = MAX_MEMBERS_REQUEST,
        ).toResult().getOrThrow().members.filterNotNull()
            // Vlastník napřed, pak ostatní správci v pořadí od serveru.
            .sortedBy { if (it.status is ChatMemberStatusCreator) 0 else 1 }
            .mapNotNull { member -> (member.memberId as? MessageSenderUser)?.userId?.let { client.memberInfo(it)?.first } }
            .distinctBy { it.id }
    }

    override suspend fun boostStatus(chatId: Long): Result<BoostStatus> =
        client.getChatBoostStatus(chatId = chatId).toResult()
            .map { status ->
                BoostStatus(
                    level = status.level,
                    boostCount = status.boostCount,
                    currentLevelBoosts = status.currentLevelBoostCount,
                    nextLevelBoosts = status.nextLevelBoostCount,
                    premiumMembers = status.premiumMemberCount,
                    premiumPercentage = status.premiumMemberPercentage,
                    boostUrl = status.boostUrl,
                )
            }

    override suspend fun boosts(chatId: Long, offset: String): Result<ChatBoostsPage> =
        client.getChatBoosts(chatId = chatId, onlyGiftCodes = false, offset = offset, limit = BOOSTS_PAGE)
            .toResult()
            .map { found ->
                ChatBoostsPage(
                    boosts = found.boosts.map { boost ->
                        val (source, userId) = when (val s = boost.source) {
                            is ChatBoostSourcePremium -> BoostSource.Premium to s.userId
                            is ChatBoostSourceGiftCode -> BoostSource.GiftCode to s.userId
                            is ChatBoostSourceGiveaway -> BoostSource.Giveaway to s.userId
                        }
                        ChatBoostEntry(
                            id = boost.id,
                            // 0 = soutěž, ve které se výherce nenašel.
                            booster = userId.takeIf { it != 0L }?.let { client.memberInfo(it)?.first },
                            count = boost.count,
                            source = source,
                            expiresAt = boost.expirationDate,
                        )
                    },
                    nextOffset = found.nextOffset.ifEmpty { null },
                )
            }
}

/** Boostů na stránku; víc jich server najednou nevydá (oficiální klienti berou 25–50). */
private const val BOOSTS_PAGE = 50
