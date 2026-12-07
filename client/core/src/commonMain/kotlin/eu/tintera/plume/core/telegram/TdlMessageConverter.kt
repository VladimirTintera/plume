package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.MessageSuggestBirthdate
import dev.g000sha256.tdl.dto.PhotoSize
import dev.g000sha256.tdl.dto.ChatPhoto
import dev.g000sha256.tdl.dto.MessageSuggestProfilePhoto
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.UnreadReaction
import dev.g000sha256.tdl.dto.MessageRichMessage
import dev.g000sha256.tdl.dto.RichMessage
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessagePoll
import dev.g000sha256.tdl.dto.MessageChecklist
import dev.g000sha256.tdl.dto.MessageContact
import dev.g000sha256.tdl.dto.MessageChatHasProtectedContentDisableRequested
import dev.g000sha256.tdl.dto.UserTypeRegular
import dev.g000sha256.tdl.dto.Usernames
import dev.g000sha256.tdl.dto.MessageWidget
import dev.g000sha256.tdl.dto.ReplyMarkupInlineKeyboard
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeSwitchInline
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageInteractionInfo
import dev.g000sha256.tdl.dto.MessageOrigin
import dev.g000sha256.tdl.dto.MessageOriginChannel
import dev.g000sha256.tdl.dto.MessageOriginChat
import dev.g000sha256.tdl.dto.MessageOriginHiddenUser
import dev.g000sha256.tdl.dto.MessageOriginUser
import dev.g000sha256.tdl.dto.MessageReplyTo
import dev.g000sha256.tdl.dto.MessageReplyToMessage
import dev.g000sha256.tdl.dto.MessageReplyToStory
import dev.g000sha256.tdl.dto.MessageTopicThread
import dev.g000sha256.tdl.dto.SuggestedPostPriceGram
import dev.g000sha256.tdl.dto.SuggestedPostPriceStar
import dev.g000sha256.tdl.dto.SuggestedPostStateDeclined
import dev.g000sha256.tdl.dto.SuggestedPostStateApproved
import dev.g000sha256.tdl.dto.SuggestedPostStatePending
import dev.g000sha256.tdl.dto.SuggestedPostInfo
import dev.g000sha256.tdl.dto.MessageSendingStateFailed
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.ReactionTypePaid
import dev.g000sha256.tdl.dto.Story
import dev.g000sha256.tdl.toResult
import kotlin.time.Clock
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil

/**
 * Převod zpráv z TDLib na [ChatMessage] pro [TdlConversationRepository]: obsah, citace z jiného
 * chatu nebo příběhu, přeposlání, reakce a počty, mizející obsah. Sám drží jen dočtené celé
 * články; odesílatele, vlastní id, boty, efekty a příběhy bere z [TdlMessageCaches], které
 * sdílí s repository.
 *
 * Instance patří jedné repository (i zúžené na téma), stejně jako dřív keše v ní.
 */
internal class TdlMessageConverter(
    private val holder: TelegramClientHolder,
    /** Keše per klient (odesílatelé, vlastní id, boti, efekty, příběhy), sdílené s repository. */
    private val caches: TdlMessageCaches,
) {
    private val client: TdlClient get() = holder.client

    /** Uživatel za sdíleným kontaktem: profilovka a jestli ho nabídnout k přidání do kontaktů. */
    private suspend fun sharedContactUser(content: MessageContent): SharedContactUser? {
        val userId = (content as? MessageContact)?.contact?.userId?.takeIf { it != 0L } ?: return null
        val user = client.getUser(userId = userId).toResult().getOrNull() ?: return null
        return SharedContactUser(
            photoFileId = user.profilePhoto?.small?.id,
            canBeAdded = !user.isContact && user.type is UserTypeRegular && userId != myId(),
        )
    }

    /**
     * Má u zpráv smysl jméno a tvář odesílatele? Jen ve skupině — kanál je pro TDLib taky
     * supergroup (`ChatInfo.isGroup`), jenže píše jediný autor, sám kanál, a jeho jméno nad
     * každým příspěvkem jen opakovalo hlavičku. **Přímé zprávy kanálu taky ne**: jsou to
     * supergroupy, ale baví se v nich dva — odběratel a kanál — jako v soukromém chatu.
     *
     * Volá se u každé stránky historie i nové zprávy, proto jen lokální `getChat`
     * a `getSupergroup`, ne celé [chatInfo].
     */
    internal suspend fun isGroup(chatId: Long): Boolean {
        val chat = client.getChat(chatId = chatId).toResult().getOrNull() ?: return false
        return when (val type = chat.type) {
            is ChatTypeBasicGroup -> true
            is ChatTypeSupergroup -> !type.isChannel &&
                client.getSupergroup(supergroupId = type.supergroupId).toResult().getOrNull()?.isDirectMessagesGroup != true
            else -> false
        }
    }

    /**
     * Zpráva pro konverzaci, i s mizejícím obsahem ([Ephemeral]).
     *
     * Obsah, který bot nahradil jen pro uživatele (`ephemeralContent`), se kreslí MÍSTO běžného
     * — tak to TDLib předepisuje. Samostatná funkce nad [toChatMessageContent], ne větev v ní:
     * ta je obří suspend funkce, kterou další větev se suspend voláním už jednou rozbila v ART
     * (viz [externalReply]).
     */
    private suspend fun Message.toChatMessage(isGroup: Boolean): ChatMessage {
        val overlay = ephemeralContent
        val message = (if (overlay != null) withEphemeralContent(overlay) else this).toChatMessageContent(isGroup).withEmojiCount()
        val receiver = receiverId?.plainId()
        if (overlay == null && receiver == null) return message
        return message.copy(ephemeral = ephemeralOf(receiver, replacesOriginal = overlay != null))
    }

    /**
     * Doplní [ChatMessage.emojiOnlyCount]. TDLib se ptá jen u textu, který emoji být může
     * ([mayBeOnlyEmoji]) — u běžné věty by dotaz za každou zprávu historie byl zbytečný.
     * Samostatná funkce, ne pole v [toChatMessageContent] (obří suspend funkce, viz [externalReply]).
     */
    private suspend fun ChatMessage.withEmojiCount(): ChatMessage {
        if (!mayBeOnlyEmoji(text, entities)) return this
        val ranges = client.getTextEmojiRanges(text = text).toResult().getOrNull()?.ranges ?: return this
        val count = emojiOnlyCount(text, ranges.map { it.offset to it.length })
        return if (count > 0) copy(emojiOnlyCount = count) else this
    }

    /** Komu mizející zpráva patří: `receiverName` jen u cizího příjemce (vlastní příkaz botovi). */
    private suspend fun ephemeralOf(receiver: Long?, replacesOriginal: Boolean): Ephemeral {
        val other = receiver?.takeIf { it != myId() }
        return Ephemeral(
            receiverName = other?.let { resolveSender(it)?.title.orEmpty() },
            replacesOriginal = replacesOriginal,
        )
    }

    private suspend fun Message.toChatMessageContent(isGroup: Boolean): ChatMessage {
        val senderId = senderId.plainId()
        val hideSensitive = client.hidesSensitive(this)
        // Text a jeho entity musí pocházet z jednoho rozhodnutí — rozsahy platí jen pro ten
        // řetězec, ze kterého vznikly.
        val body = captionBody(fullArticle = cachedFullArticle(), hideSensitive = hideSensitive)

        /*
         * V Uložených zprávách je odchozí VŠECHNO — je to chat sám se sebou, nikdo jiný do něj
         * psát nemůže.
         *
         * TDLib u přeposlané zprávy hlásí `isOutgoing = false` (napsal ji někdo jiný), takže se
         * kreslila jako příchozí: šedá bublina vlevo a bez odznaku doručení, zatímco vlastní
         * fotky v témž chatu stály vpravo. Ostatní klienti mají v Uložených zprávách všechno
         * na straně odesílatele a odkud zpráva pochází, říká značka „Přeposláno od …".
         */
        val outgoing = isOutgoing || chatId == myId()

        // Jméno a tvář mají smysl jen ve skupině a jen u cizích zpráv — jinde je to šum. Obojí
        // z jednoho dotazu (a z cache), ne ze dvou.
        val sender = if (isGroup && !outgoing) resolveSender(senderId) else null
        /*
         * Zpráva z importu (export z WhatsAppu) má za odesílatele zástupný účet „Imported Message"
         * se šedou tváří; kdo ji doopravdy napsal, nese jen `importInfo` jako holé jméno z exportu.
         */
        val importedFrom = importInfo?.senderName?.takeIf { sender != null && it.isNotBlank() }

        return ChatMessage(
            id = id,
            isOutgoing = outgoing,
            senderName = importedFrom ?: sender?.title,
            senderAvatarFileId = sender?.avatarFileId?.takeIf { importedFrom == null },
            senderVerification = sender?.verification?.takeIf { importedFrom == null },
            senderId = senderId,
            text = body.text,
            entities = body.entities,
            // Zpráva o členech se jmény („Pixel 5 opustil(a) skupinu"); bez jmen zůstane
            // bezejmenná věta z `serviceText`.
            // Totéž u úkolů v seznamu („Jana odškrtl(a) „Mléko"").
            description = namedMemberServiceText(myUserId = { myId() }) { resolveSender(it)?.title }
                ?: namedChecklistServiceText(
                    myUserId = { myId() },
                    nameOf = { resolveSender(it)?.title },
                    taskTexts = { checklistMessageId -> client.checklistTaskTexts(chatId, checklistMessageId) },
                )
                // A u ostatních oznámení, která někdo udělal („Jana změnil(a) název…").
                ?: namedActorServiceText(myUserId = { myId() }) { resolveSender(it)?.title }
                // A u sdílení s botem („Sdílel(a) jsi s botem „Výlet"").
                ?: content.namedSharedWithBotText { resolveSender(it)?.title }
                // A u připnutí („Jana připnul(a) „Sraz v 8"").
                ?: namedPinServiceText(
                    myUserId = { myId() },
                    nameOf = { resolveSender(it)?.title },
                    pinnedText = { pinnedId -> client.localMessageText(chatId, pinnedId) },
                )
                ?: body.description,
            media = messageMedia(
                hideSensitive = hideSensitive,
                // Uživatel sdíleného kontaktu: `getUser` je lokální, TDLib uživatele zná, když zná
                // zprávu, která ho sdílí. Samostatná funkce, ne výraz tady — viz [externalReply].
                contactUser = sharedContactUser(content),
                // Kanály soutěže a výherci z keše odesílatelů — ostatní zprávy na ni nesáhnou.
                senderName = { id -> resolveSender(id)?.title },
                story = caches::sharedStory,
            ),
            linkPreview = linkPreview(hideSensitive),
            article = body.article,
            linkPreviewOptions = (content as? MessageText)?.linkPreviewOptions?.toDomain(),
            reactions = interactionInfo.toReactions(),
            postStats = interactionInfo.toPostStats(),
            hasUnreadReactions = unreadReactions.isNotEmpty(),
            newReactions = unreadReactions.toNewReactions(),
            hasUnreadPollVotes = containsUnreadPollVotes,
            threadId = (topicId as? MessageTopicThread)?.messageThreadId,
            schedule = schedulingState?.toSchedule(),
            hasTimestampedMedia = hasTimestampedMedia,
            sendState = if (outgoing) sendingState.toSendState() else null,
            sendFailure = (sendingState as? MessageSendingStateFailed)?.toSendFailure(),
            // Odpověď mimo tenhle chat nese `externalReply` — v načtené historii citovaná zpráva
            // není, takže se na ni skákat nedá.
            replyToMessageId = (replyTo as? MessageReplyToMessage)
                ?.takeIf { it.chatId == chatId }
                ?.messageId,
            // Citace ČÁSTI zprávy. Automatickou citaci (`isManual == false`, server ji doplní
            // u odpovědi na zprávu z jiného chatu) nekreslíme jinak než celou zprávu.
            replyQuote = (replyTo as? MessageReplyToMessage)
                ?.takeIf { it.chatId == chatId }
                ?.quote
                ?.takeIf { it.isManual }
                ?.quoteText()
                ?.takeIf { it.isNotEmpty() },
            isService = content.serviceText(isChannelPost) != null,
            upgradeLink = content.upgradeLink(),
            serviceTargetMessageId = content.serviceTargetMessageId(),
            serviceOpen = content.serviceOpenTarget(),
            suggestedBirthdate = (content as? MessageSuggestBirthdate)?.takeIf { !outgoing }?.birthdate?.toDomain(),
            suggestedPhoto = (content as? MessageSuggestProfilePhoto)?.photo?.previewSize()
                ?.let { SuggestedPhoto(fileId = it.photo.id, canSet = !outgoing) },
            protectionDisableRequest = !outgoing && (content as? MessageChatHasProtectedContentDisableRequested)?.isExpired == false,
            timestamp = date,
            isEdited = editDate > 0,
            editDate = editDate,
            canBeSaved = canBeSaved,
            mediaAlbumId = mediaAlbumId,
            selfDestructType = selfDestructType?.toSelfDestructType(),
            // Zlomky vteřiny nahoru: „0 s" by u běžícího odpočtu znamenalo, že už vypršel.
            selfDestructIn = selfDestructIn.takeIf { it > 0.0 }?.let { ceil(it).toInt() },
            forwardOrigin = forwardInfo?.origin?.toForwardOrigin(),
            autoDeleteAt = autoDeleteIn.takeIf { it > 0.0 }
                ?.let { Clock.System.now().epochSeconds + ceil(it).toLong() },
            viaBot = viaBotUserId.takeIf { it != 0L }?.let { botUsername(it) },
            // Ve skupině patří podpis (anonymní správce) k JMÉNU jako štítek; mimo skupinu je to
            // podpis příspěvku kanálu. Soukromý chat podpis nenese.
            authorSignature = authorSignature.ifBlank { null }?.takeIf { !isGroup },
            senderTag = (senderTag.ifBlank { null } ?: authorSignature.ifBlank { null })
                ?.takeIf { sender != null },
            senderBoostCount = senderBoostCount.takeIf { sender != null } ?: 0,
            effect = effectId.takeIf { it != 0L }?.let { messageEffect(it) },
            summaryLanguage = summaryLanguageCode.ifBlank { null },
            suggestedPost = suggestedPostInfo?.toDomain(),
            factCheck = factCheck?.let { check ->
                val body = check.text.toBody()
                FactCheck(body.text, body.entities, check.countryCode.ifBlank { null })
                    .takeIf { it.text.isNotBlank() }
            },
            keyboard = (replyMarkup as? ReplyMarkupInlineKeyboard)?.let { markup ->
                // Inline dotaz jde na bota, „přes" kterého zpráva přišla, jinak na odesílatele.
                // Dohledává se, jen když klávesnice takové tlačítko má.
                val switchesInline = markup.rows.any { row -> row.any { it?.type is InlineKeyboardButtonTypeSwitchInline } }
                val inlineBot = if (!switchesInline) null else viaBotUserId.takeIf { it != 0L }
                    // `senderId` je tu už číslo odesílatele (`plainId`): kladné = uživatel.
                    ?: senderId.takeIf { it > 0 }
                markup.toBotKeyboard(inlineBot?.let { botUsername(it) })
            },
            poll = (content as? MessagePoll)?.let { poll ->
                poll.toChatPoll().let { chatPoll ->
                    chatPoll.copy(
                        recentVoters = poll.poll.recentVoterIds.take(MAX_RECENT_VOTERS)
                            .mapNotNull { resolveSender(it.plainId()) },
                        options = if (chatPoll.isClosed) chatPoll.options else chatPoll.options.map { answer ->
                            answer.copy(canDelete = pollOptionDeletable(chatId, id, answer.id))
                        },
                    )
                }
            },
            checklist = (content as? MessageChecklist)?.toChatChecklist()?.let { checklist ->
                checklist.copy(
                    tasks = checklist.tasks.map { task ->
                        if (task.doneById == 0L) task else task.copy(doneBy = resolveSender(task.doneById))
                    },
                )
            },
            widget = (content as? MessageWidget)?.toChatWidget(),
            externalReply = externalReply(replyTo, chatId),
        ).let { message -> restrictionText?.let(message::restricted) ?: message }
    }

    /**
     * Zástupná citace zprávy z jiného chatu, složená z toho, co TDLib pošle rovnou v odpovědi.
     *
     * Kdo psal, říká [MessageReplyToMessage.origin]; bez něj (server ho u zprávy ze stejného
     * účtu vynechá) aspoň název chatu. Text je automatický úryvek, který server k odpovědi
     * z jiného chatu doplní sám (`quote`, `isManual == false`), a bez něj popis obsahu —
     * „Fotka" je lepší než prázdná citace.
     */
    private suspend fun MessageReplyToMessage.toExternalReply(): ExternalReply {
        val origin = origin?.toForwardOrigin()
        val sourceChat = chatId.takeIf { it != 0L }
        val name = origin?.name ?: sourceChat?.let { resolveSender(it)?.title }
        val text = quote?.quoteText()?.takeIf { it.isNotBlank() }
        // Obsah z jiného chatu nese jen `origin`; příspěvek kanálu se pozná z něj.
        val description = if (text == null) {
            content?.previewTextOrNull(isOutgoing = false, isChannelPost = this.origin is MessageOriginChannel)
        } else {
            null
        }
        val quote = ChatMessage(
            id = messageId,
            isOutgoing = false,
            senderName = name,
            senderAvatarFileId = null,
            // Podle odesílatele se ve skupině barví jméno citace; bez původu je to chat.
            senderId = when (origin) {
                is ForwardOrigin.User -> origin.userId
                is ForwardOrigin.Chat -> origin.chatId
                is ForwardOrigin.Hidden, null -> sourceChat ?: 0L
            },
            text = text.orEmpty(),
            entities = emptyList(),
            description = description,
            media = content?.replyMedia(),
            linkPreview = null,
            reactions = emptyList(),
            sendState = null,
            replyToMessageId = null,
            isService = false,
            timestamp = originSendDate,
            isEdited = false,
        )
        val target = sourceChat?.let {
            ForwardOrigin.Chat(chatId = it, messageId = messageId.takeIf { id -> id != 0L }, name = name)
        }
        return ExternalReply(quote = quote, target = target)
    }

    /**
     * Citace z jiného místa: zpráva z jiného chatu, nebo příběh. Odpověď na zprávu v tomtéž
     * chatu se kreslí z načtené historie (`replyToMessageId`), sem nepatří.
     *
     * Samostatná funkce, ne `when` přímo v [toChatMessage]: ta je obří suspend funkce a další
     * větev se suspend voláním v ní rozhodila typy registrů — ART ji odmítl při ověření
     * (`VerifyError … copy-reference … type=Conflict`) a aplikace spadla hned při startu.
     */
    private suspend fun externalReply(replyTo: MessageReplyTo?, chatId: Long): ExternalReply? =
        when (replyTo) {
            is MessageReplyToMessage -> replyTo.takeIf { it.chatId != chatId }?.toExternalReply()
            is MessageReplyToStory -> replyTo.toExternalReply()
            null -> null
        }

    /**
     * Odpověď na příběh (`MessageReplyToStory`) jako citace: „Příběh" s náhledem a jménem
     * autora. Obsah dočte [sharedStory] (s keší), takže se v chatu plném odpovědí na tentýž
     * příběh ptá jednou. Kam ťuknutí vede, rozhoduje konverzace podle [MessageMedia.Story] —
     * ven do chatu autora ne: otevře se příběh sám.
     */
    private suspend fun MessageReplyToStory.toExternalReply(): ExternalReply {
        val story = story(storyPosterChatId, storyId)
        val quote = ChatMessage(
            id = 0,
            isOutgoing = false,
            senderName = story.posterName,
            senderAvatarFileId = null,
            senderId = storyPosterChatId,
            text = "",
            entities = emptyList(),
            media = story,
            linkPreview = null,
            reactions = emptyList(),
            sendState = null,
            replyToMessageId = null,
            isService = false,
            timestamp = story.postedAt,
            isEdited = false,
        )
        return ExternalReply(quote = quote, target = null)
    }

    /**
     * Smí uživatel odpověď smazat? `getPollOptionProperties` je offline dotaz, takže se ptá
     * u každé odpovědi otevřené ankety při převodu zprávy. Odpověď bez id (server ho ještě
     * nepřidělil) smazat nejde.
     */
    private suspend fun pollOptionDeletable(chatId: Long, messageId: Long, optionId: String): Boolean =
        optionId.isNotEmpty() &&
            client.getPollOptionProperties(chatId = chatId, messageId = messageId, pollOptionId = optionId)
                .toResult().getOrNull()?.canBeDeleted == true

    internal suspend fun fullArticle(chatId: Long, messageId: Long): Result<ChatMessage> {
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult()
            .getOrElse { return Result.failure(it) }
        val content = message.content
        if (content is MessageRichMessage && !content.message.isFull && message.cachedFullArticle() == null) {
            val full = client.getFullRichMessage(chatId = chatId, messageId = messageId).toResult()
                .getOrElse { return Result.failure(it) }
            fullArticlesMutex.withLock { fullArticleCache()[message.articleKey()] = full }
        }
        return Result.success(message.toChatMessage(isGroup(chatId)))
    }

    /**
     * Dočtený celý článek k téhle zprávě, nebo `null`. Klíčem je i čas úpravy — upravený článek
     * je jiný a starý celý text by ho přebil.
     */
    private suspend fun Message.cachedFullArticle(): RichMessage? {
        val content = content as? MessageRichMessage ?: return null
        if (content.message.isFull) return null
        return fullArticlesMutex.withLock { fullArticleCache()[articleKey()] }
    }

    private fun Message.articleKey() = ArticleKey(chatId, id, editDate)

    /** Volá se pod [fullArticlesMutex]. Pro jednu instanci klienta, jako ostatní keše. */
    private fun fullArticleCache(): MutableMap<ArticleKey, RichMessage> {
        val current = client
        return fullArticles?.takeIf { it.first === current }?.second
            ?: mutableMapOf<ArticleKey, RichMessage>().also { fullArticles = current to it }
    }

    private data class ArticleKey(val chatId: Long, val messageId: Long, val editDate: Int)

    /**
     * Celé články dočtené přes `getFullRichMessage`. Dlouhý článek posílá TDLib useknutý
     * (`RichMessage.isFull`); dočtený se pamatuje, aby se při každém novém převodu zprávy
     * (přečtení, reakce, návrat do chatu) nevrátil začátek.
     */
    private var fullArticles: Pair<TdlClient, MutableMap<ArticleKey, RichMessage>>? = null

    private val fullArticlesMutex = Mutex()

    /**
     * Původ přeposlané zprávy. Jméno jde z keše odesílatelů ([resolveSender]) — v kanálu, kam
     * se přeposílá z pár zdrojů pořád dokola, je to jeden dotaz na zdroj, ne na zprávu.
     *
     * `when` je bez `else`: nový druh původu v novější TDLib rozbije překlad, místo aby se zpráva
     * tiše přestala tvářit jako přeposlaná.
     */
    private suspend fun MessageOrigin.toForwardOrigin(): ForwardOrigin = when (this) {
        is MessageOriginUser -> ForwardOrigin.User(senderUserId, resolveSender(senderUserId)?.title)
        is MessageOriginHiddenUser -> ForwardOrigin.Hidden(senderName.ifBlank { null })
        is MessageOriginChat -> ForwardOrigin.Chat(
            chatId = senderChatId,
            messageId = null,
            name = withSignature(resolveSender(senderChatId)?.title, authorSignature),
        )
        is MessageOriginChannel -> ForwardOrigin.Chat(
            chatId = chatId,
            messageId = messageId.takeIf { it != 0L },
            name = withSignature(resolveSender(chatId)?.title, authorSignature),
        )
    }

    /** „Kanál (Jana)" — podpis autora příspěvku, když ho kanál přikládá. */
    private fun withSignature(title: String?, signature: String): String? = when {
        title == null -> signature.ifBlank { null }
        signature.isBlank() -> title
        else -> "$title ($signature)"
    }

    /**
     * Reakce z interaction info. Placená reakce (hvězdičky, `ReactionTypePaid`) se přeskočí —
     * zahodit ji je lepší než u zprávy neukázat žádnou reakci.
     */
    /**
     * Počty příspěvku. Zhlédnutí server počítá u příspěvků kanálu (i přeposlaných jinam),
     * `replyInfo` má jen příspěvek kanálu s připojenou diskusí a zpráva v diskusní skupině.
     */
    private suspend fun MessageInteractionInfo?.toPostStats(): PostStats? {
        this ?: return null
        return PostStats(
            views = viewCount,
            forwards = forwardCount,
            comments = replyInfo?.replyCount,
            commenters = replyInfo?.recentReplierIds.orEmpty().take(MAX_RECENT_COMMENTERS)
                .mapNotNull { resolveSender(it.plainId()) },
        ).takeUnless { it.isEmpty }
    }

    private suspend fun MessageInteractionInfo?.toReactions(): List<MessageReaction> {
        val raw = this?.reactions?.reactions?.filterNotNull().orEmpty()

        return raw.mapNotNull { reaction ->
            val emoji = reaction.type.toReactionKey() ?: return@mapNotNull null

            // Odesílatelé se tady neřeší vůbec: čip nese jen emoji a počet. Kdo reagoval, se
            // dozví až sheet s detailem (`reactionDetails`), a ten se ptá na vyžádání.
            MessageReaction(
                emoji = emoji,
                count = reaction.totalCount,
                isChosen = reaction.isChosen,
            )
        }
    }

    /**
     * Nepřečtené reakce v doménové podobě, s odesílatelem z keše. Placená reakce klíč nemá
     * (`toReactionKey`) a vypadne, stejně jako v čipech.
     */
    private suspend fun Array<UnreadReaction>.toNewReactions(): List<NewReaction> = mapNotNull { reaction ->
        reaction.type.toReactionKey()?.let { key -> NewReaction(key, resolveSender(reaction.senderId.plainId())) }
    }

    private suspend fun myId(): Long? = caches.myId()

    private suspend fun resolveSender(senderId: Long): SenderInfo? = caches.resolveSender(senderId)

    private suspend fun botUsername(userId: Long): String? = caches.botUsername(userId)

    private suspend fun messageEffect(effectId: Long): MessageEffect? = caches.messageEffect(effectId)

    private suspend fun story(posterChatId: Long, storyId: Int): MessageMedia.Story = caches.story(posterChatId, storyId)

    internal suspend fun chatMessage(message: Message, isGroup: Boolean): ChatMessage = message.toChatMessage(isGroup)

    internal suspend fun cachedFullArticle(message: Message): RichMessage? = message.cachedFullArticle()

    internal suspend fun postStats(info: MessageInteractionInfo?): PostStats? = info.toPostStats()

    internal suspend fun reactions(info: MessageInteractionInfo?): List<MessageReaction> = info.toReactions()

    internal suspend fun newReactions(reactions: Array<UnreadReaction>): List<NewReaction> = reactions.toNewReactions()
}

/** Jméno, pod kterým bot vystupuje: upravitelné, jinak první aktivní (sběratelské). */
internal fun Usernames.publicName(): String? =
    editableUsername.ifBlank { null } ?: activeUsernames.firstOrNull { !it.isNullOrBlank() }

/**
 * Velikost navržené fotky na ukázku v konverzaci: nejmenší aspoň [SUGGESTED_PHOTO_PREVIEW_PX]
 * široká (ostrá i v kruhu 96 dp), jinak největší, kterou fotka má.
 */
private fun ChatPhoto.previewSize(): PhotoSize? =
    sizes.filter { it.width >= SUGGESTED_PHOTO_PREVIEW_PX }.minByOrNull { it.width } ?: sizes.maxByOrNull { it.width }

private const val SUGGESTED_PHOTO_PREVIEW_PX = 320

/** `when` bez `else`: nový stav návrhu v novější TDLib rozbije překlad, místo aby tiše čekal. */
private fun SuggestedPostInfo.toDomain() = SuggestedPost(
    state = when (state) {
        is SuggestedPostStatePending -> SuggestedPostState.Pending
        is SuggestedPostStateApproved -> SuggestedPostState.Approved
        is SuggestedPostStateDeclined -> SuggestedPostState.Declined
    },
    stars = (price as? SuggestedPostPriceStar)?.starCount,
    tonCents = (price as? SuggestedPostPriceGram)?.gramCentCount,
    sendDate = sendDate,
    canApprove = canBeApproved,
    canDecline = canBeDeclined,
)
