package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.toResult
import dev.g000sha256.tdl.dto.BlockListMain
import dev.g000sha256.tdl.dto.ImportedContact
import dev.g000sha256.tdl.dto.ReportChatResultMessagesRequired
import dev.g000sha256.tdl.dto.ReportChatResultOptionRequired
import dev.g000sha256.tdl.dto.ReportChatResultTextRequired
import dev.g000sha256.tdl.dto.ReportChatResultOk
import dev.g000sha256.tdl.dto.MessageSender
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.dto.MessageSenderChat
import dev.g000sha256.tdl.dto.MessageSenderUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import dev.g000sha256.tdl.dto.ChatActionBarReportAddBlock
import dev.g000sha256.tdl.dto.ChatActionBarAddContact
import dev.g000sha256.tdl.dto.ChatActionBarJoinRequest
import dev.g000sha256.tdl.dto.ChatActionBarSharePhoneNumber
import dev.g000sha256.tdl.dto.ChatActionBarInviteMembers
import dev.g000sha256.tdl.dto.ChatActionBarReportSpam

/** Pruh nad konverzací, blokování a kontakty nad TDLib; [TdlChatRepository] na ni deleguje [ChatBarActions]. */
internal class TdlChatBarActions(private val holder: TelegramClientHolder) : ChatBarActions {
    private val client: TdlClient get() = holder.client
    private val logger = Logger.withTag("Chats")

    /**
     * Odběr stojí před prvním čtením (`onStart`), aby se změna mezi nimi neztratila. Update nese
     * pruh sám, ale čte se znovu celý chat: kdo jde zablokovat, se pozná z typu chatu.
     */
    override fun chatBar(chatId: Long): Flow<ChatBar?> =
        holder.updates { chatActionBarUpdates }
            .filter { it.chatId == chatId }
            .map { }
            .onStart { emit(Unit) }
            .map { client.getChat(chatId = chatId).toResult().getOrNull()?.chatBar() }
            .distinctUntilChanged()

    override suspend fun dismissChatBar(chatId: Long): Result<Unit> =
        client.removeChatActionBar(chatId = chatId).toResult().map { }

    /** Pruh zmizí sám — TDLib ho po nasdílení odebere a pošle `UpdateChatActionBar`. */
    override suspend fun sharePhoneNumber(chatId: Long): Result<Unit> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = chat.blockableUserId() ?: error("V chatu $chatId není komu číslo nasdílet.")
        client.sharePhoneNumber(userId = userId).toResult().getOrThrow()
    }

    /**
     * Jméno se bere z účtu protějšku, ne od uživatele: pruh nabízí „přidat", ne „vyplnit
     * formulář". Telefon se posílá jen známý — neznámý smí být prázdný. Svoje číslo protějšku
     * nesdílíme (`sharePhoneNumber = false`); to je samostatné rozhodnutí o soukromí.
     */
    override suspend fun addToContacts(chatId: Long): Result<Unit> = runCatching {
        val chat = client.getChat(chatId = chatId).toResult().getOrThrow()
        val userId = chat.blockableUserId() ?: error("V chatu $chatId není koho přidat do kontaktů.")
        val user = client.getUser(userId = userId).toResult().getOrThrow()
        client.addContact(
            userId = userId,
            contact = ImportedContact(
                phoneNumber = user.phoneNumber,
                // TDLib chce aspoň jeden znak křestního jména; bez něj vezmeme příjmení.
                firstName = user.firstName.ifBlank { user.lastName }.ifBlank { chat.title },
                lastName = if (user.firstName.isBlank()) "" else user.lastName,
                note = null,
            ),
            sharePhoneNumber = false,
        ).toResult().getOrThrow()
    }

    override suspend fun removeContact(userId: Long): Result<Unit> =
        client.removeContacts(userIds = longArrayOf(userId)).toResult().map { }

    /** Jako [chatBar]: odběr před prvním čtením, update se jen promítne do celého pruhu. */
    override fun businessBotBar(chatId: Long): Flow<BusinessBotBar?> =
        holder.updates { chatBusinessBotManageBarUpdates }
            .filter { it.chatId == chatId }
            .map { it.businessBotManageBar }
            .onStart { emit(client.getChat(chatId = chatId).toResult().getOrNull()?.businessBotManageBar) }
            .map { bar ->
                bar?.let {
                    BusinessBotBar(
                        botUserId = it.botUserId,
                        botName = client.botDisplayName(it.botUserId),
                        manageUrl = it.manageUrl,
                        isPaused = it.isBotPaused,
                        canReply = it.canBotReply,
                    )
                }
            }
            .distinctUntilChanged()

    override suspend fun setBusinessBotPaused(chatId: Long, paused: Boolean): Result<Unit> =
        client.toggleBusinessConnectedBotChatIsPaused(chatId = chatId, isPaused = paused).toResult().map { }
            .onFailure { logger.w(it) { "Firemního bota v chatu $chatId se nepodařilo pozastavit ($paused)." } }

    override suspend fun removeBusinessBotFromChat(chatId: Long): Result<Unit> =
        client.removeBusinessConnectedBotFromChat(chatId = chatId).toResult().map { }
            .onFailure { logger.w(it) { "Firemního bota se z chatu $chatId nepodařilo odebrat." } }

    override suspend fun setBlocked(chatId: Long, blocked: Boolean): Result<Unit> {
        val chat = client.getChat(chatId = chatId).toResult().getOrNull()
        val userId = chat?.blockableUserId()
            ?: return Result.failure(IllegalStateException("V chatu $chatId není koho blokovat."))
        return setSenderBlocked(userId, blocked)
    }

    // Blokuje se hlavní seznam (`BlockListMain`) — ten brání psát i volat; stories mají vlastní.
    override suspend fun setSenderBlocked(senderId: Long, blocked: Boolean): Result<Unit> =
        client.setMessageSenderBlockList(
            senderId = senderId.toMessageSender(),
            blockList = if (blocked) BlockListMain() else null,
        ).toResult().map { }

    /**
     * Server vrací jen id odesílatelů; jména a fotky se dočítají lokálně (`getUser` / `getChat`
     * TDLib zná, protože mu je server k seznamu poslal). Kdo se dočíst nedá, ze stránky vypadne —
     * [BlockedSendersPage.totalCount] ale zůstává od serveru, aby stránkování nepřeskočilo zbytek.
     */
    override suspend fun blockedSenders(offset: Int, limit: Int): Result<BlockedSendersPage> = runCatching {
        val page = client.getBlockedMessageSenders(blockList = BlockListMain(), offset = offset, limit = limit)
            .toResult().getOrThrow()
        BlockedSendersPage(
            senders = page.senders.filterNotNull().mapNotNull { blockedSender(it) },
            totalCount = page.totalCount,
        )
    }

    override fun blockChanges(): Flow<BlockChange> =
        holder.updates { chatBlockListUpdates }.map { BlockChange(it.chatId, blocked = it.blockList != null) }

    /**
     * `reportChat` je PRŮVODCE: server smí odpovědět, že chce volbu důvodu, text nebo konkrétní
     * zprávy. Jedním krokem projde jen chat se spamovým action barem (viz
     * [Chat.reportsSpamDirectly]); jinde vede odpověď do dalšího kroku průvodce.
     */
    override suspend fun report(chatId: Long, request: ReportRequest): Result<ReportStep> = client
        .reportChat(
            chatId = chatId,
            optionId = request.optionId?.bytes ?: ByteArray(0),
            messageIds = request.messageIds.toLongArray(),
            text = request.text,
        )
        .toResult()
        .map { result ->
            // Bez `else`: nový krok v novější TDLib musí rozbít překlad, ne tiše skončit.
            when (result) {
                is ReportChatResultOk -> ReportStep.Done
                is ReportChatResultOptionRequired -> ReportStep.ChooseOption(
                    title = result.title,
                    options = result.options.map { ReportOption(ReportOptionId(it.id), it.text) },
                )
                is ReportChatResultTextRequired -> ReportStep.EnterText(ReportOptionId(result.optionId), result.isOptional)
                is ReportChatResultMessagesRequired -> ReportStep.NeedsMessages
            }
        }

    private suspend fun blockedSender(sender: MessageSender): BlockedSender? = when (sender) {
        is MessageSenderUser -> client.getUser(userId = sender.userId).toResult().getOrNull()?.let { user ->
            BlockedSender(
                id = user.id,
                title = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" "),
                avatarFileId = user.profilePhoto?.small?.id,
                kind = ChatKind.Private,
                username = user.usernames?.activeUsernames?.firstOrNull(),
                isBot = user.type is UserTypeBot,
            )
        }
        is MessageSenderChat -> client.getChat(chatId = sender.chatId).toResult().getOrNull()?.let { chat ->
            BlockedSender(
                id = chat.id,
                title = chat.title,
                avatarFileId = chat.photo?.small?.id,
                kind = chat.type.chatKind(),
                username = null,
                isBot = false,
            )
        }
    }
}

/** Pruh nad konverzací; `null` u pruhů, které aplikace nekreslí. */
private fun Chat.chatBar(): ChatBar? = when (val bar = actionBar) {
    is ChatActionBarSharePhoneNumber -> SharePhoneBar
    is ChatActionBarInviteMembers -> InviteMembersBar
    is ChatActionBarJoinRequest -> JoinRequestBar(
        chatTitle = bar.title,
        isChannel = bar.isChannel,
        requestDate = bar.requestDate,
    )
    is ChatActionBarReportSpam -> SpamBar(
        canReportSpam = true,
        canBlock = false,
        canAddContact = false,
        canUnarchive = bar.canUnarchive,
        warnsEmojiStatus = warnsEmojiStatus(),
    )
    is ChatActionBarReportAddBlock -> SpamBar(
        canReportSpam = true,
        canBlock = blockableUserId() != null,
        canAddContact = blockableUserId() != null,
        canUnarchive = bar.canUnarchive,
        warnsEmojiStatus = warnsEmojiStatus(),
        account = bar.accountInfo?.let {
            CounterpartAccount.of(
                month = it.registrationMonth,
                year = it.registrationYear,
                phoneCountryCode = it.phoneNumberCountryCode,
                nameChangedAt = it.lastNameChangeDate,
                photoChangedAt = it.lastPhotoChangeDate,
            )
        },
    )
    is ChatActionBarAddContact -> SpamBar(canReportSpam = false, canBlock = false, canAddContact = true)
    else -> null
}

/**
 * Soukromý chat s cizím, který má emoji status — pruh spamu pak MUSÍ upozornit, že status nic
 * nepotvrzuje (dokumentace `chatActionBarReportSpam` / `ReportAddBlock`: „a notice about emoji
 * status usage must be shown"). Status jde koupit s Premium a vypadá jako odznak u jména.
 */
private fun Chat.warnsEmojiStatus(): Boolean = blockableUserId() != null && emojiStatus.statusEmojiId() != null
