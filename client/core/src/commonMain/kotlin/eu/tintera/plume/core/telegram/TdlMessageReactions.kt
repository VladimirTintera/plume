package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.ForumTopic as TdlForumTopic
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageInteractionInfo
import dev.g000sha256.tdl.dto.MessageReadDateMyPrivacyRestricted
import dev.g000sha256.tdl.dto.MessageReadDateRead
import dev.g000sha256.tdl.dto.MessageReadDateTooOld
import dev.g000sha256.tdl.dto.MessageReadDateUnread
import dev.g000sha256.tdl.dto.MessageReadDateUserPrivacyRestricted
import dev.g000sha256.tdl.dto.MessageTopic
import dev.g000sha256.tdl.dto.SearchMessagesFilterUnreadMention
import dev.g000sha256.tdl.dto.SearchMessagesFilterUnreadPollVote
import dev.g000sha256.tdl.dto.SearchMessagesFilterUnreadReaction
import dev.g000sha256.tdl.dto.UnreadReaction
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update


/**
 * Reakce a značky pro [TdlConversationRepository] ([ReactionActions]): změny reakcí a počtů,
 * nepřečtené reakce a zmínky, reakce na zprávu a kdo jak reagoval, informace o zprávě a co
 * s ní jde dělat. Respektuje téma, na které je konverzace zúžená.
 */
internal class TdlMessageReactions(
    private val holder: TelegramClientHolder,
    private val converter: TdlMessageConverter,
    private val caches: TdlMessageCaches,
    /** Téma skupiny, na které je konverzace zúžená, viz [TdlConversationRepository]. */
    private val forumTopicId: Int?,
    /** Téma Uložených zpráv, na které je konverzace zúžená. */
    private val savedTopicId: Long?,
    /** Vlákno přímých zpráv kanálu, na které je konverzace zúžená. */
    private val directTopicId: Long?,
    /** Téma pro odeslání a zmínky, `null` = celý chat. */
    private val topic: MessageTopic?,
    /** Téma pro čtení (i téma Uložených zpráv), `null` = celý chat. */
    private val readTopic: MessageTopic?,
    /** Téma skupiny, jak ho TDLib zná teď (`TdlConversationRepository.forumTopic`). */
    private val forumTopicOf: suspend (Long) -> TdlForumTopic?,
) {
    private val client: TdlClient get() = holder.client

    private suspend fun Message.toChatMessage(isGroup: Boolean): ChatMessage = converter.chatMessage(this, isGroup)

    private suspend fun isGroup(chatId: Long): Boolean = converter.isGroup(chatId)

    private suspend fun resolveSender(senderId: Long): SenderInfo? = caches.resolveSender(senderId)

    private suspend fun forumTopic(chatId: Long): TdlForumTopic? = forumTopicOf(chatId)

    private suspend fun Array<UnreadReaction>.toNewReactions(): List<NewReaction> = converter.newReactions(this)

    private suspend fun MessageInteractionInfo?.toPostStats(): PostStats? = converter.postStats(this)

    private suspend fun MessageInteractionInfo?.toReactions(): List<MessageReaction> = converter.reactions(this)

    fun interactionUpdates(chatId: Long): Flow<MessageInteractions> =
        holder.updates { messageInteractionInfoUpdates }
            .filter { it.chatId == chatId }
            .map { update ->
                MessageInteractions(
                    messageId = update.messageId,
                    reactions = update.interactionInfo.toReactions(),
                    postStats = update.interactionInfo.toPostStats(),
                )
            }

    /**
     * Každá změna přečte počty znovu z chatu (`getChat` je lokální). Počty chodí čtyřmi updaty —
     * dva nesou jen počet, dva zprávu i počet — a skládat je by znamenalo držet stav, který TDLib
     * drží sám. Odběr stojí před prvním čtením (`holder.changes`).
     */
    fun unreadMarks(chatId: Long): Flow<UnreadMarks> =
        flow {
            val topicChanged = forumTopicChanged(chatId, forumTopicId)
            emitAll(holder.changes { it.unreadCounter()?.first == chatId || topicChanged(it) })
        }
            .mapNotNull {
                if (forumTopicId != null) {
                    return@mapNotNull forumTopic(chatId)?.let { topic ->
                        UnreadMarks(
                            mentions = topic.unreadMentionCount,
                            reactions = topic.unreadReactionCount,
                            pollVotes = topic.unreadPollVoteCount,
                        )
                    }
                }
                client.getChat(chatId = chatId).toResult().getOrNull()?.let { chat ->
                    UnreadMarks(
                        mentions = chat.unreadMentionCount,
                        reactions = chat.unreadReactionCount,
                        pollVotes = chat.unreadPollVoteCount,
                    )
                }
            }
            .distinctUntilChanged()

    fun unreadMarkChanges(chatId: Long): Flow<UnreadMarkChange> =
        merge(
            holder.updates { messageUnreadReactionsUpdates }
                .filter { it.chatId == chatId }
                .map {
                    UnreadMarkChange(
                        messageId = it.messageId,
                        kind = UnreadMarkKind.Reaction,
                        hasUnread = it.unreadReactions.isNotEmpty(),
                        reactions = it.unreadReactions.toNewReactions(),
                    )
                },
            holder.updates { messageContainsUnreadPollVotesUpdates }
                .filter { it.chatId == chatId }
                .map { UnreadMarkChange(it.messageId, UnreadMarkKind.PollVote, hasUnread = it.containsUnreadPollVotes) },
        )

    suspend fun oldestUnreadMark(chatId: Long, kind: UnreadMarkKind): Result<Long?> =
        client.searchChatMessages(
            chatId = chatId,
            topicId = readTopic,
            query = "",
            senderId = null,
            fromMessageId = 0L,
            offset = 0,
            // Stovka pokryje každý běžný případ; kdyby jich bylo víc, skočí se na nejstarší z nich
            // a po jejím přečtení na další.
            limit = UNREAD_MARKS_PAGE,
            filter = when (kind) {
                UnreadMarkKind.Mention -> SearchMessagesFilterUnreadMention()
                UnreadMarkKind.Reaction -> SearchMessagesFilterUnreadReaction()
                UnreadMarkKind.PollVote -> SearchMessagesFilterUnreadPollVote()
            },
        )
            .toResult()
            .map { found -> oldestOf(found.messages.filterNotNull().map { it.id }) }

    suspend fun readAllMarks(chatId: Long, kind: UnreadMarkKind): Result<Unit> =
        if (directTopicId != null && kind == UnreadMarkKind.Reaction) {
            client.readAllDirectMessagesChatTopicReactions(chatId = chatId, topicId = directTopicId).toResult().map { }
        } else if (forumTopicId != null) {
            when (kind) {
                UnreadMarkKind.Mention -> client.readAllForumTopicMentions(chatId = chatId, forumTopicId = forumTopicId)
                UnreadMarkKind.Reaction -> client.readAllForumTopicReactions(chatId = chatId, forumTopicId = forumTopicId)
                UnreadMarkKind.PollVote -> client.readAllForumTopicPollVotes(chatId = chatId, forumTopicId = forumTopicId)
            }
                .toResult()
                .map { }
        } else when (kind) {
            UnreadMarkKind.Mention -> client.readAllChatMentions(chatId = chatId)
            UnreadMarkKind.Reaction -> client.readAllChatReactions(chatId = chatId)
            UnreadMarkKind.PollVote -> client.readAllChatPollVotes(chatId = chatId)
        }
            .toResult()
            .map { }

    suspend fun unreadMentions(chatId: Long, limit: Int): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        return client.searchChatMessages(
            chatId = chatId,
            topicId = readTopic,
            query = "",
            senderId = null,
            fromMessageId = 0L,
            offset = 0,
            limit = limit,
            filter = SearchMessagesFilterUnreadMention(),
        )
            .toResult()
            .map { found -> found.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
    }

    suspend fun setReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        add: Boolean,
    ): Result<Unit> {
        val type = emoji.toReactionType()

        return if (add) {
            client.addMessageReaction(
                chatId = chatId,
                messageId = messageId,
                reactionType = type,
                // `isBig` je ta velká animace přes celou obrazovku. Držíme ji na false —
                // patří k vědomému gestu, ne ke každému ťuknutí na čip.
                isBig = false,
                // Ať se emoji propíše do „naposledy použité" a nabízí se příště nahoře.
                updateRecentReactions = true,
            )
        } else {
            client.removeMessageReaction(chatId = chatId, messageId = messageId, reactionType = type)
        }
            .toResult()
            .map { }
    }

    suspend fun availableReactions(chatId: Long, messageId: Long): Result<ReactionChoices> =
        client.getMessageAvailableReactions(
            chatId = chatId,
            messageId = messageId,
            // Počet na řádek; TDLib podle toho krátí `topReactions`.
            rowSize = REACTION_ROW_SIZE,
        )
            .toResult()
            .map { available ->
                // Reakce vlastním emoji může chtít Premium (`needsPremium`) — bez něj by
                // ťuknutí skončilo chybou, takže se takové nenabízí. Ptá se jen tehdy, když
                // nějaká taková v nabídce je; `getMe` je lokální.
                val all = (available.topReactions + available.recentReactions + available.popularReactions)
                    .filterNotNull()
                val isPremium = all.none { it.needsPremium } ||
                    client.getMe().toResult().getOrNull()?.isPremium == true

                // Pořadí schválně: nejdřív doporučené, pak nedávno použité, pak populární.
                // Duplicity se odstraní, ale první výskyt si drží pozici.
                ReactionChoices(
                    emoji = all.filter { isPremium || !it.needsPremium }
                        .mapNotNull { it.type.toReactionKey() }
                        .distinct(),
                    /*
                     * Které reakce jsou nedávné, TDLib NEŘEKNE (`ReactionManager::
                     * get_sorted_available_reactions`): bez Premium nedávné při řazení nepoužije
                     * vůbec a všechno dá do `topReactions`; s Premium za nedávné rovnou připojí
                     * všechny ostatní a `popularReactions` nechá prázdné. Neprázdné „nedávné"
                     * vedle prázdných „populárních" je tedy jediný spolehlivý znak, že seznam
                     * nedávných existuje a řazení ovlivňuje.
                     */
                    hasRecent = available.recentReactions.isNotEmpty() && available.popularReactions.isEmpty(),
                )
            }

    suspend fun clearRecentReactions(): Result<Unit> =
        client.clearRecentReactions().toResult().map { }

    suspend fun reactionDetails(chatId: Long, messageId: Long, reaction: String?): Result<List<ReactionDetail>> {
        val added = client
            .getMessageAddedReactions(
                chatId = chatId,
                messageId = messageId,
                // Filtruje SERVER: detail je jedna stránka, takže filtr nad ní by u příspěvku
                // s tisíci reakcemi ukázal jen zlomek těch s vybraným emoji. Bez filtru všechny
                // reakce pohromadě, od nejnovější.
                reactionType = reaction?.toReactionType(),
                offset = "",
                limit = REACTION_DETAIL_LIMIT,
            )
            .toResult()
            .getOrElse { return Result.failure(it) }

        val details = added.reactions.mapNotNull { reaction ->
            val emoji = reaction.type.toReactionKey() ?: return@mapNotNull null
            val sender = resolveSender(reaction.senderId.plainId()) ?: return@mapNotNull null

            ReactionDetail(sender = sender, emoji = emoji, isOwn = reaction.isOutgoing)
        }

        return Result.success(details)
    }

    suspend fun messageInfo(chatId: Long, messageId: Long): Result<MessageInfo> = coroutineScope {
        // Zpráva kvůli časům a příznaky kvůli právům — dva nezávislé dotazy, takže současně.
        val messageAsync = async { client.getMessage(chatId = chatId, messageId = messageId).toResult() }
        val propertiesAsync = async {
            client.getMessageProperties(chatId = chatId, messageId = messageId).toResult().getOrNull()
        }

        val message = messageAsync.await().getOrElse { return@coroutineScope Result.failure(it) }
        val properties = propertiesAsync.await()

        /*
         * Tři doplňky, každý za vlastním právem, a zase současně.
         *
         * Selhání jednoho ostatní nezahodí — server řekne ne u kdečeho (chráněný obsah, staré
         * zprávy) a prázdný řádek je lepší než prázdný sheet.
         */
        val linkAsync = async {
            if (properties?.canGetLink != true) {
                null
            } else {
                client
                    .getMessageLink(
                        chatId = chatId,
                        messageId = messageId,
                        mediaTimestamp = 0,
                        checklistTaskId = 0,
                        pollOptionId = "",
                        forAlbum = false,
                        inMessageThread = false,
                    )
                    .toResult()
                    .getOrNull()
                    ?.link
            }
        }
        val viewersAsync = async {
            if (properties?.canGetViewers != true) {
                emptyList()
            } else {
                client
                    .getMessageViewers(chatId = chatId, messageId = messageId)
                    .toResult()
                    .getOrNull()
                    ?.viewers
                    ?.mapNotNull { viewer ->
                        val sender = resolveSender(viewer.userId) ?: return@mapNotNull null
                        MessageViewer(sender = sender, viewedAt = viewer.viewDate)
                    }
                    .orEmpty()
            }
        }
        val authorAsync = async {
            if (properties?.canGetAuthor != true) {
                null
            } else {
                client.getMessageAuthor(chatId = chatId, messageId = messageId).toResult().getOrNull()
                    ?.let { user -> resolveSender(user.id) }
            }
        }
        val readAsync = async {
            if (properties?.canGetReadDate != true) {
                MessageReadState.Unavailable
            } else {
                client
                    .getMessageReadDate(chatId = chatId, messageId = messageId)
                    .toResult()
                    .map { date ->
                        when (date) {
                            is MessageReadDateRead -> MessageReadState.Read(date.readDate)
                            is MessageReadDateUnread -> MessageReadState.Unread
                            is MessageReadDateTooOld -> MessageReadState.TooOld
                            is MessageReadDateUserPrivacyRestricted -> MessageReadState.HiddenByOther
                            is MessageReadDateMyPrivacyRestricted -> MessageReadState.HiddenByMe
                        }
                    }
                    .getOrElse { MessageReadState.Unavailable }
            }
        }

        Result.success(
            MessageInfo(
                sentAt = message.date,
                editedAt = message.editDate.takeIf { it > 0 },
                readState = readAsync.await(),
                viewers = viewersAsync.await(),
                link = linkAsync.await(),
                author = authorAsync.await(),
                canGetStatistics = properties?.canGetStatistics == true,
            ),
        )
    }

    /**
     * Příznaky, co se s konkrétní zprávou smí.
     *
     * `MessageProperties` je samostatný dotaz — TDLib je do `Message` nedává, protože se mění
     * v čase (editovat jde jen chvíli po odeslání). Proto se ptáme až při otevření nabídky.
     *
     * Ze čtyřiceti příznaků se bere jen to, co nabídka opravdu umí; zbytek (přeposlání, editace,
     * připnutí, statistiky) přibude s položkami, které je použijí.
     */
    suspend fun messageActions(chatId: Long, messageId: Long): Result<MessageActions> =
        client.getMessageProperties(chatId = chatId, messageId = messageId)
            .toResult()
            .map { properties ->
                MessageActions(
                    canReply = properties.canBeReplied,
                    // `canBeSaved` je ochrana obsahu v kanálu — když je false, nesmí se z něj
                    // nic vynášet, tedy ani text do schránky.
                    canCopy = properties.canBeSaved,
                    canDeleteForSelf = properties.canBeDeletedOnlyForSelf,
                    canDeleteForAll = properties.canBeDeletedForAllUsers,
                    canEdit = properties.canBeEdited,
                    // V tématu Uložených zpráv se nepřipíná, viz [pinnedMessages].
                    canPin = properties.canBePinned && savedTopicId == null,
                    canForward = properties.canBeForwarded,
                    canSave = properties.canBeSaved,
                    canReport = properties.canReportChat,
                    canEditMedia = properties.canEditMedia,
                    canReplyElsewhere = properties.canBeRepliedInAnotherChat,
                )
            }
}

private const val REACTION_ROW_SIZE = 8

/** Kolik nepřečtených zmínek nebo reakcí se načte, než se z nich vybere nejstarší. */
private const val UNREAD_MARKS_PAGE = 100
