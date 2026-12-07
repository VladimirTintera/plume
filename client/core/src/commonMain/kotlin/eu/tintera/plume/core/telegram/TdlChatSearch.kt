package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.FoundMessages
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageTopicForum
import dev.g000sha256.tdl.dto.SearchMessagesChatTypeFilterChannel
import dev.g000sha256.tdl.dto.SearchMessagesChatTypeFilterCommunity
import dev.g000sha256.tdl.dto.SearchMessagesChatTypeFilterGroup
import dev.g000sha256.tdl.dto.SearchMessagesChatTypeFilterPrivate
import dev.g000sha256.tdl.dto.SearchMessagesFilter
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterDocument
import dev.g000sha256.tdl.dto.SearchMessagesFilterPhoto
import dev.g000sha256.tdl.dto.SearchMessagesFilterUrl
import dev.g000sha256.tdl.dto.SearchMessagesFilterVideo
import dev.g000sha256.tdl.dto.SearchMessagesFilterVoiceNote
import dev.g000sha256.tdl.dto.TopChatCategory
import dev.g000sha256.tdl.dto.TopChatCategoryForwardChats
import dev.g000sha256.tdl.dto.TopChatCategoryUsers
import dev.g000sha256.tdl.toResult
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import eu.tintera.plume.core.ui.UiText

/**
 * Hledání nad TDLib pro [TdlChatRepository]: chaty (i veřejné a na serveru), zprávy napříč chaty
 * (i v tajných chatech), veřejné příspěvky podle hashtagu, nedávné fotky, historie hledání,
 * sponzorované chaty, doporučené kanály a nejčastější chaty. Chaty skládá [summariesFor]
 * repository, protože zná stav seznamu (keš, zamčené chaty).
 */
internal class TdlChatSearch(
    private val holder: TelegramClientHolder,
    private val logger: Logger,
    /** Chaty podle id, bez zamčených (`TdlChatRepository.summariesFor`). */
    /** Vlastní id účtu pro jména v servisních zprávách náhledu (`namedServicePreview`). */
    private val myUserId: () -> Long?,
    private val summariesFor: suspend (LongArray) -> List<ChatSummary>,
) {
    private val client: TdlClient get() = holder.client

    suspend fun searchChats(query: String, onServer: Boolean): Result<List<ChatSummary>> {
        val result = if (onServer) {
            client.searchChatsOnServer(query = query, limit = SEARCH_LIMIT)
        } else {
            client.searchChats(query = query, limit = SEARCH_LIMIT)
        }
        return result.toResult().map { summariesFor(it.chatIds) }
    }

    suspend fun searchPublicChats(query: String): Result<List<ChatSummary>> =
        client.searchPublicChats(query = query).toResult().map { summariesFor(it.chatIds) }

    suspend fun searchMessages(query: String, offset: String, filter: MessageSearchFilter): Result<FoundMessagesPage> = coroutineScope {
        val (minDate, maxDate) = filter.period.dateRange(Clock.System.now().epochSeconds)
        /*
         * Tajné chaty `searchMessages` neprochází (zprávy nejsou na serveru), mají vlastní
         * `searchSecretMessages`. Přimíchají se jen do PRVNÍ stránky a jen tam, kde dávají smysl:
         * s dotazem (prázdný TDLib odmítne) a bez filtru na skupiny a kanály. Období se
         * u nich hlídá tady, TDLib ho neumí.
         */
        val secretAsync = async {
            if (offset.isNotEmpty() || query.isBlank() || filter.chatKind !in setOf(null, ChatKind.Private)) {
                emptyList()
            } else {
                client.searchSecretMessages(
                    chatId = 0,
                    query = query,
                    offset = "",
                    limit = MESSAGE_SEARCH_PAGE,
                    filter = filter.content?.toTdl(),
                ).toResult().getOrNull()?.messages?.filterNotNull()
                    ?.filter { (minDate == 0 || it.date >= minDate) && (maxDate == 0 || it.date <= maxDate) }
                    .orEmpty()
            }
        }
        client.searchMessages(
            // `null` = hlavní seznam i archiv.
            chatList = null,
            query = query,
            offset = offset,
            limit = MESSAGE_SEARCH_PAGE,
            filter = filter.content?.toTdl(),
            chatTypeFilter = when (filter.chatKind) {
                null -> filter.community?.let { SearchMessagesChatTypeFilterCommunity(communityId = it.id) }
                ChatKind.Private -> SearchMessagesChatTypeFilterPrivate()
                ChatKind.Group -> SearchMessagesChatTypeFilterGroup()
                ChatKind.Channel -> SearchMessagesChatTypeFilterChannel()
            },
            minDate = minDate,
            maxDate = maxDate,
        )
            .toResult()
            .map { found ->
                val secret = secretAsync.await()
                if (secret.isEmpty()) {
                    found.toPage()
                } else {
                    // Od nejnovější, jako výsledky ze serveru.
                    pageOf((found.messages.filterNotNull() + secret).sortedByDescending { it.date }, found.nextOffset)
                }
            }
    }

    suspend fun recentPhotos(limit: Int): Result<List<RecentPhoto>> =
        client.searchMessages(
            chatList = null,
            query = "",
            offset = "",
            limit = limit.coerceIn(1, MAX_SEARCH_LIMIT),
            filter = SearchMessagesFilterPhoto(),
            chatTypeFilter = null,
            minDate = 0,
            maxDate = 0,
        )
            .toResult()
            .map { found ->
                found.messages.filterNotNull().mapNotNull { message ->
                    val photo = (message.content as? MessagePhoto)?.photo ?: return@mapNotNull null
                    val media = photoMedia(sizes = photo.sizes.filterNotNull(), minithumbnail = photo.minithumbnail)
                        ?: return@mapNotNull null
                    RecentPhoto(chatId = message.chatId, messageId = message.id, fileId = media.fullFileId, date = message.date)
                }
            }

    suspend fun searchPublicPosts(tag: String, offset: String): Result<FoundMessagesPage> =
        client.searchPublicMessagesByTag(tag = tag, offset = offset, limit = MESSAGE_SEARCH_PAGE)
            .toResult()
            .map { it.toPage() }

    // `searchChats` s prázdným dotazem vrací právě historii hledání — `searchRecentlyFoundChats`
    // prázdný dotaz nebere.
    suspend fun recentlyFoundChats(): Result<List<ChatSummary>> =
        client.searchChats(query = "", limit = SEARCH_LIMIT).toResult().map { summariesFor(it.chatIds) }

    suspend fun searchSponsoredChats(query: String): Result<List<SponsoredSearchChat>> =
        client.getSearchSponsoredChats(query = query).toResult().map { result ->
            val summaries = summariesFor(result.chats.map { it.chatId }.toLongArray()).associateBy { it.id }
            result.chats.mapNotNull { sponsored ->
                // Chat, který TDLib nepřečte, se ukázat nedá; reklama bez chatu by byl prázdný řádek.
                summaries[sponsored.chatId]?.let { chat ->
                    SponsoredSearchChat(
                        uniqueId = sponsored.uniqueId,
                        chat = chat,
                        sponsorInfo = sponsored.sponsorInfo,
                        additionalInfo = sponsored.additionalInfo,
                    )
                }
            }
        }

    suspend fun recommendedChannels(): Result<List<ChatSummary>> =
        client.getRecommendedChats().toResult().map { chats ->
            // Odebírané kanály mezi doporučeními nemají co dělat. Server je vynechává sám (ověřeno:
            // ze 100 doporučení nebyl odebíraný žádný), tohle je pojistka; dotazy jsou lokální.
            val notJoined = chats.chatIds.filter { id ->
                val chat = client.getChat(chatId = id).toResult().getOrNull()
                chat == null || !client.ownMemberStatus(chat).isMember()
            }
            logger.d { "Doporučené kanály: ${chats.chatIds.size}, z toho odebírané ${chats.chatIds.size - notJoined.size}" }
            summariesFor(notJoined.toLongArray())
        }

    suspend fun topChats(): Result<List<ChatSummary>> = topChats(TopChatCategoryUsers(), TOP_CHATS_LIMIT)

    suspend fun topForwardChats(): Result<List<ChatSummary>> =
        topChats(TopChatCategoryForwardChats(), TOP_FORWARD_CHATS_LIMIT)

    private fun SearchContent.toTdl(): SearchMessagesFilter = when (this) {
        SearchContent.Photos -> SearchMessagesFilterPhoto()
        SearchContent.Videos -> SearchMessagesFilterVideo()
        SearchContent.Files -> SearchMessagesFilterDocument()
        SearchContent.Links -> SearchMessagesFilterUrl()
        SearchContent.Voice -> SearchMessagesFilterVoiceNote()
        SearchContent.Music -> SearchMessagesFilterAudio()
    }

    /**
     * Stránka nalezených zpráv. Chaty se dočtou ([summariesFor]) — u veřejných příspěvků jde
     * o kanály, které uživatel nesleduje a TDLib je zná jen díky téhle odpovědi.
     */
    private suspend fun FoundMessages.toPage(): FoundMessagesPage = pageOf(messages.filterNotNull(), nextOffset)

    private suspend fun pageOf(found: List<Message>, nextOffset: String): FoundMessagesPage {
        val chats = summariesFor(found.map { it.chatId }.distinct().toLongArray()).associateBy { it.id }
        return FoundMessagesPage(
            messages = found.mapNotNull { message ->
                val chat = chats[message.chatId] ?: return@mapNotNull null
                FoundMessage(
                    chat = chat,
                    messageId = message.id,
                    text = message.listPreview(),
                    entities = message.previewEntities(),
                    date = message.date,
                    isOutgoing = message.isOutgoing,
                    senderName = if (chat.kind == ChatKind.Group && !message.isOutgoing) {
                        foundSenderName(message.senderId, message.chatId)
                    } else {
                        null
                    },
                    topicId = (message.topicId as? MessageTopicForum)?.forumTopicId,
                )
            },
            // Prázdný `nextOffset` je u TDLib konec výsledků.
            nextOffset = nextOffset.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * Jméno odesílatele nalezené zprávy ve skupině. Lokální dotaz — TDLib odesílatele zná, když
     * zná zprávu. Anonymní správce (odesílatel je skupina sama) jméno nemá: název chatu už řádek
     * nese.
     */
    private suspend fun foundSenderName(sender: MessageSender, chatId: Long): String? = when (sender) {
        is MessageSenderUser -> client.getUser(userId = sender.userId).toResult().getOrNull()
            ?.let { user -> listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ") }
        is MessageSenderChat -> sender.chatId.takeIf { it != chatId }
            ?.let { client.getChat(chatId = it).toResult().getOrNull()?.title }
    }?.ifBlank { null }

    private suspend fun topChats(category: TopChatCategory, limit: Int): Result<List<ChatSummary>> =
        when (val result = client.getTopChats(category = category, limit = limit)) {
            is TdlResult.Success -> Result.success(summariesFor(result.result.chatIds))
            // Uživatel si „nejčastější" v Telegramu vypnul — není co ukázat, chyba to není.
            is TdlResult.Failure -> {
                logger.d { "getTopChats: ${result.code} ${result.message}" }
                Result.success(emptyList())
            }
        }

    /** Náhled poslední zprávy; zpráva o členech se jmény („Pixel 5 opustil(a) skupinu"). */
    private suspend fun Message.listPreview(): UiText = namedServicePreview(client) { myUserId() } ?: previewText()

    private companion object {
        /** Výsledků hledání chatů. Víc se na obrazovku stejně nevejde a nikdo je neprojde. */
        const val SEARCH_LIMIT = 50

        /** Stránka hledání zpráv. TDLib jich stejně vrací, kolik uzná za vhodné. */
        const val MESSAGE_SEARCH_PAGE = 30

        /** Řádek nejčastějších lidí nad historií hledání. */
        const val TOP_CHATS_LIMIT = 10

        /** Časté cíle přeposlání: řádek nad seznamem, ne celý seznam — víc by odsunulo hledání. */
        const val TOP_FORWARD_CHATS_LIMIT = 5
    }
}

/** `searchMessages` vrátí nejvýš 100 zpráv na dotaz. */
private const val MAX_SEARCH_LIMIT = 100
