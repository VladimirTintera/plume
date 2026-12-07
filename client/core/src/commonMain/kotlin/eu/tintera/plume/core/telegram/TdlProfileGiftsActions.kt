package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.toResult

/** Dárky v profilu nad TDLib; [TdlProfileRepository] na ni deleguje [ProfileGiftsActions]. */
internal class TdlProfileGiftsActions(private val holder: TelegramClientHolder) : ProfileGiftsActions {
    private val client: TdlClient get() = holder.client

    override suspend fun giftCollections(chatId: Long): Result<List<GiftCollection>> = runCatching {
        client.getGiftCollections(ownerId = giftOwner(chatId)).toResult().getOrThrow()
            .collections.filterNotNull()
            .map { GiftCollection(id = it.id, name = it.name, giftCount = it.giftCount) }
    }

    override suspend fun receivedGifts(chatId: Long, offset: String, collectionId: Int): Result<ProfileGiftsPage> = runCatching {
        val found = client.getReceivedGifts(
            businessConnectionId = "",
            ownerId = giftOwner(chatId),
            // 0 = všechny dárky v profilu, jinak jen dárky té sbírky.
            collectionId = collectionId,
            // Cizím TDLib vynutí jen vystavené; filtry druhů nic nevylučují.
            excludeUnsaved = false,
            excludeSaved = false,
            excludeUnlimited = false,
            excludeUpgradable = false,
            excludeNonUpgradable = false,
            excludeUpgraded = false,
            excludeWithoutColors = false,
            excludeHosted = false,
            sortByPrice = false,
            offset = offset,
            limit = GIFTS_PAGE_SIZE,
        ).toResult().getOrThrow()
        ProfileGiftsPage(
            gifts = found.gifts.filterNotNull().map { it.toProfileGift(::giftSenderName) },
            total = found.totalCount,
            nextOffset = found.nextOffset.takeIf { it.isNotEmpty() },
        )
    }

    /** Majitel dárků chatu: člověk u soukromého (i tajného) chatu, jinak chat sám. */
    private suspend fun giftOwner(chatId: Long): MessageSender {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        return when (val type = chat.type) {
            is ChatTypePrivate -> MessageSenderUser(userId = type.userId)
            is ChatTypeSecret -> MessageSenderUser(userId = type.userId)
            else -> MessageSenderChat(chatId = chatId)
        }
    }

    /** Jméno dárce: kladné id člověk, záporné chat. Lokální dotazy, TDLib je zná s dárkem. */
    private suspend fun giftSenderName(id: Long): String? = if (id > 0) {
        client.getUser(userId = id).toResult().getOrNull()
            ?.let { listOf(it.firstName, it.lastName).filter { part -> part.isNotBlank() }.joinToString(" ") }
    } else {
        client.getChat(chatId = id).toResult().getOrNull()?.title
    }
}

/** Dárků na stránku — mřížka po třech je ukáže na pár posunutí. */
private const val GIFTS_PAGE_SIZE = 30
