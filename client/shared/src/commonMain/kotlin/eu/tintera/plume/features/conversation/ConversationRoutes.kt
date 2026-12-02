package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.BotShareRoute
import eu.tintera.plume.core.navigation.ChecklistComposerRoute
import eu.tintera.plume.core.telegram.BotChatRequest
import eu.tintera.plume.core.telegram.BotUsersRequest
import eu.tintera.plume.core.navigation.PollComposerRoute
import eu.tintera.plume.core.navigation.SwitchInlineRoute
import eu.tintera.plume.core.navigation.WebAppRoute
import eu.tintera.plume.core.telegram.PollComposerMode

/*
 * Požadavky konverzace (anketa, seznam úkolů, mini aplikace, sdílení botem, inline volba) jako
 * routy: co z požadavku přejde do routy, rozhoduje typ požadavku, proto je převod tady, ne
 * v shellu. Volá je obrazovka konverzace (`ConversationEntry`) a odkazy zvenčí (`webAppRoute`).
 */

internal fun botShareRoute(slot: AccountSlot, chatId: Long, request: BotShareRequest) = BotShareRoute(
    slot,
    chatId = chatId,
    messageId = request.messageId,
    buttonId = request.users?.buttonId ?: request.chat?.buttonId ?: 0,
    users = request.users != null,
    bots = request.users?.bots,
    maxQuantity = request.users?.maxQuantity ?: 1,
    channel = request.chat?.channel ?: false,
    forum = request.chat?.forum,
    botIsMember = request.chat?.botIsMember ?: false,
    botAdministrator = request.chat?.botAdministrator ?: false,
)

internal fun webAppRoute(slot: AccountSlot, chatId: Long, request: WebAppRequest, archive: Boolean) = WebAppRoute(
    slot,
    chatId = chatId,
    botUserId = request.botUserId,
    url = request.url,
    launch = request.launch,
    keyboardButtonText = request.keyboardButtonText,
    archive = archive,
    main = request.main,
    startParameter = request.startParameter,
    shortName = request.shortName,
    guardQueryId = request.guardQueryId,
)

internal fun SwitchInlinePick.toRoute(slot: AccountSlot) = SwitchInlineRoute(
    slot,
    bot = bot,
    query = query,
    users = target.users,
    bots = target.bots,
    groups = target.groups,
    channels = target.channels,
)

internal fun checklistComposerRoute(slot: AccountSlot, chatId: Long, request: ChecklistComposerRequest) = ChecklistComposerRoute(
    slot,
    chatId = chatId,
    replyToMessageId = request.replyToMessageId,
    quoteText = request.quote?.text,
    quotePosition = request.quote?.position ?: 0,
    editMessageId = request.editMessageId,
)

internal fun pollComposerRoute(slot: AccountSlot, chatId: Long, request: PollComposerRequest) = PollComposerRoute(
    slot,
    chatId = chatId,
    quizOnly = request.mode == PollComposerMode.QuizOnly,
    regularOnly = request.mode == PollComposerMode.RegularOnly,
    replyToMessageId = request.replyToMessageId,
    quoteText = request.quote?.text,
    quotePosition = request.quote?.position ?: 0,
)

/** Výběr lidí z tlačítka bota v routě [BotShareRoute]; `null` = tlačítko chce chat. */
internal fun BotShareRoute.usersRequest() = BotUsersRequest(buttonId, bots, maxQuantity).takeIf { users }

/** Výběr chatu z tlačítka bota v routě [BotShareRoute]; `null` = tlačítko chce lidi. */
internal fun BotShareRoute.chatRequest() =
    BotChatRequest(buttonId, channel, forum, botIsMember, botAdministrator).takeUnless { users }
