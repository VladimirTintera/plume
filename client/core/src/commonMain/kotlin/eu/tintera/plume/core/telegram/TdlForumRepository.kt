package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Stickers
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateChatReadInbox
import dev.g000sha256.tdl.dto.UpdateForumTopic
import dev.g000sha256.tdl.dto.UpdateForumTopicInfo
import dev.g000sha256.tdl.dto.UpdateMessageSendSucceeded
import dev.g000sha256.tdl.dto.UpdateNewMessage
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlThrowable
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatNotificationSettings
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.ForumTopic as TdlForumTopic
import dev.g000sha256.tdl.dto.ForumTopicIcon
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageTopicForum
import dev.g000sha256.tdl.dto.StickerFullTypeCustomEmoji
import dev.g000sha256.tdl.dto.Supergroup
import dev.g000sha256.tdl.dto.UserTypeBot
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge

/**
 * Témata přes `getForumTopics` a `getForumTopic`.
 *
 * Změny se hlásí jen jako id tématu a téma se čte znovu: `UpdateForumTopic` nese počty
 * a koncept, `UpdateForumTopicInfo` název a stav, nová zpráva poslední zprávu a pořadí — skládat
 * je dohromady by znamenalo držet stav, který TDLib drží sám (stejně jako u nepřečtených značek).
 */
class TdlForumRepository(private val holder: TelegramClientHolder) : ForumRepository {

    private val client: TdlClient get() = holder.client

    /**
     * Témata, jejichž počet se dopočítal od hranice celého chatu ([topicReadState]). Ta se posune
     * i bez updatu tématu (skupina čtená jako proud zpráv, záložka „Vše"), takže [topicChanges]
     * je při posunu hranice ohlásí znovu.
     */
    private val estimatedTopics = MutableStateFlow<Set<TopicKey>>(emptySet())

    override suspend fun topics(chatId: Long, offset: ForumTopicsOffset?): Result<ForumTopicsPage> =
        client.getForumTopics(
            chatId = chatId,
            query = "",
            iconCustomEmojiId = 0L,
            excludeOpen = false,
            excludeClosed = false,
            offsetDate = offset?.date ?: 0,
            offsetMessageId = offset?.messageId ?: 0L,
            offsetForumTopicId = offset?.topicId ?: 0,
            limit = TOPICS_PAGE,
        )
            .toResult()
            .map { page ->
                val topics = page.topics.filterNotNull().toDomain()
                // Pořadí připnutých nese jen pořadí na stránce od serveru, ne `order` (viz [ForumTopicsPage]).
                val pinnedOrder = topics.filter { it.isPinned }.map { it.id }
                ForumTopicsPage(
                    topics = topics.sortedTopics(pinnedOrder),
                    pinnedOrder = pinnedOrder,
                    // Prázdná stránka je konec; offset z ní by vedl zase na začátek.
                    next = ForumTopicsOffset(page.nextOffsetDate, page.nextOffsetMessageId, page.nextOffsetForumTopicId)
                        .takeIf { topics.isNotEmpty() },
                    general = topics.firstOrNull { it.isGeneral },
                )
            }

    override suspend fun search(chatId: Long, query: String, filter: TopicFilter): Result<List<ForumTopic>> =
        client.getForumTopics(
            chatId = chatId,
            query = query,
            iconCustomEmojiId = filter.iconCustomEmojiId ?: 0L,
            excludeOpen = filter.excludeOpen,
            // Jen otevřená se filtrují tady, ne na serveru — viz [TopicFilter.excludeOpen].
            excludeClosed = false,
            offsetDate = 0,
            offsetMessageId = 0L,
            offsetForumTopicId = 0,
            limit = TOPICS_PAGE,
        )
            .toResult()
            .map { page -> page.topics.filterNotNull().toDomain().filter(filter::accepts).sortedTopics() }

    override suspend fun rights(chatId: Long): Result<TopicRights> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        client.chatBot(chat)?.let { return@runCatching botTopicRights(it.allowsUsersToCreateTopics) }
        topicRights(client.ownMemberStatus(chat), membersCanCreate = chat.permissions.canCreateTopics)
    }

    override fun rightsUpdates(chatId: Long): Flow<TopicRights> = flow {
        val type = client.getChat(chatId = chatId).toResult().getOrNull()?.type
        rights(chatId).onSuccess { emit(it) }
        // Chat s botem: zakládání témat přepíná bot za běhu (BotFather), přijde s `UpdateUser`.
        if (type is ChatTypePrivate) {
            emitAll(
                holder.updates { userUpdates }
                    .filter { it.user.id == type.userId }
                    .mapNotNull { (it.user.type as? UserTypeBot)?.let { bot -> botTopicRights(bot.allowsUsersToCreateTopics) } },
            )
            return@flow
        }
        val supergroupId = (type as? ChatTypeSupergroup)?.supergroupId ?: return@flow
        emitAll(
            merge(
                holder.updates { chatPermissionsUpdates }.filter { it.chatId == chatId }.map { },
                // Vlastní postavení (povýšení, omezení) nese update supergroupy.
                holder.updates { supergroupUpdates }.filter { it.supergroup.id == supergroupId }.map { },
            ).mapNotNull { rights(chatId).getOrNull() },
        )
    }.distinctUntilChanged()

    override suspend fun create(chatId: Long, name: String, color: Int, customEmojiId: Long?): Result<Int> =
        client.createForumTopic(
            chatId = chatId,
            name = name.trim().take(TOPIC_NAME_MAX),
            isNameImplicit = false,
            icon = ForumTopicIcon(color = color, customEmojiId = customEmojiId ?: NO_TOPIC_EMOJI),
        ).toResult().map { it.forumTopicId }

    override suspend fun edit(chatId: Long, topicId: Int, name: String, iconCustomEmojiId: Long?): Result<Unit> =
        client.editForumTopic(
            chatId = chatId,
            forumTopicId = topicId,
            name = name.trim().take(TOPIC_NAME_MAX),
            // `false` ikonu nechá, jak je; `true` s nulou emoji odebere.
            editIconCustomEmoji = iconCustomEmojiId != null,
            iconCustomEmojiId = iconCustomEmojiId ?: NO_TOPIC_EMOJI,
        ).toResult().map { }

    override suspend fun defaultIcons(): Result<List<Long>> =
        client.getForumTopicDefaultIcons().toResult().map { it.customEmojiIds() }

    override suspend fun popularIcons(chatId: Long): Result<List<Long>> =
        client.getForumTopicPopularIcons(chatId = chatId).toResult().map { it.customEmojiIds() }

    override suspend fun link(chatId: Long, topicId: Int): Result<String> =
        client.getForumTopicLink(chatId = chatId, forumTopicId = topicId).toResult().map { it.link }

    override suspend fun setClosed(chatId: Long, topicId: Int, closed: Boolean): Result<Unit> =
        client.toggleForumTopicIsClosed(chatId = chatId, forumTopicId = topicId, isClosed = closed).toResult().map { }

    override suspend fun setPinned(chatId: Long, topicId: Int, pinned: Boolean): Result<Unit> =
        client.toggleForumTopicIsPinned(chatId = chatId, forumTopicId = topicId, isPinned = pinned).toResult().map { }

    override suspend fun setPinnedOrder(chatId: Long, topicIds: List<Int>): Result<Unit> =
        client.setPinnedForumTopics(chatId = chatId, forumTopicIds = topicIds.toIntArray()).toResult().map { }

    override suspend fun delete(chatId: Long, topicId: Int): Result<Unit> =
        client.deleteForumTopic(chatId = chatId, forumTopicId = topicId).toResult().map { }

    override suspend fun setGeneralHidden(chatId: Long, hidden: Boolean): Result<Unit> =
        client.toggleGeneralForumTopicIsHidden(chatId = chatId, isHidden = hidden).toResult().map { }

    override suspend fun setForum(chatId: Long, forum: Boolean, layout: ForumLayout): Result<Unit> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val supergroup = (chat.type as? ChatTypeSupergroup) ?: error("Témata umí jen supergroupa.")
        client.toggleSupergroupIsForum(
            supergroupId = supergroup.supergroupId,
            isForum = forum,
            // Záložky a panel se vylučují; TDLib dvojici odmítne („can't be enabled simultaneously").
            hasForumTabs = forum && layout == ForumLayout.Tabs,
            hasForumSidebar = forum && layout == ForumLayout.Sidebar,
        ).toResult().getOrThrow()
    }

    override fun layoutUpdates(chatId: Long): Flow<ForumLayout?> = flow {
        val type = client.getChat(chatId = chatId).toResult().getOrNull()?.type
        // Chat s botem: témata i panel zapíná bot (BotFather) a změna přijde s `UpdateUser`.
        if (type is ChatTypePrivate) {
            emit((client.getUser(userId = type.userId).toResult().getOrNull()?.type as? UserTypeBot)?.forumLayout())
            emitAll(
                holder.updates { userUpdates }
                    .filter { it.user.id == type.userId }
                    .map { (it.user.type as? UserTypeBot)?.forumLayout() },
            )
            return@flow
        }
        val supergroupId = (type as? ChatTypeSupergroup)?.supergroupId
        if (supergroupId == null) {
            emit(null)
            return@flow
        }
        emit(client.getSupergroup(supergroupId = supergroupId).toResult().getOrNull()?.forumLayout())
        emitAll(
            holder.updates { supergroupUpdates }
                .filter { it.supergroup.id == supergroupId }
                .map { it.supergroup.forumLayout() },
        )
    }.distinctUntilChanged()

    override suspend fun topic(chatId: Long, topicId: Int): Result<ForumTopic?> =
        client.getForumTopic(chatId = chatId, forumTopicId = topicId)
            .toResult()
            .map { it.toDomain() }
            // Smazané téma: server pošle `forumTopicDeleted`, TDLib z prázdné odpovědi udělá 404
            // (`ForumTopicManager::on_get_forum_topic`, `Td::send_result`).
            .recoverCatching { failure -> if (failure is TdlThrowable && failure.code == NOT_FOUND) null else throw failure }

    /**
     * `UpdateForumTopic` a `UpdateForumTopicInfo` jdou dál, jen když se od posledního pro totéž
     * téma LIŠÍ. `getForumTopic` se ptá serveru a TDLib po odpovědi pošle `UpdateForumTopic`
     * i beze změny; seznam na něj téma čte znovu — a bez tohohle filtru se čtení a update
     * honily dokola (po otevření skupiny zhruba 40 s, stovky dotazů na server).
     *
     * Jedním proudem přes `holder.updatesFromSubscription`: první `null` říká, že odběr stojí.
     */
    override fun topicChanges(chatId: Long): Flow<Int?> = flow {
        val lastTopic = HashMap<Int, UpdateForumTopic>()
        val lastInfo = HashMap<Int, UpdateForumTopicInfo>()
        holder.updatesFromSubscription { it.topicChangeIn(chatId) }.collect { update ->
            when (update) {
                null -> emit(null)
                is UpdateForumTopic -> if (lastTopic.put(update.forumTopicId, update) != update) emit(update.forumTopicId)
                is UpdateForumTopicInfo ->
                    if (lastInfo.put(update.info.forumTopicId, update) != update) emit(update.info.forumTopicId)
                is UpdateNewMessage -> (update.message.topicId as? MessageTopicForum)?.let { emit(it.forumTopicId) }
                // Vlastní zpráva dostane po potvrzení nové id; poslední zpráva tématu se tím mění taky.
                is UpdateMessageSendSucceeded -> (update.message.topicId as? MessageTopicForum)?.let { emit(it.forumTopicId) }
                is UpdateChatReadInbox -> estimatedTopics.value.forEach { if (it.chatId == chatId) emit(it.topicId) }
                else -> Unit
            }
        }
    }

    /**
     * Témata stránky souběžně: nečtené téma si počet dočítá ([topicReadState]) a jedno po druhém
     * by první stránka čekala na všechna.
     */
    private suspend fun List<TdlForumTopic>.toDomain(): List<ForumTopic> = coroutineScope {
        map { async { it.toDomain() } }.awaitAll()
    }

    /** Téma, které účet ještě nečetl, má od serveru nulu i s novými zprávami (viz [topicReadState]). */
    private suspend fun TdlForumTopic.readState(): TopicReadState {
        val key = TopicKey(info.chatId, info.forumTopicId)
        val estimated = lastReadInboxMessageId == 0L
        estimatedTopics.update { if (estimated) it + key else it - key }
        return client.topicReadState(this)
    }

    private suspend fun TdlForumTopic.toDomain(): ForumTopic = ForumTopic(
        chatId = info.chatId,
        id = info.forumTopicId,
        name = info.name,
        icon = info.icon.toDomain(),
        isGeneral = info.isGeneral,
        isClosed = info.isClosed,
        isPinned = isPinned,
        order = order,
        unreadCount = readState().unreadCount,
        unreadMentionCount = unreadMentionCount,
        unreadReactionCount = unreadReactionCount,
        isMuted = notificationSettings.isTopicMuted(),
        lastMessage = lastMessage?.toTopicPreview(),
        draft = draftMessage?.toChatDraft(),
        isHidden = info.isHidden,
        isOwn = info.isOutgoing,
    )

    /**
     * Oznámení se jménem („Jana uzavřel(a) téma") nese jméno ve větě, takže řádek předponu
     * „Jana:" nedostane — byla by tam dvakrát. Bez jména zůstane bezejmenná věta s předponou.
     */
    private suspend fun Message.toTopicPreview(): TopicMessagePreview {
        val named = namedServicePreview(client) { client.getMe().toResult().getOrNull()?.id }
        return TopicMessagePreview(
            text = named ?: previewText(),
            entities = if (named != null) emptyList() else previewEntities(),
            senderName = if (isOutgoing || named != null) null else client.previewSenderName(senderId, chatId),
            isOutgoing = isOutgoing,
            timestamp = date,
            showsSender = named == null,
        )
    }

}

/** Update, který může změnit téma chatu [chatId] (viz [TdlForumRepository.topicChanges]). */
private fun Update.topicChangeIn(chatId: Long): Boolean = when (this) {
    is UpdateForumTopic -> this.chatId == chatId
    is UpdateForumTopicInfo -> info.chatId == chatId
    is UpdateNewMessage -> message.chatId == chatId && message.schedulingState == null
    is UpdateMessageSendSucceeded -> message.chatId == chatId
    is UpdateChatReadInbox -> this.chatId == chatId
    else -> false
}

/**
 * Propustí update, jen když se liší od posledního pro totéž téma (DTO z TDLib mají `equals`).
 * Paměť patří jednomu odběru, takže nový odběr (nová obrazovka) začne první změnou tématu.
 */
internal fun <T> Flow<T>.changedPerTopic(topicId: (T) -> Int): Flow<T> = flow {
    val last = HashMap<Int, T>()
    collect { update ->
        if (last.put(topicId(update), update) != update) emit(update)
    }
}

private data class TopicKey(val chatId: Long, val topicId: Int)

private fun Supergroup.forumLayout(): ForumLayout? = forumLayout(isForum, hasForumTabs, hasForumSidebar)

private fun UserTypeBot.forumLayout(): ForumLayout? = botForumLayout(hasTopics, hasTopicSidebar)

internal fun ForumTopicIcon.toDomain() = TopicIcon(color = color, customEmojiId = customEmojiId.takeIf { it != 0L })

/** Ztlumené téma; výchozí nastavení tématu se řídí skupinou, a to seznam témat neukazuje. */
private fun ChatNotificationSettings.isTopicMuted(): Boolean = !useDefaultMuteFor && muteFor > 0

private const val TOPICS_PAGE = 50

private const val NOT_FOUND = 404

/**
 * Má chat témata? Skupinu s tématy nese supergroupa, chat s botem typ bota (`hasTopics`).
 * Lokální dotaz — TDLib supergroupu i uživatele zná, když zná chat.
 */
internal suspend fun TdlClient.isForum(chat: Chat): Boolean = when (val type = chat.type) {
    is ChatTypeSupergroup -> getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.isForum == true
    is ChatTypePrivate -> chatBot(chat)?.hasTopics == true
    else -> false
}

/**
 * Otevírá se chat seznamem témat? Skupina podle volby účtu (`viewAsTopics`). Bot s tématy
 * nikdy: s panelem i bez něj se otevírá konverzací, témata nese panel nebo záložky
 * (viz [botForumLayout]); TDLib mu `viewAsTopics` stejně nedává.
 */
internal suspend fun TdlClient.opensAsTopics(chat: Chat): Boolean =
    chat.type !is ChatTypePrivate && chat.viewAsTopics && isForum(chat)

/** Bot, se kterým je soukromý chat; jiný chat (i soukromý s člověkem) `null`. Lokální dotaz. */
internal suspend fun TdlClient.chatBot(chat: Chat): UserTypeBot? =
    (chat.type as? ChatTypePrivate)?.let { getUser(userId = it.userId).toResult().getOrNull()?.type as? UserTypeBot }

private fun Stickers.customEmojiIds(): List<Long> =
    stickers.filterNotNull().mapNotNull { (it.fullType as? StickerFullTypeCustomEmoji)?.customEmojiId }
