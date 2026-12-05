package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.ReplyMarkupInlineKeyboard
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCallback
import dev.g000sha256.tdl.dto.CallbackQueryPayloadData
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InternalLinkTypeWebApp
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import eu.tintera.plume.core.location.GeoPoint

/** Tlačítka a nabídky botů nad TDLib; [TdlConversationRepository] na ni deleguje [BotActions]. */
internal class TdlBotActions(private val holder: TelegramClientHolder) : BotActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Conversation")

    override fun replyMarkup(chatId: Long): Flow<ChatReplyMarkup?> = flow {
        val updates = holder.updates { chatReplyMarkupUpdates }
            .filter { it.chatId == chatId }
            .map { it.replyMarkupMessage?.toChatReplyMarkup() }
        // Odběr napřed, pak první čtení — změna mezi nimi by se jinak ztratila.
        emitAll(
            updates.onStart {
                val chat = client.getChat(chatId = chatId).toResult().getOrNull()
                val messageId = chat?.replyMarkupMessageId?.takeIf { it != 0L }
                emit(
                    messageId?.let {
                        client.getMessage(chatId = chatId, messageId = it).toResult().getOrNull()?.toChatReplyMarkup()
                    },
                )
            },
        )
    }

    override suspend fun dismissReplyMarkup(chatId: Long, messageId: Long): Result<Unit> =
        client.deleteChatReplyMarkup(chatId = chatId, messageId = messageId).toResult().map { }

    override suspend fun pressBotButton(
        chatId: Long,
        messageId: Long,
        row: Int,
        column: Int,
        text: String,
    ): Result<BotAnswer> = runCatching {
        val message = client.getMessage(chatId = chatId, messageId = messageId).toResult().getOrThrow()
        val button = (message.replyMarkup as? ReplyMarkupInlineKeyboard)
            ?.rows?.getOrNull(row)?.getOrNull(column)
            ?.takeIf { it.text == text }
            ?: error("Tlačítko se mezitím změnilo.")
        val data = (button.type as? InlineKeyboardButtonTypeCallback)?.data
            ?: error("Tlačítko nemá zpětné volání.")
        val answer = client.getCallbackQueryAnswer(
            chatId = chatId,
            messageId = messageId,
            payload = CallbackQueryPayloadData(data = data),
        ).toResult().getOrThrow()
        BotAnswer(text = answer.text.trim(), alert = answer.showAlert, url = answer.url.trim())
    }

    override suspend fun loginUrl(chatId: Long, messageId: Long, buttonId: Long, allowWriteAccess: Boolean): Result<String> =
        client.getLoginUrl(chatId = chatId, messageId = messageId, buttonId = buttonId, allowWriteAccess = allowWriteAccess)
            .toResult()
            .map { it.url }
            .onFailure { logger.w(it) { "Přihlašovací adresu z tlačítka ve zprávě $messageId nejde získat." } }

    /**
     * Tlačítko nabídky z plných údajů bota (po prvním dotazu lokální, jako příkazy).
     *
     * **Odkaz typu `t.me/bot/app` se otevírá jako odkaz** ([BotMenuApp.isLink]). TDLib u tlačítka
     * předepisuje: když je adresa interní odkaz na mini aplikaci (`InternalLinkTypeWebApp`), musí
     * se zpracovat jako ten odkaz (`getWebAppLinkUrl`), ne poslat do `openWebApp`.
     */
    override suspend fun botMenuApp(chatId: Long): Result<BotMenuApp?> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = (chat.type as? ChatTypePrivate)?.userId ?: return@runCatching null
        val button = client.getUserFullInfo(userId = userId).toResult().getOrNull()?.botInfo?.menuButton
            ?: return@runCatching null
        if (button.url.isBlank() || button.text.isBlank()) return@runCatching null
        val linkType = client.getInternalLinkType(link = button.url).toResult().getOrNull()
        BotMenuApp(text = button.text, url = button.url, isLink = linkType is InternalLinkTypeWebApp)
    }

    override suspend fun shareUsersWithBot(
        source: BotShareSource,
        buttonId: Int,
        userIds: List<Long>,
        onlyCheck: Boolean,
    ): Result<Unit> =
        client.shareUsersWithBot(
            source = source.toTdl(),
            buttonId = buttonId,
            sharedUserIds = userIds.toLongArray(),
            onlyCheck = onlyCheck,
        ).toResult().map { }

    override suspend fun shareChatWithBot(
        source: BotShareSource,
        buttonId: Int,
        sharedChatId: Long,
        onlyCheck: Boolean,
    ): Result<Unit> =
        client.shareChatWithBot(
            source = source.toTdl(),
            buttonId = buttonId,
            sharedChatId = sharedChatId,
            onlyCheck = onlyCheck,
        ).toResult().map { }

    override suspend fun inlineResults(
        botUserId: Long,
        chatId: Long,
        query: String,
        offset: String,
        location: GeoPoint?,
    ): Result<InlineResultsPage> =
        client.getInlineQueryResults(
            botUserId = botUserId,
            chatId = chatId,
            userLocation = location?.let { Location(latitude = it.latitude, longitude = it.longitude, horizontalAccuracy = 0.0) },
            query = query,
            offset = offset,
        )
            .toResult()
            .map { it.toPage() }

    override suspend fun botIntro(chatId: Long): Result<BotIntro?> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = (chat.type as? ChatTypePrivate)?.userId ?: return@runCatching null
        val user = client.getUser(userId = userId).toResult().getOrThrow()
        if (user.type !is UserTypeBot) return@runCatching null
        val info = client.getUserFullInfo(userId = userId).toResult().getOrNull()?.botInfo
        // Popis bot nastavuje jako holý text; odkazy, zmínky a příkazy v něm dohledá TDLib
        // lokálně (`getTextEntities`), stejně jako u popisu skupiny v profilu.
        val description = info?.description.orEmpty()
        val entities = description.takeIf { it.isNotBlank() }
            ?.let { client.getTextEntities(text = it).toResult().getOrNull()?.entities }
            ?: emptyArray()
        val body = FormattedText(text = description, entities = entities).toBody()
        BotIntro(
            description = body.text,
            descriptionEntities = body.entities,
            photo = info?.photo?.toIntroPicture(),
            animation = info?.animation?.toMedia(),
        )
    }
}
