package eu.tintera.plume.core.telegram

import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.withIndex
import dev.g000sha256.tdl.dto.UpdateUser
import dev.g000sha256.tdl.dto.UpdateUserFullInfo
import dev.g000sha256.tdl.dto.UpdateSecretChat
import dev.g000sha256.tdl.dto.UpdateChatPermissions
import dev.g000sha256.tdl.dto.UpdateSupergroup
import dev.g000sha256.tdl.dto.UpdateBasicGroup
import dev.g000sha256.tdl.dto.UpdateForumTopicInfo
import dev.g000sha256.tdl.dto.UpdateChatMessageAutoDeleteTime
import dev.g000sha256.tdl.dto.UpdateChatMessageSender
import dev.g000sha256.tdl.dto.UpdateChatHasScheduledMessages
import dev.g000sha256.tdl.dto.UpdateSpeechRecognitionInFile
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlin.random.Random
import dev.g000sha256.tdl.dto.MessageSuggestBirthdate
import dev.g000sha256.tdl.dto.InputChatPhotoStatic
import dev.g000sha256.tdl.dto.InputChatPhotoAnimation
import dev.g000sha256.tdl.dto.MessageSuggestProfilePhoto
import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.MessageLiveLocation
import dev.g000sha256.tdl.dto.InputMessageReplyTo
import dev.g000sha256.tdl.dto.MessageRichMessage
import dev.g000sha256.tdl.dto.RichMessage
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.InputMessageChecklist
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.SecretChatStatePending
import dev.g000sha256.tdl.dto.SecretChatStateClosed
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.dto.UserTypeRegular
import dev.g000sha256.tdl.dto.ImportedContact
import dev.g000sha256.tdl.dto.OptionValueInteger
import dev.g000sha256.tdl.dto.InputPollTypeRegular
import dev.g000sha256.tdl.dto.InputPollTypeQuiz
import dev.g000sha256.tdl.dto.LiveLocation
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.Venue
import dev.g000sha256.tdl.dto.InputPollOption
import dev.g000sha256.tdl.dto.InputMessagePoll
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.InputMessageContact
import dev.g000sha256.tdl.dto.Contact
import dev.g000sha256.tdl.dto.LoginUrlInfoRequestConfirmation
import dev.g000sha256.tdl.dto.LoginUrlInfoOpen
import dev.g000sha256.tdl.dto.ChatActionCancel
import dev.g000sha256.tdl.dto.ChatActionTyping
import dev.g000sha256.tdl.dto.ChatActionWatchingAnimations
import dev.g000sha256.tdl.dto.StickerFormatTgs
import dev.g000sha256.tdl.dto.BotCommands
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.CanSendMessageToUserResultOk
import dev.g000sha256.tdl.dto.CanSendMessageToUserResultUserHasPaidMessages
import dev.g000sha256.tdl.dto.CanSendMessageToUserResultUserIsDeleted
import dev.g000sha256.tdl.dto.CanSendMessageToUserResultUserRestrictsNewChats
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.DraftMessage
import dev.g000sha256.tdl.dto.DraftMessageContentText
import dev.g000sha256.tdl.dto.TextEntityTypeTextUrl
import dev.g000sha256.tdl.dto.TextEntityTypeUrl
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputAnimation
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputMessageVenue
import dev.g000sha256.tdl.dto.InputMessageLiveLocation
import dev.g000sha256.tdl.dto.InputMessageLocation
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageAnimation
import dev.g000sha256.tdl.dto.InputMessageContent
import dev.g000sha256.tdl.dto.InputMessageDice
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.InputAudio
import dev.g000sha256.tdl.dto.InputMessageAudio
import dev.g000sha256.tdl.dto.InputMessagePhoto
import dev.g000sha256.tdl.dto.InputMessageReplyToExternalMessage
import dev.g000sha256.tdl.dto.InputMessageReplyToMessage
import dev.g000sha256.tdl.dto.InputMessageSticker
import dev.g000sha256.tdl.dto.InputMessageStory
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.InputMessageVideo
import dev.g000sha256.tdl.dto.InputMessageVideoNote
import dev.g000sha256.tdl.dto.InputMessageVoiceNote
import dev.g000sha256.tdl.dto.InputPhoto
import dev.g000sha256.tdl.dto.InputSticker
import dev.g000sha256.tdl.dto.InputThumbnail
import dev.g000sha256.tdl.dto.InputVideo
import dev.g000sha256.tdl.dto.InputVideoNote
import dev.g000sha256.tdl.dto.InputVoiceNote
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageTopicThread
import dev.g000sha256.tdl.dto.MessageTopic
import dev.g000sha256.tdl.dto.MessageTopicForum
import dev.g000sha256.tdl.dto.MessageTopicSavedMessages
import dev.g000sha256.tdl.dto.MessageTopicDirectMessages
import dev.g000sha256.tdl.dto.MessageSourceDirectMessagesChatTopicHistory
import dev.g000sha256.tdl.dto.DirectMessagesChatTopic
import dev.g000sha256.tdl.dto.MessageSourceForumTopicHistory
import dev.g000sha256.tdl.dto.ForumTopic as TdlForumTopic
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import dev.g000sha256.tdl.dto.MessageSourceChatHistory
import dev.g000sha256.tdl.dto.MessageSourceMessageThreadHistory
import dev.g000sha256.tdl.dto.MessageThreadInfo
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.Story
import dev.g000sha256.tdl.dto.TextEntity
import dev.g000sha256.tdl.TdlThrowable
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.ChatMembersFilterMention
import dev.g000sha256.tdl.dto.TextEntityTypeMentionName
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * Konverzace nad TDLib.
 *
 * **Jména odesílatelů se kešují.** Ve skupině pošle padesát zpráv deset lidí; bez keše by to bylo
 * padesát `getUser` volání jen kvůli hlavičkám bublin.
 */
class TdlConversationRepository(
    private val holder: TelegramClientHolder,
    /**
     * Téma skupiny s tématy, na které je konverzace zúžená (viz [inForumTopic]), nebo `null`.
     *
     * **Zúžení je parametr, ne obal** jako u vlákna komentářů: téma se TDLib předává v každém
     * odeslání, konceptu, „píše…" i hledání (`topicId`), a obal by musel přepsat přes dvacet
     * metod jen kvůli jednomu argumentu.
     */
    private val forumTopicId: Int? = null,
    /** Téma Uložených zpráv (zprávy uložené z jednoho chatu), viz [inSavedTopic]; `null` = všechny. */
    private val savedTopicId: Long? = null,
    /** Odkud vzít hlavičku tématu Uložených zpráv — TDLib jedno téma dotazem nevydá. */
    private val savedTopics: SavedTopicsRepository? = null,
    /** Vlákno přímých zpráv kanálu (správce s jedním odběratelem), viz [inDirectTopic]. */
    private val directTopicId: Long? = null,
    /** Odkud vzít vlákno přímých zpráv — jméno odesílatele, koncept, nepřečtené. */
    private val directTopics: DirectTopicsRepository? = null,
) : ConversationRepository,
    PollActions by TdlPollActions(holder),
    ModerationActions by TdlModerationActions(holder),
    SponsoredContentActions by TdlSponsoredContentActions(holder),
    ChatImportActions by TdlChatImportActions(holder),
    BotActions by TdlBotActions(holder) {

    /**
     * Téma pro ODESLÁNÍ, koncept, „píše…" a zmínky; `null` = celý chat. Téma Uložených zpráv sem
     * nepatří: TDLib do něj odeslat nedovolí a zpráva bez tématu padne do Mých poznámek.
     */
    private val topic: MessageTopic? = forumTopicId?.let { MessageTopicForum(forumTopicId = it) }
        ?: directTopicId?.let { MessageTopicDirectMessages(directMessagesChatTopicId = it) }

    /** Téma pro ČTENÍ — hledání, připnuté, nepřečtené značky. Tady téma Uložených zpráv platí. */
    private val readTopic: MessageTopic? =
        topic ?: savedTopicId?.let { MessageTopicSavedMessages(savedMessagesTopicId = it) }

    /*
     * Keše a převod MUSÍ být deklarované před částmi, které je berou (`media`, `pinned`,
     * `reactions`): vlastnosti se inicializují v pořadí deklarace a část výš by dostala `null`.
     */

    /** Keše odesílatelů, vlastního id, botů, efektů a příběhů — viz [TdlMessageCaches]. */
    private val caches = TdlMessageCaches(holder)

    /** Převod zpráv z TDLib (a dočtené celé články) — viz [TdlMessageConverter]. */
    private val converter = TdlMessageConverter(holder, caches)

    /**
     * Skok na datum: `getChatMessageByDate` vrací POSLEDNÍ zprávu před okamžikem, ne první po
     * něm. Cíl je proto zpráva hned za ní (historie o jednu novější). Když před okamžikem nic
     * není (404 — den je starší než chat), vezme se nejstarší zpráva: historie od nejmenšího id
     * serveru směrem k novějším. V tématu Uložených zpráv a ve vlákně přímých zpráv mají obojí
     * vlastní volání (`getSavedMessagesTopicMessageByDate`, `getDirectMessagesChatTopicMessageByDate`)
     * a historie ([history]) je jejich — v celém chatu by se trefila zpráva mimo ně.
     */
    override suspend fun firstMessageFrom(chatId: Long, epochSeconds: Int): Result<Long?> = runCatching {
        val date = epochSeconds - 1
        val byDate = when {
            savedTopicId != null -> client.getSavedMessagesTopicMessageByDate(savedMessagesTopicId = savedTopicId, date = date)
            directTopicId != null -> client.getDirectMessagesChatTopicMessageByDate(chatId = chatId, topicId = directTopicId, date = date)
            else -> client.getChatMessageByDate(chatId = chatId, date = date)
        }
        val before = byDate.toResult()
            .map<Long?, Message> { it.id }
            .recoverCatching { failure -> if (failure is TdlThrowable && failure.code == NOT_FOUND) null else throw failure }
            .getOrThrow()
        val from = before ?: FIRST_SERVER_MESSAGE_ID
        // TDLib vrací napřed, co má v lokální databázi — u staré historie s oknem jedné novější
        // přišla zpráva samotná a jedna STARŠÍ, novější ne (ověřeno na kanálu). S oknem pěti
        // novějších dorazily hned; pro jistotu se dotaz opakuje, jak radí dokumentace
        // `getChatHistory`, dokud novější nepřijde.
        var target: Long? = null
        repeat(NEWER_ATTEMPTS) {
            val ids = if (savedTopicId != null || directTopicId != null) {
                history(chatId = chatId, fromMessageId = from, limit = NEWER_WINDOW + 1, offset = -NEWER_WINDOW).getOrThrow().map { it.id }
            } else {
                client.getChatHistory(chatId = chatId, fromMessageId = from, offset = -NEWER_WINDOW, limit = NEWER_WINDOW + 1, onlyLocal = false)
                    .toResult().getOrThrow().messages.filterNotNull().map { it.id }
            }
            target = firstMessageAfter(before, ids)
            if (target != null) return@runCatching target
        }
        target
    }.onFailure { logger.w(it) { "Zprávu podle data se nepodařilo najít." } }

    /** Média, kalendář, počty po dnech, statistika a místa v chatu — viz [TdlChatMedia]. */
    private val media = TdlChatMedia(holder, converter, caches, forumTopicId, savedTopicId, directTopicId, readTopic) { chatId, from, limit ->
        history(chatId = chatId, fromMessageId = from, limit = limit)
    }
    override suspend fun visualMedia(chatId: Long, messageId: Long, older: Int, newer: Int): Result<List<ChatMessage>> = media.visualMedia(chatId, messageId, older, newer)
    override suspend fun visualMediaPosition(chatId: Long, messageId: Long): Result<PhotoPosition?> = media.visualMediaPosition(chatId, messageId)
    override suspend fun sharedMedia(chatId: Long, kind: SharedMediaKind, fromMessageId: Long, query: String, offset: Int): Result<SharedMediaPage> =
        media.sharedMedia(chatId, kind, fromMessageId, query, offset)
    override suspend fun sharedMediaPositions(chatId: Long, kind: SharedMediaKind): Result<SharedMediaPositions> = media.sharedMediaPositions(chatId, kind)
    override suspend fun galleryMedia(offset: String): Result<GalleryPage> = media.galleryMedia(offset)
    override suspend fun sharedMediaCounts(chatId: Long): Result<SharedMediaCounts> = media.sharedMediaCounts(chatId)
    override suspend fun localSharedMediaCounts(chatId: Long): SharedMediaCounts? = media.localSharedMediaCounts(chatId)
    override suspend fun mediaCalendar(chatId: Long, fromMessageId: Long, kind: SharedMediaKind): Result<MediaCalendarPage> = media.mediaCalendar(chatId, fromMessageId, kind)
    override suspend fun messageCountsByDay(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
        zone: TimeZone,
        includeFrom: Boolean,
    ): Result<HistoryCounts> = media.messageCountsByDay(chatId, fromMessageId, onlyLocal, maxMessages, zone, includeFrom)
    override suspend fun messageStats(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<MessageStatsPage> = media.messageStats(chatId, fromMessageId, onlyLocal, maxMessages)
    override suspend fun chatLocations(
        chatId: Long,
        fromMessageId: Long,
        onlyLocal: Boolean,
        maxMessages: Int,
    ): Result<ChatLocationsPage> = media.chatLocations(chatId, fromMessageId, onlyLocal, maxMessages)

    override fun inForumTopic(topicId: Int): ConversationRepository =
        TdlConversationRepository(holder = holder, forumTopicId = topicId, savedTopics = savedTopics, directTopics = directTopics)

    override fun inSavedTopic(topicId: Long): ConversationRepository =
        TdlConversationRepository(holder = holder, savedTopicId = topicId, savedTopics = savedTopics, directTopics = directTopics)

    override fun inDirectTopic(topicId: Long): ConversationRepository =
        TdlConversationRepository(holder = holder, directTopicId = topicId, savedTopics = savedTopics, directTopics = directTopics)

    /**
     * Téma Uložených zpráv, jak ho zná seznam témat. Konverzace obnovená po zabití procesu ho
     * mít nemusí — pak se témata napřed dotáhnou.
     */
    private suspend fun savedTopic(): SavedTopic? {
        val id = savedTopicId ?: return null
        val repository = savedTopics ?: return null
        repository.topics.value?.firstOrNull { it.id == id }?.let { return it }
        repository.load()
        return repository.topics.value?.firstOrNull { it.id == id }
    }

    /** Vlákno přímých zpráv, jak ho TDLib zná teď — koncept a hranice přečtení jsou jeho. */
    private suspend fun directTopic(chatId: Long): DirectMessagesChatTopic? = directTopicId?.let {
        client.getDirectMessagesChatTopic(chatId = chatId, topicId = it).toResult().getOrNull()
    }

    /** Téma, jak ho TDLib zná teď — počty, hranice přečtení a koncept jsou jeho, ne skupiny. */
    private suspend fun forumTopic(chatId: Long): TdlForumTopic? = forumTopicId?.let {
        client.getForumTopic(chatId = chatId, forumTopicId = it).toResult().getOrNull()
    }

    /** Patří zpráva do konverzace? V tématu jen zprávy tématu, jinak všechny. */
    private fun inScope(message: Message): Boolean = when {
        forumTopicId != null -> (message.topicId as? MessageTopicForum)?.forumTopicId == forumTopicId
        savedTopicId != null -> (message.topicId as? MessageTopicSavedMessages)?.savedMessagesTopicId == savedTopicId
        directTopicId != null ->
            (message.topicId as? MessageTopicDirectMessages)?.directMessagesChatTopicId == directTopicId
        else -> true
    }

    private val logger = Logger.withTag("Conversation")

    private val client: TdlClient get() = holder.client

    private suspend fun Message.toChatMessage(isGroup: Boolean): ChatMessage = converter.chatMessage(this, isGroup)

    private suspend fun isGroup(chatId: Long): Boolean = converter.isGroup(chatId)

    private suspend fun myId(): Long? = caches.myId()

    private suspend fun resolveSender(senderId: Long): SenderInfo? = caches.resolveSender(senderId)

    private suspend fun Message.cachedFullArticle(): RichMessage? = converter.cachedFullArticle(this)

    override suspend fun story(posterChatId: Long, storyId: Int): MessageMedia.Story = caches.story(posterChatId, storyId)

    override suspend fun fullArticle(chatId: Long, messageId: Long): Result<ChatMessage> = converter.fullArticle(chatId, messageId)

    override suspend fun sendableEffects(ids: List<Long>): List<MessageEffect> = caches.sendableEffects(ids)

    override suspend fun history(
        chatId: Long,
        fromMessageId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)

        if (forumTopicId != null) {
            return client.getForumTopicHistory(
                chatId = chatId,
                forumTopicId = forumTopicId,
                fromMessageId = fromMessageId,
                offset = offset,
                limit = limit,
            )
                .toResult()
                .map { messages -> messages.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
        }

        if (directTopicId != null) {
            /*
             * Od nejnovější (`fromMessageId = 0`) čekal TDLib na server přes dvacet vteřin, i když
             * zprávy vlákna měl v lokální databázi (změřeno na emulátoru: 23,7 s proti 0,14 s).
             * Začíná se proto od poslední zprávy vlákna, kterou TDLib zná, s `offset = -1`:
             * `fromMessageId` sám ve výsledku není, o jednu novější ho tam vrátí.
             */
            val last = if (fromMessageId == 0L) directTopic(chatId)?.lastMessage?.id else null
            return client.getDirectMessagesChatTopicHistory(
                chatId = chatId,
                topicId = directTopicId,
                fromMessageId = last ?: fromMessageId,
                offset = if (last != null) offset - 1 else offset,
                limit = if (last != null) maxOf(limit, 1 - offset) else limit,
            )
                .toResult()
                .map { messages -> messages.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
        }

        if (savedTopicId != null) {
            return client.getSavedMessagesTopicHistory(
                savedMessagesTopicId = savedTopicId,
                fromMessageId = fromMessageId,
                offset = offset,
                limit = limit,
            )
                .toResult()
                .map { messages -> messages.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
        }

        return client.getChatHistory(
            chatId = chatId,
            fromMessageId = fromMessageId,
            // Nula = od `fromMessageId` čistě do minulosti. Záporný offset přidá tolik zpráv
            // NOVĚJŠÍCH (okno kolem zprávy, stránka směrem k přítomnosti); `limit` pak musí být
            // aspoň `-offset`.
            offset = offset,
            limit = limit,
            // `false` = smí sáhnout na server. S `true` by se po doscrollování na konec lokální
            // cache vrátil prázdný seznam a vypadalo by to jako konec historie.
            onlyLocal = false,
        )
            .toResult()
            // Prvky pole jsou v Kotlin metadatech nullable, i když je Java signatura má jako
            // `Message[]` — TDLib do díry po nedostupné zprávě vloží null.
            .map { messages -> messages.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
    }

    override suspend fun commentThread(chatId: Long, messageId: Long): Result<CommentThread> =
        client.getMessageThread(chatId = chatId, messageId = messageId)
            .toResult()
            .map { it.toCommentThread() }

    private fun MessageThreadInfo.toCommentThread() = CommentThread(
        chatId = chatId,
        rootMessageId = messageThreadId,
        lastReadMessageId = replyInfo?.lastReadInboxMessageId ?: 0L,
        unreadCount = unreadMessageCount,
        draft = draftMessage?.toSavedDraft(),
    )

    override suspend fun threadHistory(
        chatId: Long,
        threadId: Long,
        fromMessageId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        return client.getMessageThreadHistory(
            chatId = chatId,
            messageId = threadId,
            fromMessageId = fromMessageId,
            offset = offset,
            limit = limit,
        )
            .toResult()
            .map { messages -> messages.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
    }

    override fun newMessages(chatId: Long): Flow<ChatMessage> =
        holder.updates { newMessageUpdates }
            // Naplánovaná zpráva do historie nepatří; až odejde, přijde znovu jako běžná.
            .filter { it.message.chatId == chatId && it.message.schedulingState == null && inScope(it.message) }
            .map { it.message.toChatMessage(isGroup(chatId)) }

    override fun deletedMessages(chatId: Long): Flow<List<Long>> =
        holder.updates { deleteMessagesUpdates }
            // `isPermanent == false` znamená jen uvolnění z cache, ne smazání pro uživatele —
            // takovou zprávu z obrazovky odstranit nesmíme.
            .filter { it.chatId == chatId && it.isPermanent }
            .map { it.messageIds.toList() }

    override fun contentOpenedUpdates(chatId: Long): Flow<Long> =
        holder.updates { messageContentOpenedUpdates }
            .filter { it.chatId == chatId }
            .map { it.messageId }

    override suspend fun openContent(chatId: Long, messageId: Long): Result<Unit> =
        client.openMessageContent(chatId = chatId, messageId = messageId).toResult().map { }

    override suspend fun recognizeSpeech(chatId: Long, messageId: Long): Result<Unit> =
        client.recognizeSpeech(chatId = chatId, messageId = messageId).toResult().map { }

    /**
     * Rozpracovaný text chodí updatem s [recognitionId][UpdateSpeechRecognitionInFile.recognitionId],
     * které si volání vymyslí; odběr běží jen po dobu volání. Odebírá se DŘÍV než se pošle
     * dotaz — první update by jinak mohl přijít do prázdna.
     */
    override suspend fun recognizeSpeechInFile(path: String, onPartial: (String) -> Unit): Result<String> = coroutineScope {
        val recognitionId = Random.nextLong(1, Long.MAX_VALUE)
        val partials = launch(start = CoroutineStart.UNDISPATCHED) {
            holder.updates { speechRecognitionInFileUpdates }
                .filter { it.recognitionId == recognitionId }
                .collect { onPartial(it.partialText) }
        }
        try {
            client.recognizeSpeechInFile(audioFile = InputFileLocal(path = path), recognitionId = recognitionId)
                .toResult()
                .map { it.text }
                .onFailure { logger.w(it) { "Přepis souboru se nepovedl." } }
        } finally {
            partials.cancel()
        }
    }

    override suspend fun speechLanguages(chatId: Long): Result<List<String>> =
        client.getSpeechRecognitionLanguages(chatId = chatId)
            .toResult()
            .map { languages -> languages.languageCodes.filter { it.isNotBlank() } }
            .onFailure { logger.w(it) { "Jazyky řeči v chatu $chatId nejde zjistit." } }

    override suspend fun clickAnimatedEmoji(chatId: Long, messageId: Long): Result<Int?> =
        client.clickAnimatedEmojiMessage(chatId = chatId, messageId = messageId)
            .toResult()
            // Jiný formát než `.tgs` přehrát neumíme; emoji pak odpoví jen samo, jako bez efektu.
            .map { sticker -> sticker.takeIf { it.format is StickerFormatTgs }?.sticker?.id }
            // 404 = emoji vlastní efekt nemá, není to chyba.
            .recoverCatching { failure -> if (failure is TdlThrowable && failure.code == NOT_FOUND) null else throw failure }

    override fun emojiInteractions(chatId: Long): Flow<EmojiInteraction> =
        holder.updates { animatedEmojiMessageClickedUpdates }
            .filter { it.chatId == chatId && it.sticker.format is StickerFormatTgs }
            .map { EmojiInteraction(messageId = it.messageId, animationFileId = it.sticker.sticker.id) }

    override suspend fun sendWatchingAnimation(chatId: Long, emoji: String): Result<Unit> =
        client.sendChatAction(
            chatId = chatId,
            topicId = topic,
            businessConnectionId = "",
            action = ChatActionWatchingAnimations(emoji = emoji),
        )
            .toResult()
            .map { }

    override suspend fun approveSuggestedPost(chatId: Long, messageId: Long): Result<Unit> =
        // 0 = termín, který si návrh nese; bez něj se zveřejní hned.
        client.approveSuggestedPost(chatId = chatId, messageId = messageId, sendDate = 0).toResult().map { }

    override suspend fun declineSuggestedPost(chatId: Long, messageId: Long, comment: String): Result<Unit> =
        client.declineSuggestedPost(chatId = chatId, messageId = messageId, comment = comment.take(DECLINE_COMMENT_MAX))
            .toResult().map { }

    override suspend fun setDefaultSilent(chatId: Long, silent: Boolean): Result<Unit> =
        client.toggleChatDefaultDisableNotification(chatId = chatId, defaultDisableNotification = silent).toResult().map { }

    override suspend fun clearHistoryRights(chatId: Long): Result<ClearHistoryRights?> =
        client.getChat(chatId = chatId).toResult().map { it.clearHistoryRights() }

    override suspend fun clearHistory(chatId: Long, forAll: Boolean): Result<Unit> = when {
        // Téma Uložených zpráv a vlákno přímých zpráv mají vlastní volání; celý chat by smazal víc.
        savedTopicId != null -> client.deleteSavedMessagesTopicHistory(savedMessagesTopicId = savedTopicId)
        directTopicId != null -> client.deleteDirectMessagesChatTopicHistory(chatId = chatId, topicId = directTopicId)
        // Chat zůstane v seznamu: vyprázdnit, ne smazat (to je „Smazat chat").
        else -> client.deleteChatHistory(chatId = chatId, removeFromChatList = false, revoke = forAll)
    }.toResult().map { }

    override suspend fun clearHistoryBetween(chatId: Long, fromDate: Int, toDate: Int, forAll: Boolean): Result<Unit> = when {
        savedTopicId != null ->
            client.deleteSavedMessagesTopicMessagesByDate(savedMessagesTopicId = savedTopicId, minDate = fromDate, maxDate = toDate)
        directTopicId != null ->
            client.deleteDirectMessagesChatTopicMessagesByDate(chatId = chatId, topicId = directTopicId, minDate = fromDate, maxDate = toDate)
        else -> client.deleteChatMessagesByDate(chatId = chatId, minDate = fromDate, maxDate = toDate, revoke = forAll)
    }.toResult().map { }

    override suspend fun showOriginalContent(chatId: Long, messageId: Long): Result<Unit> =
        client.deleteMessageEphemeralContent(chatId = chatId, messageId = messageId).toResult().map { }

    override fun editedMessages(chatId: Long): Flow<ChatMessage> =
        merge(
            holder.updates { messageContentUpdates }.filter { it.chatId == chatId }.map { it.messageId },
            // Tlačítka bota se mění i bez změny obsahu — a pak přijde jen tenhle update.
            holder.updates { messageEditedUpdates }.filter { it.chatId == chatId }.map { it.messageId },
            // Kontrolu faktů server přidává (a mění) až po zveřejnění — a přijde jen tenhle update.
            holder.updates { messageFactCheckUpdates }.filter { it.chatId == chatId }.map { it.messageId },
            // Schválený nebo odmítnutý návrh příspěvku: mění se jen stav, obsah ne.
            holder.updates { messageSuggestedPostInfoUpdates }.filter { it.chatId == chatId }.map { it.messageId },
            // Bot nahradil obsah zprávy mizejícím (nebo ho uživatel vrátil) — obsah sám se nezměnil.
            holder.updates { messageEphemeralContentUpdates }.filter { it.chatId == chatId }.map { it.messageId },
        )
            .map { messageId ->
                // Update nese jen nový obsah, ne celou zprávu — zbytek se musí dočíst.
                client.getMessage(chatId = chatId, messageId = messageId)
                    .toResult()
                    .map { it.toChatMessage(isGroup(chatId)) }
            }
            // Přeplánování je úprava zprávy — naplánovaná by se tudy vmíchala do historie.
            .filter { it.isSuccess && it.getOrNull()?.schedule == null }
            .map { it.getOrThrow() }

    /** Reakce, nepřečtené značky, zmínky a informace o zprávě — viz [TdlMessageReactions]. */
    private val reactions = TdlMessageReactions(holder, converter, caches, forumTopicId, savedTopicId, directTopicId, topic, readTopic) { forumTopic(it) }
    override fun interactionUpdates(chatId: Long): Flow<MessageInteractions> = reactions.interactionUpdates(chatId)
    override fun unreadMarks(chatId: Long): Flow<UnreadMarks> = reactions.unreadMarks(chatId)
    override fun unreadMarkChanges(chatId: Long): Flow<UnreadMarkChange> = reactions.unreadMarkChanges(chatId)
    override suspend fun oldestUnreadMark(chatId: Long, kind: UnreadMarkKind): Result<Long?> = reactions.oldestUnreadMark(chatId, kind)
    override suspend fun readAllMarks(chatId: Long, kind: UnreadMarkKind): Result<Unit> = reactions.readAllMarks(chatId, kind)
    override suspend fun unreadMentions(chatId: Long, limit: Int): Result<List<ChatMessage>> = reactions.unreadMentions(chatId, limit)
    override suspend fun setReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        add: Boolean,
    ): Result<Unit> = reactions.setReaction(chatId, messageId, emoji, add)
    override suspend fun availableReactions(chatId: Long, messageId: Long): Result<ReactionChoices> = reactions.availableReactions(chatId, messageId)
    override suspend fun clearRecentReactions(): Result<Unit> = reactions.clearRecentReactions()
    override suspend fun reactionDetails(chatId: Long, messageId: Long, reaction: String?): Result<List<ReactionDetail>> = reactions.reactionDetails(chatId, messageId, reaction)
    override suspend fun messageInfo(chatId: Long, messageId: Long): Result<MessageInfo> = reactions.messageInfo(chatId, messageId)
    override suspend fun messageActions(chatId: Long, messageId: Long): Result<MessageActions> = reactions.messageActions(chatId, messageId)

    /**
     * `quote` jde `null`: jinou citaci chce server jen u `needAnotherReplyQuote`, a taková zpráva
     * se k opakování nenabízí ([toSendFailure]). Hvězdy taky ne — placené zprávy Plume neumí.
     * Zpráva, kterou TDLib znovu poslat nedokázal, má ve výsledku `null`; když je to každá, je to
     * neúspěch, jinak by ťuknutí nic neudělalo a nikdo by se nedozvěděl proč.
     */
    override suspend fun resend(chatId: Long, messageIds: List<Long>): Result<Unit> =
        client.resendMessages(
            chatId = chatId,
            messageIds = messageIds.sorted().toLongArray(),
            quote = null,
            paidMessageStarCount = 0,
        )
            .toResult()
            .mapCatching { result ->
                check(result.messages.any { it != null }) { "TDLib nic znovu neposlal: $messageIds" }
            }

    override suspend fun deleteMessages(
        chatId: Long,
        messageIds: List<Long>,
        revoke: Boolean,
    ): Result<Unit> =
        client.deleteMessages(
            chatId = chatId,
            messageIds = messageIds.toLongArray(),
            revoke = revoke,
        )
            .toResult()
            .map { }

    override suspend fun searchInChat(
        chatId: Long,
        query: String,
        fromMessageId: Long,
        senderUserId: Long?,
    ): Result<ChatSearchPage> = search(chatId, readTopic, query, fromMessageId, senderUserId)

    override suspend fun searchInThread(
        chatId: Long,
        threadId: Long,
        query: String,
        fromMessageId: Long,
        senderUserId: Long?,
    ): Result<ChatSearchPage> =
        search(chatId, MessageTopicThread(messageThreadId = threadId), query, fromMessageId, senderUserId)

    private suspend fun search(
        chatId: Long,
        topic: MessageTopic?,
        query: String,
        fromMessageId: Long,
        senderUserId: Long?,
    ): Result<ChatSearchPage> {
        // Tajný chat: `searchChatMessages` s dotazem TDLib odmítne („Message search is not
        // supported in secret chats") — zprávy na serveru nejsou, hledá se v lokální databázi.
        if (query.isNotBlank() && client.getChat(chatId = chatId).toResult().getOrNull()?.type is ChatTypeSecret) {
            return searchSecret(chatId, query, fromMessageId, senderUserId)
        }
        return client.searchChatMessages(
            chatId = chatId,
            topicId = topic,
            query = query,
            senderId = senderUserId?.let { MessageSenderUser(userId = it) },
            fromMessageId = fromMessageId,
            offset = 0,
            limit = IN_CHAT_SEARCH_PAGE,
            filter = null,
        )
            .toResult()
            .map { found ->
                val messages = found.messages.filterNotNull()
                ChatSearchPage(
                    messageIds = messages.map { it.id },
                    // -1 = server odhad nemá.
                    total = found.totalCount.takeIf { it >= 0 },
                    nextFromMessageId = found.nextFromMessageId.takeIf { it != 0L },
                    hits = searchHits(chatId, messages),
                )
            }
    }

    /**
     * Hledání v tajném chatu (`searchSecretMessages`). Jedna stránka bez pokračování: offset je
     * u něj řetězec, kdežto hledání v konverzaci stránkuje podle id zprávy, a tajné chaty bývají
     * krátké — sto shod stačí. Odesílatele TDLib filtrovat neumí, tak se filtruje tady.
     */
    private suspend fun searchSecret(
        chatId: Long,
        query: String,
        fromMessageId: Long,
        senderUserId: Long?,
    ): Result<ChatSearchPage> {
        if (fromMessageId != 0L) return Result.success(ChatSearchPage(emptyList(), total = null, nextFromMessageId = null))
        return client.searchSecretMessages(
            chatId = chatId,
            query = query,
            offset = "",
            limit = SECRET_SEARCH_LIMIT,
            filter = null,
        )
            .toResult()
            .map { found ->
                val messages = found.messages.filterNotNull()
                    .filter { senderUserId == null || (it.senderId as? MessageSenderUser)?.userId == senderUserId }
                ChatSearchPage(
                    messageIds = messages.map { it.id },
                    total = messages.size,
                    nextFromMessageId = null,
                    hits = searchHits(chatId, messages),
                )
            }
    }

    /**
     * Řádky seznamu výsledků. Jméno odesílatele jen ve skupině (lokální dotaz, jako u bublin);
     * v soukromém chatu a kanálu je jasné z chatu.
     */
    private suspend fun searchHits(chatId: Long, messages: List<Message>): List<ChatSearchHit> {
        val group = isGroup(chatId)
        return messages.map { message ->
            ChatSearchHit(
                messageId = message.id,
                text = message.previewText(),
                date = message.date,
                isOutgoing = message.isOutgoing,
                senderName = if (group && !message.isOutgoing) resolveSender(message.senderId.plainId())?.title else null,
            )
        }
    }

    /** Připnuté zprávy — viz [TdlPinnedMessages]. */
    private val pinned = TdlPinnedMessages(holder, converter, forumTopicId, savedTopicId, directTopicId, readTopic)
    override suspend fun pinnedMessages(chatId: Long): Result<PinnedMessages> = pinned.pinnedMessages(chatId)
    override suspend fun unpin(chatId: Long, messageId: Long): Result<Unit> = pinned.unpin(chatId, messageId)
    override suspend fun unpinAll(chatId: Long): Result<Unit> = pinned.unpinAll(chatId)
    override suspend fun pin(
        chatId: Long,
        messageId: Long,
        notify: Boolean,
        onlyForSelf: Boolean,
    ): Result<Unit> = pinned.pin(chatId, messageId, notify, onlyForSelf)
    override fun pinnedMessageChanges(chatId: Long): Flow<Unit> = pinned.pinnedMessageChanges(chatId)

    override suspend fun forward(
        fromChatId: Long,
        messageIds: List<Long>,
        toChatId: Long,
        options: ForwardOptions,
    ): Result<Unit> =
        client.forwardMessages(
            chatId = toChatId,
            topicId = null,
            fromChatId = fromChatId,
            messageIds = messageIds.sorted().toLongArray(),
            options = SendOptions(silent = options.silent, schedule = options.schedule).toTdl(),
            // Kopie = bez „Přeposláno od …". Popisky jde vynechat jen u kopie, jinak je TDLib
            // ignoruje — posílat `true` bez kopie by jen předstíralo, že se něco stane.
            sendCopy = options.hideSender,
            removeCaption = options.hideSender && options.hideCaptions,
        )
            .toResult()
            .map { }

    override suspend fun sendStory(toChatId: Long, posterChatId: Long, storyId: Int, options: SendOptions): Result<Unit> =
        client.sendMessage(
            chatId = toChatId,
            options = options.toTdl(),
            inputMessageContent = InputMessageStory(storyPosterChatId = posterChatId, storyId = storyId),
        ).toResult()
            .onFailure { logger.w(it) { "Příběh $posterChatId/$storyId do $toChatId" } }
            .map { }

    override suspend fun forwardCapabilities(chatId: Long, messageIds: List<Long>): ForwardCapabilities =
        coroutineScope {
            // Zpráva kvůli popisku a příznaky kvůli kopii — pro každou zprávu obojí souběžně.
            val found = messageIds.map { id ->
                async {
                    val message = async { client.getMessage(chatId = chatId, messageId = id).toResult().getOrNull() }
                    val properties = async { client.getMessageProperties(chatId = chatId, messageId = id).toResult().getOrNull() }
                    message.await() to properties.await()
                }
            }.awaitAll()
            if (found.any { (message, properties) -> message == null || properties == null }) {
                return@coroutineScope ForwardCapabilities()
            }
            ForwardCapabilities(
                canHideSender = found.all { (_, properties) -> properties!!.canBeCopied },
                // Popisek = text u přílohy. U typů bez přílohy je text naše vlastní věta
                // („Anketa: …"), ne popisek, který by kopie mohla vynechat.
                hasCaptions = found.any { (message, _) ->
                    message!!.messageMedia() != null && message.captionBody().text.isNotBlank()
                },
            )
        }

    /**
     * Hledáním s filtrem, jako [visualMedia]: jedno volání vrátí skladbu, novější (záporný
     * `offset`) i starší. Hlasovky filtr nebere, ty jsou `VoiceNote`.
     *
     * **`offset = -1` NOVĚJŠÍ zprávu nepřinese**, jen tu samotnou — ověřeno logem: od téže
     * zprávy dal `-1` [skladba, starší, starší] a `-2` [novější, skladba, starší, starší].
     * Proto `-2`; zpráva sama se ve výsledku odfiltruje podle id.
     */
    override suspend fun musicNeighbors(chatId: Long, messageId: Long): Result<MusicNeighbors> {
        val isGroup = isGroup(chatId)
        return client.searchChatMessages(
            chatId = chatId,
            topicId = null,
            query = "",
            senderId = null,
            fromMessageId = messageId,
            offset = -2,
            limit = 4,
            filter = SearchMessagesFilterAudio(),
        )
            .toResult()
            .map { found ->
                val tracks = found.messages.filterNotNull()
                    .map { it.toChatMessage(isGroup) }
                    .filter { it.media is MessageMedia.Audio }
                MusicNeighbors(
                    previous = tracks.filter { it.id < messageId }.maxByOrNull { it.id },
                    next = tracks.filter { it.id > messageId }.minByOrNull { it.id },
                )
            }
    }

    override suspend fun message(chatId: Long, messageId: Long): Result<ChatMessage> {
        val isGroup = isGroup(chatId)
        return client.getMessage(chatId = chatId, messageId = messageId)
            .toResult()
            .map { it.toChatMessage(isGroup) }
    }

    override suspend fun recentLiveLocations(chatId: Long): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        return client.searchChatRecentLocationMessages(chatId = chatId, limit = RECENT_LOCATIONS_LIMIT)
            .toResult()
            .map { messages ->
                messages.messages.filterNotNull()
                    .filter { it.content is MessageLiveLocation && inScope(it) }
                    .map { it.toChatMessage(isGroup) }
            }
    }

    override fun sentMessageUpdates(chatId: Long): Flow<SentMessageUpdate> = merge(
        holder.updates { messageSendSucceededUpdates }
            // Potvrzení NAPLÁNOVANÉ zprávy (odešla na server, ale čeká na svůj čas) do historie
            // nepatří — `withSentMessage` by ji do seznamu vložil.
            .filter { it.message.chatId == chatId && it.message.schedulingState == null }
            .map { update ->
                SentMessageUpdate.Succeeded(
                    oldMessageId = update.oldMessageId,
                    message = update.message.toChatMessage(isGroup(chatId)),
                )
            },
        holder.updates { messageSendFailedUpdates }
            .filter { it.message.chatId == chatId && it.message.schedulingState == null }
            .map { update ->
                SentMessageUpdate.Failed(
                    oldMessageId = update.oldMessageId,
                    message = update.message.toChatMessage(isGroup(chatId)),
                )
            },
    )

    override fun readOutboxUpdates(chatId: Long): Flow<Long> =
        holder.updates { chatReadOutboxUpdates }
            .filter { it.chatId == chatId }
            .map { it.lastReadOutboxMessageId }

    override suspend fun lastReadOutboxMessageId(chatId: Long): Result<Long> =
        client.getChat(chatId).toResult().map { it.lastReadOutboxMessageId }

    /**
     * Odešle zprávu.
     *
     * Entity se **dohledávají před odesláním** (`getTextEntities`). Bez toho by odkaz odešel jako
     * mrtvý text: server si ho sám neoznačí a příjemce by dostal řetězec, na který se nedá
     * kliknout. Když dohledání selže, zpráva stejně odejde — přijít o odkaz je lepší než
     * nepřijmout zprávu vůbec.
     */
    /**
     * Na co odpověď míří: celá zpráva, nebo úryvek z ní ([quote]).
     *
     * Formátování úryvku se bere z PŮVODNÍ zprávy (`getMessage` je lokální — zpráva, na kterou se
     * odpovídá, je načtená). Když se úryvek nenajde nebo zprávu přečíst nejde, odpoví se na celou
     * zprávu: to je pořád odpověď, kterou uživatel chtěl, jen bez zúžení.
     * `pollOptionId` je prázdný řetězec, ne `null` — pole je v TDLib nenullovatelné.
     */
    private suspend fun replyInput(chatId: Long, messageId: Long?, quote: ReplyQuote?): InputMessageReplyTo? {
        messageId ?: return null
        val external = externalReplies.value[chatId]?.takeIf { it.messageId == messageId }
        val sourceChatId = external?.fromChatId ?: chatId
        val inputQuote = quote?.let {
            val message = client.getMessage(chatId = sourceChatId, messageId = messageId).toResult().getOrNull()
            when (val content = message?.content) {
                // Článek: úryvek z textu bubliny po kusech článku (dočtený celý, když ho bublina ukazuje).
                is MessageRichMessage -> {
                    val (rendered, spans) = (message.cachedFullArticle() ?: content.message).blocks
                        .toRichQuoteSource(richMediaLabels())
                    articleQuoteInput(rendered, spans, it)
                }
                else -> content?.quotableText()?.let { text -> quoteInput(text, it) }
            } ?: null.also { logger.w { "Citovaný úryvek se ve zprávě $messageId nenašel, odpovídám na celou." } }
        }
        if (external != null) {
            return InputMessageReplyToExternalMessage(
                chatId = external.fromChatId,
                messageId = messageId,
                quote = inputQuote,
                checklistTaskId = 0,
                pollOptionId = "",
            )
        }
        return InputMessageReplyToMessage(
            messageId = messageId,
            quote = inputQuote,
            checklistTaskId = 0,
            pollOptionId = "",
        )
    }

    /** Odpovědi na zprávy z jiného chatu podle cílového chatu, viz [setExternalReply]. */
    private val externalReplies = MutableStateFlow<Map<Long, ExternalReplyTarget>>(emptyMap())

    override fun setExternalReply(chatId: Long, reply: ExternalReplyTarget?) {
        externalReplies.update { if (reply == null) it - chatId else it + (chatId to reply) }
    }

    override suspend fun send(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions?,
        quote: ReplyQuote?,
        options: SendOptions,
        mentions: List<NameMention>,
        formats: List<FormatSpan>,
    ): Result<ChatMessage> {
        val entities = detectEntities(text, mentions, formats)
        val content = InputMessageText(
            text = FormattedText(text = text, entities = entities),
            linkPreviewOptions = linkPreview?.toTdl(),
            clearDraft = true,
        )
        val replyTo = replyInput(chatId, replyToMessageId, quote)

        sendEphemeralText(chatId, text, replyToMessageId, replyTo, content)?.let { return it }

        return client.sendMessage(
            chatId = chatId,
            // Vlákna (fóra) fáze 2 neřeší — null znamená hlavní vlákno chatu.
            topicId = topic,
            replyTo = replyTo,
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = content,
        )
            .toResult()
            // TDLib vrací zprávu okamžitě, s dočasným id a stavem Pending.
            .map { it.toChatMessage(isGroup(chatId)) }
    }

    override suspend fun sendDice(
        chatId: Long,
        emoji: String,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> =
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            replyMarkup = null,
            // Hod jde z pole jako text, takže koncept maže stejně jako odeslaný text.
            inputMessageContent = InputMessageDice(emoji = emoji, clearDraft = true),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun sendVoiceNote(
        chatId: Long,
        path: String,
        durationSeconds: Int,
        waveform: ByteArray,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
        uploadedFileId: Int?,
    ): Result<ChatMessage> =
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessageVoiceNote(
                voiceNote = InputVoiceNote(
                    // Předem nahraný soubor se pošle podle id — TDLib použije už nahrané části.
                    voiceNote = uploadedFileId?.let { InputFileId(id = it) } ?: InputFileLocal(path = path),
                    duration = durationSeconds,
                    waveform = waveform,
                ),
                caption = null,
                selfDestructType = null,
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun sendVideoNote(
        chatId: Long,
        videoNote: OutgoingVideoNote,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<ChatMessage> =
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessageVideoNote(
                videoNote = InputVideoNote(
                    // Předem nahraný soubor se pošle podle id — TDLib použije už nahrané části.
                    videoNote = videoNote.uploadedFileId?.let { InputFileId(id = it) } ?: InputFileLocal(path = videoNote.path),
                    thumbnail = videoNote.thumbnail?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    duration = videoNote.durationSeconds,
                    length = videoNote.length,
                ),
                selfDestructType = null,
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun sendAttachments(
        chatId: Long,
        attachments: List<OutgoingAttachment>,
        caption: String,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
        mentions: List<NameMention>,
        formats: List<FormatSpan>,
    ): Result<List<ChatMessage>> {
        require(attachments.isNotEmpty()) { "Není co poslat." }
        // Entity popisku se dohledávají jako u textu — jinak by odkaz v popisku odešel jako mrtvý text.
        val formattedCaption = caption.takeIf { it.isNotBlank() }
            ?.let { FormattedText(text = it, entities = detectEntities(it, mentions, formats)) }
        val contents = sendableTogether(attachments).mapIndexed { index, attachment ->
            attachment.toInputContent(caption = formattedCaption.takeIf { index == 0 })
        }

        return sendContents(chatId, contents, replyToMessageId, quote, options)
    }

    override suspend fun recentFiles(query: String): Result<List<RecentFile>> =
        client.searchOutgoingDocumentMessages(query = query, limit = RECENT_FILES_LIMIT).toResult().map { found ->
            found.messages.filterNotNull()
                .mapNotNull { message ->
                    val document = (message.content as? MessageDocument)?.document ?: return@mapNotNull null
                    RecentFile(
                        fileId = document.document.id,
                        name = document.fileName,
                        size = document.document.size.takeIf { it > 0 } ?: document.document.expectedSize,
                        sentAt = message.date,
                    )
                }
                // Výsledky jsou od nejnovějšího, takže zůstane poslední odeslání.
                .distinctBy { it.fileId }
        }

    override suspend fun sendFiles(
        chatId: Long,
        fileIds: List<Int>,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<List<ChatMessage>> {
        require(fileIds.isNotEmpty()) { "Není co poslat." }
        val contents = fileIds.map { id ->
            InputMessageDocument(
                // Soubor zůstane souborem, jako při prvním odeslání (`disableContentTypeDetection`).
                document = InputDocument(document = InputFileId(id = id), thumbnail = null, disableContentTypeDetection = true),
                caption = null,
            )
        }
        return sendContents(chatId, contents, replyToMessageId, quote, options)
    }

    /**
     * Obsahy jako jedna zpráva, nebo víc najednou jako album (`sendMessageAlbum`); vrací odeslané
     * zprávy (s dočasnými id, potvrzení přijde updatem).
     */
    private suspend fun sendContents(
        chatId: Long,
        contents: List<InputMessageContent>,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        val replyTo = replyInput(chatId, replyToMessageId, quote)
        if (contents.size == 1) {
            return client.sendMessage(
                chatId = chatId,
                topicId = topic,
                replyTo = replyTo,
                options = options.toTdl(),
                replyMarkup = null,
                inputMessageContent = contents.single(),
            ).toResult().map { listOf(it.toChatMessage(isGroup)) }
        }
        return client.sendMessageAlbum(
            chatId = chatId,
            topicId = topic,
            replyTo = replyTo,
            options = options.toTdl(),
            inputMessageContents = contents.toTypedArray(),
        ).toResult().map { sent -> sent.messages.filterNotNull().map { it.toChatMessage(isGroup) } }
    }

    private fun OutgoingAttachment.toInputContent(caption: FormattedText?): InputMessageContent {
        val file = InputFileLocal(path = path)
        if (mode == AttachmentMode.AsFile || this is OutgoingAttachment.Document) {
            // Náhled, který už je připravený (video, obal skladby, obrázek jako soubor), jde se
            // souborem: příjemce pak v bublině vidí snímek místo ikony. Fotka jako soubor ho nemá.
            val preview = when (this) {
                is OutgoingAttachment.Document -> thumbnail
                is OutgoingAttachment.Video -> thumbnail
                is OutgoingAttachment.Audio -> cover
                is OutgoingAttachment.Photo -> null
            }
            return InputMessageDocument(
                document = InputDocument(
                    document = file,
                    thumbnail = preview?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    // Soubor zůstane souborem: bez toho by TDLib z odeslaného videa nebo hudby
                    // udělal přehrávatelnou zprávu, a uživatel posílal výslovně „soubor".
                    disableContentTypeDetection = true,
                ),
                caption = caption,
            )
        }
        return when (this) {
            is OutgoingAttachment.Photo -> InputMessagePhoto(
                photo = InputPhoto(
                    photo = file,
                    // Náhled se posílá jen v tajných chatech; jinak ho server vyrobí sám.
                    thumbnail = null,
                    video = null,
                    addedStickerFileIds = intArrayOf(),
                    width = width,
                    height = height,
                ),
                caption = caption,
                showCaptionAboveMedia = false,
                selfDestructType = selfDestructType?.toTdl(),
                hasSpoiler = hasSpoiler,
            )

            is OutgoingAttachment.Video -> InputMessageVideo(
                video = InputVideo(
                    video = file,
                    thumbnail = thumbnail?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    cover = null,
                    startTimestamp = 0,
                    addedStickerFileIds = intArrayOf(),
                    duration = durationSeconds,
                    width = width,
                    height = height,
                    supportsStreaming = streamable,
                ),
                caption = caption,
                showCaptionAboveMedia = false,
                selfDestructType = selfDestructType?.toTdl(),
                hasSpoiler = hasSpoiler,
            )

            is OutgoingAttachment.Document -> InputMessageDocument(
                document = InputDocument(
                    document = file,
                    thumbnail = thumbnail?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    // Soubor zůstane souborem: bez toho by TDLib z odeslaného videa nebo hudby
                    // udělal přehrávatelnou zprávu, a uživatel posílal výslovně „soubor".
                    disableContentTypeDetection = true,
                ),
                caption = caption,
            )

            is OutgoingAttachment.Audio -> InputMessageAudio(
                audio = InputAudio(
                    audio = file,
                    albumCoverThumbnail = cover?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    duration = durationSeconds,
                    title = title.orEmpty(),
                    performer = performer.orEmpty(),
                ),
                caption = caption,
            )
        }
    }

    override suspend fun sendSticker(
        chatId: Long,
        sticker: StickerItem,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<ChatMessage> {
        val file = InputFileId(id = sticker.sendFileId)

        return client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessageSticker(
                sticker = InputSticker(
                    sticker = file,
                    // Náhled se nahrává jen u nových samolepek; tahle už na serveru je.
                    thumbnail = null,
                    width = sticker.preview.width,
                    height = sticker.preview.height,
                ),
                emoji = sticker.preview.emoji,
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }
            .onSuccess {
                // Nedávné se udržují i samy, ale výslovné přidání posune samolepku nahoru hned.
                // Neúspěch nevadí — zpráva už odešla.
                client.addRecentSticker(isAttached = false, sticker = file)
            }
    }

    override suspend fun sendAnimation(
        chatId: Long,
        animation: OutgoingAnimation,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> =
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            replyMarkup = null,
            inputMessageContent = InputMessageAnimation(
                animation = InputAnimation(
                    animation = InputFileLocal(path = animation.path),
                    thumbnail = animation.thumbnail?.let {
                        InputThumbnail(thumbnail = InputFileLocal(path = it.path), width = it.width, height = it.height)
                    },
                    addedStickerFileIds = intArrayOf(),
                    duration = animation.durationSeconds,
                    width = animation.width,
                    height = animation.height,
                ),
                caption = null,
                showCaptionAboveMedia = false,
                hasSpoiler = false,
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun addSharedContact(chatId: Long, messageId: Long): Result<Long> = runCatching {
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val contact = (message.content as? MessageContact)?.contact ?: error("Zpráva $messageId nenese kontakt.")
        check(contact.userId != 0L) { "Kontakt ve zprávě $messageId není na Telegramu." }
        client.addContact(
            userId = contact.userId,
            contact = ImportedContact(
                phoneNumber = contact.phoneNumber,
                // TDLib chce aspoň jeden znak křestního jména; bez něj vezmeme příjmení.
                firstName = contact.firstName.ifBlank { contact.lastName },
                lastName = if (contact.firstName.isBlank()) "" else contact.lastName,
                note = null,
            ),
            sharePhoneNumber = false,
        ).toResult().getOrThrow()
        contact.userId
    }

    override suspend fun blockFromReplies(messageId: Long, deleteMessage: Boolean, deleteAll: Boolean, reportSpam: Boolean): Result<Unit> =
        client.blockMessageSenderFromReplies(
            messageId = messageId,
            deleteMessage = deleteMessage,
            deleteAllMessages = deleteAll,
            reportSpam = reportSpam,
        ).toResult().map { }

    override suspend fun listenToAudio(audioFileId: Int, durationSeconds: Int): Result<Unit> =
        client.listenToAudio(audioFileId = audioFileId, duration = durationSeconds).toResult().map { }

    override suspend fun answerProtectionDisableRequest(chatId: Long, messageId: Long, approve: Boolean): Result<Unit> =
        client.processChatHasProtectedContentDisableRequest(chatId = chatId, requestMessageId = messageId, approve = approve)
            .toResult().map { }

    override suspend fun acceptSuggestedBirthdate(chatId: Long, messageId: Long): Result<Unit> = runCatching {
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val suggested = message.content as? MessageSuggestBirthdate ?: error("Zpráva $messageId nenese návrh data narození.")
        client.setBirthdate(birthdate = suggested.birthdate).toResult().getOrThrow()
    }

    override suspend fun acceptSuggestedPhoto(chatId: Long, messageId: Long): Result<Unit> = runCatching {
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val photo = (message.content as? MessageSuggestProfilePhoto)?.photo
            ?: error("Zpráva $messageId nenese návrh profilové fotky.")
        // Animovaná profilovka se nahraje jako video se snímkem pro statickou podobu, jinak
        // největší velikost fotky. Stahuje se synchronně — bez souboru není co nahrát.
        val animation = photo.animation
        val input = if (animation != null) {
            InputChatPhotoAnimation(
                animation = InputFileLocal(path = downloadedPath(animation.file.id)),
                mainFrameTimestamp = animation.mainFrameTimestamp,
            )
        } else {
            val biggest = photo.sizes.maxByOrNull { it.width * it.height } ?: error("Navržená fotka nemá velikost.")
            InputChatPhotoStatic(photo = InputFileLocal(path = downloadedPath(biggest.photo.id)))
        }
        client.setProfilePhoto(photo = input, isPublic = false).toResult().getOrThrow()
    }

    private suspend fun downloadedPath(fileId: Int): String =
        client.downloadFile(fileId = fileId, priority = 32, offset = 0, limit = 0, synchronous = true)
            .toResult().getOrThrow().local.path.takeIf { it.isNotBlank() }
            ?: error("Soubor $fileId se nestáhl.")

    override suspend fun contactCard(userId: Long): Result<MessageMedia.Contact> = runCatching {
        val user = client.getUser(userId = userId).toResult().getOrThrow()
        MessageMedia.Contact(
            name = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" "),
            phone = user.phoneNumber.takeIf { it.isNotBlank() }?.let(::contactPhone).orEmpty(),
            userId = userId,
            photoFileId = user.profilePhoto?.small?.id,
        )
    }

    override suspend fun sendContact(
        chatId: Long,
        userId: Long,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> {
        val user = client.getUser(userId = userId).toResult().getOrElse { return Result.failure(it) }
        return client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            replyMarkup = null,
            inputMessageContent = InputMessageContact(
                contact = Contact(
                    phoneNumber = user.phoneNumber,
                    firstName = user.firstName,
                    lastName = user.lastName,
                    vcard = "",
                    userId = userId,
                ),
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }
    }

    override suspend fun sendLocation(
        chatId: Long,
        place: Place,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> {
        val location = Location(latitude = place.latitude, longitude = place.longitude, horizontalAccuracy = 0.0)
        val content = if (place.title.isBlank()) {
            InputMessageLocation(location = location)
        } else {
            InputMessageVenue(
                venue = Venue(
                    location = location,
                    title = place.title,
                    address = place.address,
                    provider = place.provider,
                    id = place.id,
                    type = place.type,
                ),
            )
        }
        return client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            replyMarkup = null,
            inputMessageContent = content,
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }
    }

    override suspend fun sendLiveLocation(
        chatId: Long,
        fix: LiveFix,
        livePeriod: Int,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> =
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            replyMarkup = null,
            inputMessageContent = InputMessageLiveLocation(
                location = LiveLocation(
                    location = Location(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        horizontalAccuracy = fix.accuracyMeters.coerceIn(0.0, 1500.0),
                    ),
                    livePeriod = livePeriod,
                    heading = fix.heading,
                    proximityAlertRadius = 0,
                ),
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun sendGif(
        chatId: Long,
        gif: GifItem,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<ChatMessage> {
        val file = InputFileId(id = gif.animation.fileId)
        return client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessageAnimation(
                animation = InputAnimation(
                    animation = file,
                    // Soubor na serveru už je i s náhledem; nahrává se jen u nového GIFu.
                    thumbnail = null,
                    addedStickerFileIds = intArrayOf(),
                    duration = 0,
                    width = gif.animation.width,
                    height = gif.animation.height,
                ),
                caption = null,
                showCaptionAboveMedia = false,
                hasSpoiler = false,
            ),
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }
            .onSuccess {
                // Neúspěch nevadí — zpráva už odešla. Jen GIF nebude mezi uloženými nahoře.
                client.addSavedAnimation(animation = file)
            }
    }

    /**
     * Inline boti podle jména, pro JEDNU instanci klienta (po odhlášení je nový účet jiný).
     * Dotaz jde při každé pauze v psaní a `searchPublicChat` na neznámé jméno jde na server;
     * bez keše by se tentýž bot hledal znovu s každým písmenem dotazu.
     */
    private var inlineBots: Pair<TdlClient, MutableMap<String, InlineBotInfo?>>? = null

    override suspend fun inlineBot(username: String): Result<InlineBotInfo?> {
        val current = client
        val cache = inlineBots?.takeIf { it.first === current }?.second
            ?: mutableMapOf<String, InlineBotInfo?>().also { inlineBots = current to it }
        val key = username.lowercase()
        if (key in cache) return Result.success(cache[key])
        return current.searchPublicChat(username = username)
            .toResult()
            .mapCatching { chat ->
                val userId = (chat.type as? ChatTypePrivate)?.userId ?: return@mapCatching null
                val user = current.getUser(userId = userId).toResult().getOrThrow()
                val bot = user.type as? UserTypeBot ?: return@mapCatching null
                InlineBotInfo(
                    userId = userId,
                    username = user.usernames?.publicName() ?: username,
                    placeholder = bot.inlineQueryPlaceholder,
                    needLocation = bot.needLocation,
                )
            }
            // Neexistující jméno je taky odpověď („bot to není") a pamatuje se stejně.
            .recover { failure ->
                logger.i { "@$username se jako bot nenašel: ${failure.message}" }
                null
            }
            .onSuccess { cache[key] = it }
    }

    override suspend fun sendInlineResult(
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
    ): Result<ChatMessage> =
        client.sendInlineQueryResultMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = null,
            queryId = queryId,
            resultId = resultId,
            // „přes @bot" u zprávy nechává i oficiální klient; skrýt ho jde jen u pár botů od Telegramu.
            hideViaBot = false,
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }

    override suspend fun sendTyping(chatId: Long, typing: Boolean): Result<Unit> =
        client.sendChatAction(
            chatId = chatId,
            // Vlákna (fóra) zatím neřešíme, stejně jako u odesílání.
            topicId = topic,
            // Prázdný řetězec = obyčejný účet, ne firemní připojení. Parametr je nenullovatelný.
            businessConnectionId = "",
            action = if (typing) ChatActionTyping() else ChatActionCancel(),
        )
            .toResult()
            .map { }

    override suspend fun markRead(chatId: Long, messageIds: List<Long>): Result<Unit> =
        client.viewMessages(
            chatId = chatId,
            messageIds = messageIds.toLongArray(),
            // V tématu se čte téma; se zdrojem historie chatu by se přečtení tématu nepohnulo
            // (tatáž past jako u vlákna komentářů).
            source = when {
                forumTopicId != null -> MessageSourceForumTopicHistory()
                directTopicId != null -> MessageSourceDirectMessagesChatTopicHistory()
                else -> MessageSourceChatHistory()
            },
            // `forceRead = true`: bez toho TDLib označí za přečtené jen to, o čem si myslí,
            // že to uživatel opravdu viděl na obrazovce. My mu to tvrdíme sami.
            forceRead = true,
        )
            .toResult()
            .map { }
            .onSuccess {
                when {
                    forumTopicId != null -> markBotChatRead(chatId, messageIds)
                    directTopicId == null -> markBotTopicsRead(chatId, messageIds)
                }
            }

    /**
     * Téma v chatu s botem: přečtení se ohlásí i chatu. TDLib se zdrojem tématu posune jen
     * téma (`read_forum_topic_messages`) a server chat nedopočítá — ověřeno na emulátoru: po
     * přečtení odpovědi bota v tématu zůstal chatu v seznamu chatů odznak 1 (ve skupině s
     * tématy server chat dopočítá sám). Daň: chat se přečte až po nejnovější zhlédnutou
     * zprávu, takže starší nepřečtené z JINÉHO tématu chat přestane počítat; odznak toho tématu
     * zůstane. Zaseknutý odznak chatu, který zmizí až ve „Vše", je horší.
     */
    private suspend fun markBotChatRead(chatId: Long, messageIds: List<Long>) {
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return
        if (client.chatBot(chat)?.hasTopics != true) return
        client.viewMessages(chatId = chatId, messageIds = messageIds.toLongArray(), source = MessageSourceChatHistory(), forceRead = true)
            .toResult()
            .onFailure { logger.w(it) { "Přečtení chatu $chatId z tématu se nepodařilo ohlásit." } }
    }

    /**
     * Celý chat s botem s tématy („Vše", „Všechny zprávy"): přečtené zprávy z témat se ohlásí
     * i tématům. TDLib se zdrojem historie chatu posune jen chat (`read_dialog_inbox`), téma
     * ne, a server to tématu nedopočítá — ověřeno na emulátoru: odpověď bota přečtená ve „Vše"
     * nechala u tématu v panelu i seznamu odznak 1. Jen u bota: ve skupině s tématy to
     * ověřené není a každé ohlášení navíc je dotaz na server.
     */
    private suspend fun markBotTopicsRead(chatId: Long, messageIds: List<Long>) {
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return
        if (client.chatBot(chat)?.hasTopics != true) return
        val messages = client.getMessages(chatId = chatId, messageIds = messageIds.toLongArray())
            .toResult().getOrNull()?.messages?.filterNotNull() ?: return
        val byTopic = viewedByTopic(messages.map { ViewedMessage(it.id, (it.topicId as? MessageTopicForum)?.forumTopicId, it.isOutgoing) })
        byTopic.forEach { (topicId, ids) ->
            client.viewMessages(chatId = chatId, messageIds = ids.toLongArray(), source = MessageSourceForumTopicHistory(), forceRead = true)
                .toResult()
                .onFailure { logger.w(it) { "Přečtení tématu $topicId v chatu $chatId se nepodařilo ohlásit." } }
        }
    }

    override suspend fun markThreadRead(chatId: Long, messageIds: List<Long>): Result<Unit> =
        client.viewMessages(
            chatId = chatId,
            messageIds = messageIds.toLongArray(),
            source = MessageSourceMessageThreadHistory(),
            forceRead = true,
        )
            .toResult()
            .map { }

    override suspend fun openChat(chatId: Long): Result<Unit> =
        client.openChat(chatId = chatId)
            .toResult()
            .map { }
            // Chat, který lokální databáze nezná, TDLib otevřít odmítne. Uživateli se tím nic
            // nestane — jen přijde o odložení notifikace — takže se to jen loguje.
            .onFailure { logger.w(it) { "Otevření chatu se nepodařilo ohlásit." } }

    override suspend fun closeChat(chatId: Long): Result<Unit> =
        client.closeChat(chatId = chatId)
            .toResult()
            .map { }
            .onFailure { logger.w(it) { "Zavření chatu se nepodařilo ohlásit." } }

    override suspend fun editText(
        chatId: Long,
        messageId: Long,
        text: String,
        linkPreview: LinkPreviewOptions?,
        formats: List<FormatSpan>,
    ): Result<Unit> =
        client.editMessageText(
            chatId = chatId,
            messageId = messageId,
            replyMarkup = null,
            inputMessageContent = InputMessageText(
                text = FormattedText(text = text, entities = detectEntities(text, formats = formats)),
                // Volbu přebírá úprava z původní zprávy (`forEdit`). S `null` platí výchozí volba
                // serveru, takže úprava zprávy poslané BEZ náhledu by náhled vrátila (ověřeno Bot API).
                linkPreviewOptions = linkPreview?.toTdl(),
                // Úprava s konceptem chatu nesouvisí; smazat ho by uživateli vzalo rozepsaný text.
                clearDraft = false,
            ),
        )
            .toResult()
            .map { }

    override suspend fun editCaption(
        chatId: Long,
        messageId: Long,
        caption: String,
        formats: List<FormatSpan>,
    ): Result<Unit> =
        client.editMessageCaption(
            chatId = chatId,
            messageId = messageId,
            replyMarkup = null,
            caption = FormattedText(text = caption, entities = detectEntities(caption, formats = formats)),
            // Popisek nad médiem aplikace nekreslí, jen ho přenáší — nastavit ho mohl jiný klient
            // a úprava popisku by ho jinak tiše vrátila pod médium.
            showCaptionAboveMedia = currentContent(chatId, messageId).showsCaptionAboveMedia(),
        )
            .toResult()
            .map { }

    override suspend fun editMedia(
        chatId: Long,
        messageId: Long,
        replacement: MediaReplacement,
        caption: String,
        formats: List<FormatSpan>,
    ): Result<Unit> {
        val formatted = caption.takeIf { it.isNotBlank() }
            ?.let { FormattedText(text = it, entities = detectEntities(it, formats = formats)) }
        val content = when (replacement) {
            is MediaReplacement.File -> replacement.attachment.toInputContent(caption = formatted)
            // GIF z výběru na serveru už je i s náhledem, jako při odeslání (`sendGif`).
            is MediaReplacement.Gif -> InputMessageAnimation(
                animation = InputAnimation(
                    animation = InputFileId(id = replacement.gif.animation.fileId),
                    thumbnail = null,
                    addedStickerFileIds = intArrayOf(),
                    duration = 0,
                    width = replacement.gif.animation.width,
                    height = replacement.gif.animation.height,
                ),
                caption = formatted,
                showCaptionAboveMedia = false,
                hasSpoiler = false,
            )
        }
        return client.editMessageMedia(
            chatId = chatId,
            messageId = messageId,
            replyMarkup = null,
            inputMessageContent = content,
        )
            .toResult()
            .map { }
    }

    /** Obsah zprávy, jak ho zná lokální databáze; `null`, když ji TDLib nevydá. */
    private suspend fun currentContent(chatId: Long, messageId: Long): MessageContent? =
        client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrNull()?.content

    /**
     * Odkazy, zmínky a spol. v textu, který uživatel napsal, a k nim ruční formátování z pole.
     *
     * Bez toho by odkaz odešel jako mrtvý text: server si ho sám neoznačí. Když dohledání selže,
     * text odejde bez nich — přijít o odkaz je lepší než neodeslat vůbec. Ruční formátování
     * ([formats]) na dohledání nezávisí a odejde vždycky.
     *
     * **V kódu se nic nedohledává.** Kód nesmí obsahovat jiné entity (TDLib je z něj vyhodí)
     * a adresa napsaná do kódu má zůstat kódem, ne odkazem. **V odkazu s popiskem taky ne**:
     * adresa napsaná jako popisek by se jinak stala druhým odkazem přes tentýž text.
     */
    private suspend fun detectEntities(
        text: String,
        mentions: List<NameMention> = emptyList(),
        formats: List<FormatSpan> = emptyList(),
    ): Array<TextEntity> {
        // Úseky, do kterých dohledané entity nesmí: kód a odkaz s popiskem.
        val sealedRanges = formats.filter { it.format.family == TextFormat.Code || it.format == TextFormat.Link }
            .map { it.start until it.end }
        fun inSealed(offset: Int, length: Int) = sealedRanges.any { offset < it.last + 1 && offset + length > it.first }
        val detected = client.getTextEntities(text)
            .toResult()
            .map { it.entities.filterNotNull() }
            .getOrElse { failure ->
                logger.w(failure) { "Entity v odesílaném textu se nepodařilo dohledat." }
                emptyList()
            }
            .filterNot { inSealed(it.offset, it.length) }
        // Zmínky jménem pole nenese — pamatuje si je ViewModel a tady se dohledají v textu.
        val named = if (mentions.isEmpty()) emptyList() else nameMentionEntities(
            text = text,
            mentions = mentions,
            occupied = detected.map { it.offset until it.offset + it.length },
        )
            .filterNot { inSealed(it.offset, it.length) }
            .map { TextEntity(offset = it.offset, length = it.length, type = TextEntityTypeMentionName(userId = it.userId)) }
        return (detected + named + formats.toTdl(text)).sortedBy { it.offset }.toTypedArray()
    }

    override fun autoDeleteTime(chatId: Long): Flow<Int> =
        // Odběr stojí dřív než první čtení, aby se změna mezi nimi neztratila; čte se z chatu (lokálně).
        holder.changes { it is UpdateChatMessageAutoDeleteTime && it.chatId == chatId }
            .mapNotNull { client.getChat(chatId = chatId).toResult().getOrNull()?.messageAutoDeleteTime }
            .distinctUntilChanged()

    override fun messageSender(chatId: Long): Flow<Long?> =
        // Odběr stojí dřív než první čtení, aby se změna mezi nimi neztratila; čte se z chatu (lokálně).
        holder.changes { it is UpdateChatMessageSender && it.chatId == chatId }
            .transform { client.getChat(chatId = chatId).toResult().getOrNull()?.let { chat -> emit(chat.messageSenderId?.plainId()) } }
            .distinctUntilChanged()

    override suspend fun availableMessageSenders(chatId: Long): Result<List<MessageSenderOption>> = runCatching {
        val senders = client.getChatAvailableMessageSenders(chatId = chatId).toResult().getOrThrow().senders.filterNotNull()
        // Na Premium se ptá, jen když je co zamknout — `getMe` je lokální, předplatné se ale mění.
        val isPremium = senders.none { it.needsPremium } || client.getMe().toResult().getOrNull()?.isPremium == true
        senders.mapNotNull { option ->
            val locked = option.needsPremium && !isPremium
            when (val sender = option.sender) {
                is MessageSenderUser -> {
                    val user = client.getUser(userId = sender.userId).toResult().getOrNull() ?: return@mapNotNull null
                    MessageSenderOption(
                        id = sender.userId,
                        title = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" "),
                        avatarFileId = user.profilePhoto?.small?.id,
                        kind = ChatKind.Private,
                        locked = locked,
                    )
                }
                is MessageSenderChat -> {
                    val chat = client.getChat(chatId = sender.chatId).toResult().getOrNull() ?: return@mapNotNull null
                    MessageSenderOption(
                        id = sender.chatId,
                        title = chat.title,
                        avatarFileId = chat.photo?.small?.id,
                        kind = chat.type.chatKind(),
                        locked = locked,
                        isChat = sender.chatId == chatId,
                    )
                }
            }
        }
    }

    override suspend fun setMessageSender(chatId: Long, senderId: Long): Result<Unit> =
        client.setChatMessageSender(chatId = chatId, messageSenderId = senderId.toMessageSender()).toResult().map { }

    override fun hasScheduledMessages(chatId: Long): Flow<Boolean> =
        // Naplánované zprávy patří celé skupině; v tématu by se míchaly cizí (jako ve vlákně).
        // Odběr stojí dřív než první čtení, aby se změna mezi nimi neztratila; čte se z chatu (lokálně).
        if (forumTopicId != null) flowOf(false) else holder.changes { it is UpdateChatHasScheduledMessages && it.chatId == chatId }
            .mapNotNull { client.getChat(chatId = chatId).toResult().getOrNull()?.hasScheduledMessages }
            .distinctUntilChanged()

    override suspend fun scheduledMessages(chatId: Long): Result<List<ChatMessage>> {
        val isGroup = isGroup(chatId)
        return client.getChatScheduledMessages(chatId = chatId)
            .toResult()
            .map { messages ->
                messages.messages.filterNotNull()
                    .map { it.toChatMessage(isGroup) }
                    // „Až bude online" nemá čas, patří na začátek — odejde nejdřív, jak to jde.
                    .sortedBy { (it.schedule as? MessageSchedule.At)?.epochSeconds ?: 0L }
            }
    }

    override suspend fun reschedule(chatId: Long, messageId: Long, schedule: MessageSchedule?): Result<Unit> =
        client.editMessageSchedulingState(
            chatId = chatId,
            messageId = messageId,
            schedulingState = schedule?.toTdl(),
        ).toResult().map { }

    override suspend fun linkPreview(text: String, url: String?): Result<TextLinkPreview> {
        val formatted = FormattedText(text = text, entities = detectEntities(text))
        val links = formatted.entities.mapNotNull { entity ->
            when (val type = entity.type) {
                is TextEntityTypeUrl -> text.substring(entity.offset, entity.offset + entity.length)
                is TextEntityTypeTextUrl -> type.url
                else -> null
            }
        }.distinct()
        if (links.isEmpty()) return Result.success(TextLinkPreview(links = emptyList(), preview = null))
        // Odkaz, který v textu už není, by dal náhled něčeho, co zpráva neobsahuje.
        val chosen = url?.takeIf { it in links }
        return client.getLinkPreview(
            text = formatted,
            linkPreviewOptions = chosen?.let { LinkPreviewOptions(url = it).toTdl() },
        )
            .toResult()
            .map { it.toDomain() }
            // 404 = „text nemá náhled" (stránka nic nevydala). To je odpověď, ne chyba.
            .recoverCatching { failure ->
                if (failure is TdlThrowable && failure.code == NOT_FOUND) null else throw failure
            }
            .map { TextLinkPreview(links = links, preview = it) }
    }

    override suspend fun saveDraft(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions?,
        quote: ReplyQuote?,
        formats: List<FormatSpan>,
    ): Result<Unit> = setDraft(chatId, topic, text, replyToMessageId, linkPreview, quote, formats)

    override suspend fun saveThreadDraft(
        chatId: Long,
        threadId: Long,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions?,
        quote: ReplyQuote?,
        formats: List<FormatSpan>,
    ): Result<Unit> = setDraft(
        chatId = chatId,
        topic = MessageTopicThread(messageThreadId = threadId),
        text = text,
        replyToMessageId = replyToMessageId,
        linkPreview = linkPreview,
        quote = quote,
        formats = formats,
    )

    private suspend fun setDraft(
        chatId: Long,
        topic: MessageTopic?,
        text: String,
        replyToMessageId: Long?,
        linkPreview: LinkPreviewOptions?,
        quote: ReplyQuote?,
        formats: List<FormatSpan>,
    ): Result<Unit> =
        client.setChatDraftMessage(
            chatId = chatId,
            topicId = topic,
            draftMessage = text.takeIf { it.isNotBlank() }?.let {
                DraftMessage(
                    replyTo = replyInput(chatId, replyToMessageId, quote),
                    date = Clock.System.now().epochSeconds.toInt(),
                    // Odkazy a zmínky se tu nedohledávají: koncept je rozepsaný text, označí se
                    // až při odeslání (viz `send`). Ruční formátování ale z textu poznat nejde,
                    // takže ho koncept nese — jinak by se po návratu do chatu ztratilo.
                    content = DraftMessageContentText(
                        text = FormattedText(text = it, entities = formats.toTdl(it).toTypedArray()),
                        linkPreviewOptions = linkPreview?.toTdl(),
                    ),
                    effectId = 0L,
                    suggestedPostInfo = null,
                )
            },
        )
            .toResult()
            .map { }

    override suspend fun chatInfo(chatId: Long): Result<ChatInfo> =
        client.getChat(chatId)
            .toResult()
            .map { chat ->
                val forumTopic = forumTopic(chat.id)
                val savedTopic = savedTopic()
                val directTopic = directTopic(chat.id)
                val read = client.conversationReadState(chat, forumTopic, directTopic)
                val access = chatAccess(chat, forumTopic)
                val restriction = client.restrictionInfoOf(chat)
                val supergroup = (chat.type as? ChatTypeSupergroup)
                    ?.let { client.getSupergroup(supergroupId = it.supergroupId).toResult().getOrNull() }
                // V tématu koncept tématu; koncept skupiny do něj nepatří.
                val draft = when {
                    forumTopicId != null -> forumTopic?.draftMessage
                    directTopicId != null -> directTopic?.draftMessage
                    else -> chat.draftMessage
                }?.toSavedDraft()
                val calls = callTarget(chat)
                ChatInfo(
                    id = chat.id,
                    title = chat.title,
                    avatarFileId = chat.photo?.small?.id,
                    lastReadOutboxMessageId = chat.lastReadOutboxMessageId,
                    lastReadInboxMessageId = read.lastReadInboxMessageId,
                    unreadCount = read.unreadCount,
                    isGroup = chat.type is ChatTypeBasicGroup || chat.type is ChatTypeSupergroup,
                    isChannel = (chat.type as? ChatTypeSupergroup)?.isChannel == true,
                    // Uložené zprávy jsou soukromý chat s vlastním účtem. `getMe` je lokální,
                    // po přihlášení ho TDLib zná bez dotazu na server.
                    isSavedMessages = (chat.type as? ChatTypePrivate)?.userId
                        ?.let { it == client.getMe().toResult().getOrNull()?.id } == true,
                    isReplies = (client.getOption(name = REPLIES_BOT_CHAT_OPTION).toResult().getOrNull() as? OptionValueInteger)
                        ?.value == chat.id,
                    draftText = draft?.text,
                    draftFormats = draft?.formats.orEmpty(),
                    canJoin = access.canJoin,
                    upgradedToChatId = upgradedTo(chat),
                    // Do tématu uloženého z jiného chatu TDLib odeslat nedovolí; Moje poznámky
                    // jsou Uložené zprávy bez tématu, tam se píše jako dřív.
                    writeAccess = if (savedTopicId != null && savedTopic?.kind != SavedTopicKind.MyNotes) {
                        WriteAccess.SavedTopic
                    } else {
                        access.writeAccess
                    },
                    content = access.content,
                    draftReplyToMessageId = draft?.replyToMessageId,
                    draftReplyQuote = draft?.quote,
                    draftReplyFromChatId = draft?.replyFromChatId,
                    draftLinkPreview = draft?.linkPreview,
                    verification = client.verificationOf(chat),
                    isSecret = chat.type is ChatTypeSecret,
                    // Téma Uložených zpráv a vlákno přímých zpráv: celé i po dnech, jen u sebe —
                    // „i ostatním" tam nedává smysl (Uložené) nebo ho TDLib nemá (vlákno).
                    clearHistory = if (savedTopicId != null || directTopicId != null) {
                        ClearHistoryRights(forAll = false, byDate = true)
                    } else {
                        chat.clearHistoryRights()
                    },
                    defaultSilent = chat.defaultDisableNotification,
                    avatarColorId = (chat.type as? ChatTypeSecret)?.userId ?: chat.id,
                    emojiStatus = chat.emojiStatus.statusEmojiId(),
                    restriction = restriction?.reasonText,
                    sensitive = client.hidesSensitive(restriction),
                    protectsContent = chat.hasProtectedContent,
                    topic = forumTopic?.info?.let {
                        TopicHeader(
                            id = it.forumTopicId,
                            name = it.name,
                            icon = it.icon.toDomain(),
                            isGeneral = it.isGeneral,
                            isClosed = it.isClosed,
                        )
                    },
                    savedTopic = savedTopic?.header,
                    callUserId = calls?.first,
                    isWithPerson = personUserId(chat) != null,
                    callSupportsVideo = calls?.second == true,
                    // Chat s botem s tématy jde z jednoho proudu přepnout na seznam témat taky.
                    isForum = supergroup?.isForum == true || client.chatBot(chat)?.hasTopics == true,
                    directTopic = directTopic?.let { topic -> directTopics?.topic(chat.id, topic.id)?.header },
                    directMessagesChatId = supergroup
                        ?.takeIf { it.isChannel && it.hasDirectMessagesGroup }
                        ?.let { client.getSupergroupFullInfo(supergroupId = it.id).toResult().getOrNull() }
                        ?.directMessagesChatId
                        ?.takeIf { it != 0L },
                    isDirectMessagesAdmin = supergroup?.isAdministeredDirectMessagesGroup == true,
                    isDirectMessages = supergroup?.isDirectMessagesGroup == true,
                )
            }

    /**
     * Komu z chatu zavolat a jestli i s videem: jen člověk v soukromém nebo tajném chatu, který
     * hovory přijímá. Nedostupné podrobnosti (bez sítě) hovor nezakazují — rozhodne server.
     */
    private suspend fun callTarget(chat: Chat): Pair<Long, Boolean>? {
        val userId = personUserId(chat) ?: return null
        val full = client.getUserFullInfo(userId = userId).toResult().getOrNull()
        if (full?.canBeCalled == false) return null
        return userId to (full?.supportsVideoCalls != false)
    }

    /** Protějšek soukromého nebo tajného chatu, když je to člověk (ne bot, ne vlastní účet); jinak `null`. */
    private suspend fun personUserId(chat: Chat): Long? {
        val userId = when (val type = chat.type) {
            is ChatTypePrivate -> type.userId
            is ChatTypeSecret -> type.userId
            else -> return null
        }
        if (userId == myId()) return null
        val user = client.getUser(userId = userId).toResult().getOrNull() ?: return null
        return userId.takeIf { user.type is UserTypeRegular }
    }

    /** Koncept, jak ho čte konverzace: chat, téma i vlákno komentářů ho nesou stejně. */
    private fun DraftMessage.toSavedDraft(): SavedDraft? {
        val text = toChatDraft()?.text ?: return null
        val reply = replyTo as? InputMessageReplyToMessage
        val external = replyTo as? InputMessageReplyToExternalMessage
        val content = content as? DraftMessageContentText
        return SavedDraft(
            text = text,
            formats = content?.text
                ?.let { draft -> draft.toBody().let { draftFormatsOf(it.text, it.entities) } }
                .orEmpty(),
            replyToMessageId = reply?.messageId ?: external?.messageId,
            quote = (reply?.quote ?: external?.quote)?.let { ReplyQuote(text = it.text.text, position = it.position) },
            replyFromChatId = external?.chatId,
            linkPreview = content?.linkPreviewOptions?.toDomain(),
        )
    }

    override suspend fun businessIntro(chatId: Long): Result<BusinessIntro?> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = (chat.type as? ChatTypePrivate)?.userId ?: return@runCatching null
        if (userId == myId()) return@runCatching null
        val page = client.getUserFullInfo(userId = userId).toResult().getOrNull()?.businessInfo?.startPage
            ?: return@runCatching null
        BusinessIntro(title = page.title, message = page.message, sticker = page.sticker?.toMedia())
            .takeIf { it.title.isNotBlank() || it.message.isNotBlank() || it.sticker != null }
    }

    override suspend fun startBot(chatId: Long, parameter: String): Result<ChatMessage> =
        // Soukromý chat s botem má id rovné id bota.
        client.sendBotStartMessage(botUserId = chatId, chatId = chatId, parameter = parameter)
            .toResult()
            .map { it.toChatMessage(isGroup = false) }

    override suspend fun botCommands(chatId: Long): Result<List<BotCommandItem>> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        // Bez `else`: nový druh chatu v novější TDLib má rozbít překlad, ne tiše přijít o příkazy.
        when (val type = chat.type) {
            is ChatTypePrivate -> client.getUserFullInfo(userId = type.userId).toResult().getOrNull()
                ?.botInfo?.commands?.filterNotNull().orEmpty()
                .map { BotCommandItem(it.command, it.description, botCommandText(it.command, null, inGroup = false)) }
            // Tajný chat příkazy bota nemá — s botem tajný chat založit nejde.
            is ChatTypeSecret -> emptyList()
            is ChatTypeBasicGroup -> groupCommands(
                client.getBasicGroupFullInfo(basicGroupId = type.basicGroupId).toResult().getOrNull()?.botCommands,
            )
            is ChatTypeSupergroup -> if (type.isChannel) {
                emptyList()
            } else {
                groupCommands(
                    client.getSupergroupFullInfo(supergroupId = type.supergroupId).toResult().getOrNull()?.botCommands,
                )
            }
        }
    }

    /**
     * Bot, kterému má zpráva jít jako mizející, nebo `null` (běžná zpráva). Jen ve skupině:
     * odpověď na mizející zprávu od bota jde zpátky jemu, příkaz s `isEphemeral` botovi, který
     * ho nabízí ([ephemeralCommandBot]). Plné údaje skupiny jsou po prvním dotazu lokální.
     */
    private suspend fun ephemeralReceiver(chatId: Long, text: String, replyToMessageId: Long?): Long? {
        if (replyToMessageId != null) {
            val replied = client.getMessage(chatId = chatId, messageId = replyToMessageId).toResult().getOrNull()
            if (replied != null && replied.receiverId != null && !replied.isOutgoing) {
                return (replied.senderId as? MessageSenderUser)?.userId
            }
        }
        if (!text.trimStart().startsWith("/")) return null
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return null
        val bots = when (val type = chat.type) {
            is ChatTypeBasicGroup ->
                client.getBasicGroupFullInfo(basicGroupId = type.basicGroupId).toResult().getOrNull()?.botCommands
            is ChatTypeSupergroup -> if (type.isChannel) null else
                client.getSupergroupFullInfo(supergroupId = type.supergroupId).toResult().getOrNull()?.botCommands
            else -> null
        } ?: return null
        val usernames = bots.associate { bot ->
            bot.botUserId to client.getUser(userId = bot.botUserId).toResult().getOrNull()?.usernames?.editableUsername
        }
        return ephemeralCommandBot(text, bots.toList(), usernames::get)
    }

    /** Příkazy všech botů ve skupině, každý s jménem svého bota (viz [botCommandText]). */
    private suspend fun groupCommands(bots: Array<BotCommands>?): List<BotCommandItem> =
        bots.orEmpty().flatMap { bot ->
            val username = client.getUser(userId = bot.botUserId).toResult().getOrNull()?.usernames?.editableUsername
            bot.commands.filterNotNull().map {
                BotCommandItem(it.command, it.description, botCommandText(it.command, username, inGroup = true))
            }
        }

    /**
     * Jestli se do chatu smí psát a jestli se k němu jde přidat.
     *
     * `getSupergroup` / `getBasicGroup` jsou lokální — TDLib skupinu zná, když zná chat. Když
     * postavení zjistit nejde, psaní se NEBLOKUJE: pole navíc skončí nanejvýš chybou po odeslání,
     * chybějící pole by uživatele od chatu odřízlo.
     */
    /**
     * Smí se protějšku soukromého chatu psát (`canSendMessageToUser`)? `null` = smí, nebo se to
     * nepodařilo zjistit — pak se psaní NEBLOKUJE, stejně jako u neznámého postavení ve skupině.
     * [onlyLocal]: jen z toho, co TDLib ví, bez dotazu na server (otevření chatu na síť nečeká,
     * serverovou odpověď donese [accessUpdates]).
     */
    private suspend fun messagingAccess(chat: Chat, onlyLocal: Boolean): WriteAccess? {
        val userId = (chat.type as? ChatTypePrivate)?.userId ?: return null
        val result = client.canSendMessageToUser(userId = userId, onlyLocal = onlyLocal).toResult()
            .onFailure { logger.w(it) { "Jestli jde psát uživateli $userId, se nepodařilo zjistit." } }
            .getOrNull()
        // Bez `else`: nový důvod v novější TDLib musí rozbít překlad, ne tiše skončit.
        return when (result) {
            null, is CanSendMessageToUserResultOk -> null
            is CanSendMessageToUserResultUserRestrictsNewChats -> WriteAccess.PremiumOnly
            is CanSendMessageToUserResultUserIsDeleted -> WriteAccess.DeletedAccount
            is CanSendMessageToUserResultUserHasPaidMessages -> WriteAccess.PaidMessages
        }
    }

    private suspend fun chatAccess(chat: Chat, forumTopic: TdlForumTopic? = null, onlyLocal: Boolean = true): ChatAccess {
        val status = client.ownMemberStatus(chat)
        val supergroup = chat.type as? ChatTypeSupergroup
        // Diskusní skupina kanálu smí dovolit psaní i bez vstupu (`joinToSendMessages`). Dotaz je
        // lokální a ptá se jen ten, kdo členem není.
        val nonMembersCanSend = supergroup != null && !supergroup.isChannel &&
            status == OwnMemberStatus.Left &&
            client.getSupergroup(supergroupId = supergroup.supergroupId).toResult().getOrNull()
                ?.joinToSendMessages == false
        val chatWrite = writeAccess(
            isChannel = supergroup?.isChannel == true,
            status = status,
            membersCanSend = chat.permissions.canSendBasicMessages,
            nonMembersCanSend = nonMembersCanSend,
        )
        // Tajný chat: psát jde jen v dohodnutém stavu. Dotaz je lokální, stav drží TDLib.
        val secret = (chat.type as? ChatTypeSecret)?.let { type ->
            when (client.getSecretChat(secretChatId = type.secretChatId).toResult().getOrNull()?.state) {
                is SecretChatStatePending -> WriteAccess.SecretPending
                is SecretChatStateClosed -> WriteAccess.SecretClosed
                else -> null
            }
        }
        return ChatAccess(
            // Kdo smí psát bez vstupu, dostane pole, ne „Přidat se" — jako u oficiálních klientů.
            canJoin = supergroup != null && status == OwnMemberStatus.Left && !nonMembersCanSend,
            writeAccess = secret ?: messagingAccess(chat, onlyLocal)
                ?: topicWriteAccess(chatWrite, status, topicClosed = forumTopic?.info?.isClosed == true),
            content = contentAccess(status = status, groupDefaults = chat.permissions.toContentAccess()).let {
                // Právo skupiny nestačí: do soukromého chatu s člověkem anketa nejde vůbec,
                // seznam úkolů zase ne do kanálu. V tématu ani jedno: zakládá je obrazovka,
                // která o tématu neví.
                val kind = pollChatKind(chat)
                it.copy(
                    polls = it.polls && forumTopicId == null && pollsAllowedIn(kind),
                    checklists = it.checklists && forumTopicId == null && checklistsAllowedIn(kind),
                )
            },
        )
    }

    /** Nová skupina převedené základní skupiny ([ChatInfo.upgradedToChatId]); lokální dotaz. */
    private suspend fun upgradedTo(chat: Chat): Long? {
        val basic = chat.type as? ChatTypeBasicGroup ?: return null
        return client.getBasicGroup(basicGroupId = basic.basicGroupId).toResult().getOrNull()
            ?.upgradedToSupergroupId?.takeIf { it != 0L }?.let(::supergroupChatId)
    }

    /** Druh chatu pro [pollsAllowedIn]. Bot a Uložené zprávy se zjišťují lokálně. */
    private suspend fun pollChatKind(chat: Chat): PollChatKind = when (val type = chat.type) {
        is ChatTypeBasicGroup -> PollChatKind.Group
        is ChatTypeSupergroup -> if (type.isChannel) PollChatKind.Channel else PollChatKind.Group
        is ChatTypeSecret -> PollChatKind.Secret
        is ChatTypePrivate -> when {
            type.userId == client.getMe().toResult().getOrNull()?.id -> PollChatKind.SavedMessages
            client.getUser(userId = type.userId).toResult().getOrNull()?.type is UserTypeBot -> PollChatKind.Bot
            else -> PollChatKind.Private
        }
    }

    override fun accessUpdates(chatId: Long): Flow<ChatAccess> = flow {
        val type = client.getChat(chatId).toResult().getOrNull()?.type ?: return@flow
        // Soukromý chat: jestli protějšek zprávy přijímá, ví napoprvé jen server (otevření
        // chatu se ptalo jen lokálně). Pak se čte znovu, když se změní uživatel — jeho soukromí
        // nese `User.restrictsNewChats` a placené zprávy `UserFullInfo`.
        (type as? ChatTypePrivate)?.let { private ->
            emitAll(
                holder.changes {
                    (it is UpdateUser && it.user.id == private.userId) || (it is UpdateUserFullInfo && it.userId == private.userId)
                }
                    // Napoprvé se server zeptá, další čtení stačí lokální — update už stav donesl.
                    .withIndex()
                    .mapNotNull { (index, _) ->
                        client.getChat(chatId).toResult().getOrNull()?.let { chatAccess(it, onlyLocal = index > 0) }
                    }
                    .distinctUntilChanged(),
            )
            return@flow
        }
        val supergroupId = (type as? ChatTypeSupergroup)?.supergroupId
        val basicGroupId = (type as? ChatTypeBasicGroup)?.basicGroupId
        val secretChatId = (type as? ChatTypeSecret)?.secretChatId
        if (supergroupId == null && basicGroupId == null && secretChatId == null) return@flow
        emitAll(
            holder.changes {
                // Tajný chat: protějšek se připojil, nebo chat ukončil.
                (it is UpdateSecretChat && it.secretChat.id == secretChatId) ||
                    (it is UpdateChatPermissions && it.chatId == chatId) ||
                    (it is UpdateSupergroup && it.supergroup.id == supergroupId) ||
                    (it is UpdateBasicGroup && it.basicGroup.id == basicGroupId) ||
                    // Uzavření a otevření tématu.
                    (it is UpdateForumTopicInfo && it.info.chatId == chatId && it.info.forumTopicId == forumTopicId)
            }
                // Update skupiny chodí i kvůli počtu členů; čte se znovu a pustí dál jen změna.
                .mapNotNull { client.getChat(chatId).toResult().getOrNull()?.let { chatAccess(it, forumTopic(chatId)) } }
                .distinctUntilChanged(),
        )
    }
    /*
     * Pomalý režim. Kolik zbývá, ví TDLib (`SupergroupFullInfo.slowModeDelayExpiresIn`, sekundy
     * od chvíle dotazu) — a po odeslání ho ohlásí sám: `UpdateSupergroupFullInfo` nechodí jen
     * tehdy, když se mění nenulová hodnota na jinou nenulovou, takže přechod z nuly po odeslání
     * přijde. Na konec čekání update spoléhat nesmí; ten si odpočítá obrazovka z vráceného času.
     */
    override fun slowModeUpdates(chatId: Long): Flow<Long?> = flow {
        val supergroup = client.getChat(chatId).toResult().getOrNull()?.type as? ChatTypeSupergroup ?: return@flow
        // Kanál pomalý režim nemá; píše do něj jen správa.
        if (supergroup.isChannel) return@flow
        val id = supergroup.supergroupId
        client.getSupergroupFullInfo(supergroupId = id).toResult().getOrNull()?.let { emit(slowModeUntil(it.slowModeDelayExpiresIn)) }
        emitAll(
            holder.updates { supergroupFullInfoUpdates }
                .filter { it.supergroupId == id }
                .map { slowModeUntil(it.supergroupFullInfo.slowModeDelayExpiresIn) },
        )
    }.distinctUntilChanged()

    /**
     * Dostupnost protějšku.
     *
     * Nejdřív se jednou přečte aktuální stav, teprve pak se navazují updaty: `updateUserStatus`
     * chodí jen na ZMĚNU, takže bez toho prvního čtení by hlavička zůstala prázdná, dokud se
     * protějšek neodpojí. V soukromém chatu je `chatId` shodné s `userId`.
     */
    override fun presenceUpdates(chatId: Long): Flow<Presence> = flow {
        // Tajný chat má vlastní id; protějšek je uživatel z typu chatu.
        val userId = (client.getChat(chatId).toResult().getOrNull()?.type as? ChatTypeSecret)?.userId ?: chatId
        val initial = client.getUser(userId).toResult().getOrNull()?.status
        if (initial != null) emit(initial.toPresence())

        holder.updates { userStatusUpdates }
            .filter { it.userId == userId }
            .collect { emit(it.status.toPresence()) }
    }

    override suspend fun joinChat(chatId: Long): Result<JoinResult> =
        client.joinChat(chatId = chatId).toResult().map { it.toJoinResult() }

    override fun protectedContentUpdates(chatId: Long): Flow<Boolean> =
        holder.updates { chatHasProtectedContentUpdates }.filter { it.chatId == chatId }.map { it.hasProtectedContent }

    override suspend fun sponsoredMessages(chatId: Long): Result<List<SponsoredMessage>> {
        if (forumTopicId != null) return Result.success(emptyList())
        return client.getChatSponsoredMessages(chatId = chatId)
            .toResult()
            .map { sponsored ->
                val messages = sponsored.messages.filterNotNull()
                // TDLib je vrací jen kanálům a chatům s botem; soukromý chat je tedy bot. Ptá se
                // jen, když nějaká reklama přišla — dotaz na chat je lokální.
                val inBotChat = messages.isNotEmpty() &&
                    client.getChat(chatId = chatId).toResult().getOrNull()?.type is ChatTypePrivate
                messages.map { message ->
                    SponsoredMessage(
                        messageId = message.messageId,
                        title = message.title,
                        // Obsah je MessageContent jako u běžné zprávy: text, nebo médium s popiskem.
                        body = message.content.quotableText()?.toBody() ?: MessageBody.Empty,
                        media = message.content.sponsoredMedia(),
                        buttonText = message.buttonText,
                        url = message.sponsor.url,
                        isRecommended = message.isRecommended,
                        additionalInfo = message.additionalInfo.takeIf { it.isNotBlank() },
                        canBeReported = message.canBeReported,
                        photo = message.sponsor.photo?.toMedia(),
                        accentColorId = message.accentColorId,
                        inBotChat = inBotChat,
                        sponsorInfo = message.sponsor.info.takeIf { it.isNotBlank() },
                    )
                }
            }
    }

    override fun pendingMessages(chatId: Long): Flow<PendingBotMessage> =
        holder.updates { pendingMessageUpdates }
            // V tématu jen jeho odpovědi; mimo téma všechny — chat s botem bez témat má 0.
            .filter { it.chatId == chatId && (forumTopicId == null || it.forumTopicId == forumTopicId) }
            .map { update ->
                val body = update.content.pendingBody()
                PendingBotMessage(
                    draftId = update.draftId,
                    forumTopicId = update.forumTopicId,
                    text = body.text,
                    entities = body.entities,
                    canStop = update.canStop,
                    keepOnStop = update.keepOnStop,
                )
            }

    override fun stoppedPendingMessages(chatId: Long): Flow<Long> =
        holder.updates { stopMessageDraftUpdates }
            .filter { it.chatId == chatId && (forumTopicId == null || it.forumTopicId == forumTopicId) }
            .map { it.draftId }

    override suspend fun stopPendingMessage(chatId: Long, draftId: Long): Result<Unit> =
        client.stopPendingMessage(
            chatId = chatId,
            // Rozepsaná odpověď žije ve vlákně tématu; přímé zprávy kanálu ani Uložené zprávy
            // boti nemají.
            topicId = forumTopicId?.let { MessageTopicForum(forumTopicId = it) },
            draftId = draftId,
        )
            .toResult()
            .map { }

    override suspend fun pendingMessagePeriodSeconds(): Int =
        (client.getOption(name = PENDING_MESSAGE_PERIOD_OPTION).toResult().getOrNull() as? OptionValueInteger)
            ?.value?.toInt()?.takeIf { it > 0 }
            ?: DEFAULT_PENDING_MESSAGE_PERIOD_SECONDS

    override suspend fun sendKeyboardText(chatId: Long, text: String, replyToMessageId: Long?): Result<ChatMessage> {
        val replyTo = replyInput(chatId, replyToMessageId, quote = null)
        val content = InputMessageText(
            // Text tlačítka je příkaz pro bota, ne zpráva s odkazy — entity se nedohledávají.
            text = FormattedText(text = text, entities = emptyArray()),
            linkPreviewOptions = null,
            // Rozepsaný koncept zůstává: ťuknutí na tlačítko není odeslání pole.
            clearDraft = false,
        )
        // Příkaz ze seznamu příkazů jde tudy, ne přes [send] — i on může být mizející.
        sendEphemeralText(chatId, text, replyToMessageId, replyTo, content)?.let { return it }
        return client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyTo,
            options = null,
            replyMarkup = null,
            inputMessageContent = content,
        )
            .toResult()
            .map { it.toChatMessage(isGroup(chatId)) }
    }

    /**
     * Mizející příkaz bota a odpověď na mizející zprávu bota smí jít JEN mizející cestou — běžná
     * zpráva by příkaz ukázala celé skupině a odpověď TDLib odmítne. `null` = běžná zpráva.
     */
    private suspend fun sendEphemeralText(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        replyTo: InputMessageReplyTo?,
        content: InputMessageText,
    ): Result<ChatMessage>? {
        val botUserId = ephemeralReceiver(chatId, text, replyToMessageId) ?: return null
        return client.sendEphemeralMessage(
            chatId = chatId,
            topicId = topic,
            receiverUserId = botUserId,
            callbackQueryId = 0,
            replaceCallbackQueryMessage = false,
            replyTo = replyTo,
            protectContent = false,
            sendingId = 0,
            onlyPreview = false,
            replyMarkup = null,
            /*
             * Koncept se maže až po odeslání, ne přes `clearDraft`: mizející cesta ho smaže jen
             * v TDLib, na serveru zůstane a po restartu (i na jiném zařízení) se vrátí do pole.
             * Smazat ho potom ručně nejde — TDLib ho už nemá, změnu nevidí a server se nic
             * nedozví. S `clearDraft = false` koncept v TDLib ještě je a smazání dojde i na server.
             */
            inputMessageContent = InputMessageText(text = content.text, linkPreviewOptions = content.linkPreviewOptions, clearDraft = false),
        )
            .toResult()
            .onSuccess {
                if (content.clearDraft) client.setChatDraftMessage(chatId = chatId, topicId = topic, draftMessage = null)
            }
            .map { it.toChatMessage(isGroup(chatId)) }
    }

    override suspend fun shareOwnPhone(chatId: Long, replyToMessageId: Long?): Result<ChatMessage> = runCatching {
        val me = client.getMe().toResult().getOrThrow()
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote = null),
            options = null,
            replyMarkup = null,
            inputMessageContent = InputMessageContact(
                contact = Contact(
                    // TDLib posílá číslo bez „+"; tak se i vrací.
                    phoneNumber = me.phoneNumber,
                    firstName = me.firstName,
                    lastName = me.lastName,
                    vcard = "",
                    userId = me.id,
                ),
            ),
        ).toResult().getOrThrow().toChatMessage(isGroup(chatId))
    }

    override suspend fun sendPoll(
        chatId: Long,
        poll: PollDraft,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<ChatMessage> = runCatching {
        val isChannel = (client.getChat(chatId).toResult().getOrNull()?.type as? ChatTypeSupergroup)?.isChannel == true
        val correct = poll.correctAnswers
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessagePoll(
                question = FormattedText(text = poll.question, entities = emptyArray()),
                options = poll.answers
                    .mapIndexed { index, answer ->
                        InputPollOption(
                            text = FormattedText(text = answer, entities = emptyArray()),
                            media = poll.answerMedia.getOrNull(index)?.toPollMedia(),
                        )
                    }
                    .toTypedArray(),
                // Popis je jako popisek přílohy: odkazy a zmínky se dohledají, jinak by odešly
                // jako mrtvý text.
                description = poll.description.takeIf { it.isNotBlank() }
                    ?.let { FormattedText(text = it, entities = detectEntities(it)) },
                media = poll.media?.toPollMedia(),
                // Neanonymní anketu server do kanálu nepustí.
                isAnonymous = poll.anonymous || isChannel,
                allowsMultipleAnswers = poll.multipleAnswers,
                // Změnit hlas jde u ankety, u kvízu ne — odpověď na kvíz je odpověď, ne názor.
                allowsRevoting = correct == null,
                // Omezení hlasujících jsou „for channel chats only"; jinde by je server odmítl.
                membersOnly = poll.membersOnly && isChannel,
                countryCodes = if (isChannel) poll.countryCodes.toTypedArray() else emptyArray(),
                shuffleOptions = poll.shuffle,
                hideResultsUntilCloses = poll.hideResultsUntilClose && (poll.openPeriodSeconds > 0 || poll.closeDate > 0),
                type = if (correct == null) {
                    // Přidávat odpovědi jde jen do neanonymní ankety mimo kanál („not supported in
                    // channel chats and for anonymous polls").
                    InputPollTypeRegular(allowAddingOptions = poll.allowAddingOptions && !poll.anonymous && !isChannel)
                } else {
                    InputPollTypeQuiz(
                        // TDLib chce rostoucí seznam.
                        correctOptionIds = correct.sorted().toIntArray(),
                        explanation = FormattedText(text = poll.explanation, entities = emptyArray()),
                        explanationMedia = poll.explanationMedia?.toPollMedia(),
                    )
                },
                // Doba a čas uzavření jsou dvě podoby téže volby; přednost má výslovný čas.
                openPeriod = if (poll.closeDate > 0) 0 else poll.openPeriodSeconds,
                closeDate = poll.closeDate.toInt(),
                isClosed = false,
            ),
        ).toResult().getOrThrow().toChatMessage(isGroup(chatId))
    }

    override suspend fun deleteGift(receivedGiftId: String): Result<Unit> =
        client.deleteGift(businessConnectionId = "", receivedGiftId = receivedGiftId).toResult().map { }
            .onFailure { logger.w(it) { "Dárek $receivedGiftId se nepodařilo smazat." } }

    override suspend fun sendChecklist(
        chatId: Long,
        checklist: ChecklistDraft,
        replyToMessageId: Long?,
        quote: ReplyQuote?,
        options: SendOptions,
    ): Result<ChatMessage> = runCatching {
        client.sendMessage(
            chatId = chatId,
            topicId = topic,
            replyTo = replyInput(chatId, replyToMessageId, quote),
            options = options.toTdl(),
            replyMarkup = null,
            inputMessageContent = InputMessageChecklist(checklist = checklist.toInput()),
        ).toResult().getOrThrow().toChatMessage(isGroup(chatId))
    }

    override suspend fun pollVoters(
        chatId: Long,
        messageId: Long,
        answerIndex: Int,
        offset: Int,
    ): Result<PollVotersPage> = runCatching {
        val page = client.getPollVoters(
            chatId = chatId,
            messageId = messageId,
            optionId = answerIndex,
            offset = offset,
            limit = POLL_VOTERS_PAGE,
        ).toResult().getOrThrow()
        PollVotersPage(
            // Odesílatel, kterého TDLib nezná, ze seznamu vypadne — prázdný řádek by nic neřekl.
            voters = page.voters.filterNotNull().mapNotNull { resolveSender(it.voterId.plainId()) },
            total = page.totalCount,
        )
    }

    /** `when` bez `else`: nový druh odpovědi v novější TDLib má rozbít překlad. */
    override suspend fun loginUrlInfo(chatId: Long, messageId: Long, buttonId: Long): Result<LoginUrlPrompt> = runCatching {
        when (val info = client.getLoginUrlInfo(chatId = chatId, messageId = messageId, buttonId = buttonId).toResult().getOrThrow()) {
            is LoginUrlInfoOpen -> LoginUrlPrompt.Open(url = info.url, skipConfirmation = info.skipConfirmation)
            is LoginUrlInfoRequestConfirmation -> LoginUrlPrompt.Confirm(
                url = info.url,
                domain = info.domain,
                botName = client.getUser(userId = info.botUserId).toResult().getOrNull()
                    ?.let { user ->
                        user.usernames?.publicName()?.let { "@$it" }
                            ?: listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ")
                    }
                    .orEmpty(),
                requestWriteAccess = info.requestWriteAccess,
            )
        }
    }.onFailure { logger.w(it) { "Přihlášení z tlačítka ve zprávě $messageId nejde zjistit." } }

    override suspend fun sender(senderId: Long): Result<SenderInfo> =
        resolveSender(senderId)?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("Odesílatel $senderId není známý"))

    override suspend fun giveawayStatus(chatId: Long, messageId: Long): Result<GiveawayStatus> =
        client.getGiveawayInfo(chatId = chatId, messageId = messageId).toResult().map { it.toStatus() }

    override suspend fun summarizeMessage(chatId: Long, messageId: Long, languageCode: String?): Result<MessageBody> =
        client.summarizeMessage(
            chatId = chatId,
            messageId = messageId,
            translateToLanguageCode = languageCode.orEmpty(),
            // Prázdný = výchozí tón; volbu tónu aplikace nenabízí, stejně jako u překladu.
            tone = "",
        )
            .toResult()
            .map { it.toBody() }

    override suspend fun translateMessage(chatId: Long, messageId: Long, languageCode: String): Result<MessageBody> =
        client.translateMessageText(
            chatId = chatId,
            messageId = messageId,
            toLanguageCode = languageCode,
            // Prázdný = výchozí tón překladu; volbu tónu aplikace nenabízí.
            tone = "",
        )
            .toResult()
            .map { it.toBody() }

    override suspend fun mentionCandidates(chatId: Long, query: String): Result<List<MentionCandidate>> {
        val me = myId()
        return client.searchChatMembers(
            chatId = chatId,
            query = query,
            limit = MENTION_LIMIT,
            // Jen ti, které jde v chatu zmínit; bez tématu (fóra zatím nejsou).
            filter = ChatMembersFilterMention(topicId = topic),
        )
            .toResult()
            .map { found ->
                found.members.filterNotNull()
                    .mapNotNull { (it.memberId as? MessageSenderUser)?.userId }
                    .distinct()
                    .filter { it != me }
                    .mapNotNull { userId -> mentionCandidate(userId) }
            }
    }

    override suspend fun recentInlineBots(): Result<List<MentionCandidate>> =
        client.getRecentInlineBots()
            .toResult()
            .map { users -> users.userIds.toList().mapNotNull { userId -> mentionCandidate(userId) }.filter { it.username != null } }

    override suspend fun recentHashtags(prefix: String): Result<List<String>> =
        client.searchHashtags(prefix = prefix, limit = HASHTAG_LIMIT)
            .toResult()
            // Bez `#` jako prefix, a pro jistotu i ve výsledku — vkládá se s ním obrazovka.
            .map { found -> found.hashtags.map { it.removePrefix("#") }.filter { it.isNotEmpty() }.distinct() }

    override suspend fun removeRecentHashtag(hashtag: String): Result<Unit> =
        client.removeRecentHashtag(hashtag = hashtag.removePrefix("#")).toResult().map { }

    /** Uživatel jako kandidát zmínky; smazaný účet (bez jména) `null`. */
    private suspend fun mentionCandidate(userId: Long): MentionCandidate? {
        val user = client.getUser(userId = userId).toResult().getOrNull() ?: return null
        val name = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ")
        // Smazaný účet jméno nemá a zmínit ho nemá smysl.
        if (name.isBlank()) return null
        return MentionCandidate(
            userId = userId,
            name = name,
            firstName = user.firstName.ifBlank { name },
            username = user.usernames?.publicName(),
            avatarFileId = user.profilePhoto?.small?.id,
        )
    }

    override suspend fun searchMembers(chatId: Long, query: String): Result<List<SenderInfo>> =
        client.searchChatMembers(chatId = chatId, query = query, limit = MEMBER_SEARCH_LIMIT, filter = null)
            .toResult()
            .map { found ->
                found.members.filterNotNull()
                    .mapNotNull { (it.memberId as? MessageSenderUser)?.userId }
                    .distinct()
                    .mapNotNull { resolveSender(it) }
            }

}

/** Kolik emoji nabídnout na řádek ve výběru reakcí. */
/**
 * Jak dlouho se smí ukazovat rozepsaná odpověď bota, když TDLib volbu nevydá. Hodnotu dává
 * server; tohle je jen pojistka, ať rozepsaný text nevisí napořád.
 */
private const val DEFAULT_PENDING_MESSAGE_PERIOD_SECONDS = 30

private const val PENDING_MESSAGE_PERIOD_OPTION = "pending_text_message_period"

/** Živých poloh v chatu na jeden dotaz — jedna na člověka, takže sto stačí i velké skupině. */
private const val RECENT_LOCATIONS_LIMIT = 100

/** Kolik nedávno odeslaných souborů se nabídne (`searchOutgoingDocumentMessages` víc nevydá). */
private const val RECENT_FILES_LIMIT = 100

/** Výsledků hledání v chatu na stránku; další se dotahují, až k nim uživatel došipkuje. */
private const val IN_CHAT_SEARCH_PAGE = 50

/** Id chatu Odpovědi; TDLib ho drží v options. */
private const val REPLIES_BOT_CHAT_OPTION = "replies_bot_chat_id"

/** Strop shod v tajném chatu — TDLib víc než sto najednou nevydá a pokračování se nečte. */
private const val SECRET_SEARCH_LIMIT = 100

/** Kolik členů vrátí jedno hledání pro filtr podle odesílatele; víc se na obrazovku nevejde. */
private const val MEMBER_SEARCH_LIMIT = 50

/** Kolik členů napovídá zmínka. Víc se do panelu nad polem stejně nevejde, dotaz se zpřesní psaním. */
private const val MENTION_LIMIT = 20


/** Kolik hlasujících se načte naráz; víc TDLib nevydá (strop je 50). */
private const val POLL_VOTERS_PAGE = 50

/** `getLinkPreview` na text, ke kterému server náhled nemá. */
/** Kolik dříve použitých hashtagů se napoví; víc se nad polem stejně nevejde. */
private const val HASHTAG_LIMIT = 20

private const val NOT_FOUND = 404

/**
 * Cíl skoku na datum z poslední zprávy PŘED dnem ([before], `null` = žádná) a pár zpráv za ní
 * ([newer], v libovolném pořadí): nejstarší zpráva novější než [before]. `null`, když za ní nic
 * není — vybraný den je novější než poslední zpráva chatu.
 */
internal fun firstMessageAfter(before: Long?, newer: List<Long>): Long? =
    newer.filter { before == null || it > before }.minOrNull()

/** Kolik novějších zpráv se při skoku na datum chce a kolikrát se o ně TDLib požádá. */
private const val NEWER_WINDOW = 5
private const val NEWER_ATTEMPTS = 3

/** Id první zprávy na serveru (`ServerMessageId(1) << 20`) — od něj se čte historie od začátku. */
private const val FIRST_SERVER_MESSAGE_ID = 1L shl 20

/** Strop komentáře k odmítnutí (`declineSuggestedPost`). */
private const val DECLINE_COMMENT_MAX = 128
