package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.dto.ReplyMarkupShowKeyboard
import dev.g000sha256.tdl.dto.ReplyMarkupForceReply
import dev.g000sha256.tdl.dto.ReplyMarkupRemoveKeyboard
import dev.g000sha256.tdl.dto.KeyboardButtonTypeText
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestPhoneNumber
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestLocation
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestPoll
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestUsers
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestChat
import dev.g000sha256.tdl.dto.KeyboardButtonTypeWebApp
import dev.g000sha256.tdl.dto.KeyboardButtonTypeRequestManagedBot
import dev.g000sha256.tdl.dto.KeyboardButtonSource
import dev.g000sha256.tdl.dto.TargetChatTypes
import dev.g000sha256.tdl.dto.KeyboardButtonSourceMessage
import dev.g000sha256.tdl.dto.KeyboardButtonSourceWebApp
import dev.g000sha256.tdl.dto.ButtonStyle
import dev.g000sha256.tdl.dto.ReplyMarkupInlineKeyboard
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCallback
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeUrl
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCopyText
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeUser
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeDisabled
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeWebApp
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeLoginUrl
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeSwitchInline
import dev.g000sha256.tdl.dto.TargetChatChosen
import dev.g000sha256.tdl.dto.TargetChatCurrent
import dev.g000sha256.tdl.dto.TargetChatInternalLink
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeBuy
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCallbackGame
import dev.g000sha256.tdl.dto.InlineKeyboardButtonTypeCallbackWithPassword
import dev.g000sha256.tdl.dto.ButtonStylePrimary
import dev.g000sha256.tdl.dto.ButtonStyleSuccess
import dev.g000sha256.tdl.dto.ButtonStyleDanger
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.Message
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/**
 * Inline klávesnice bota. Prázdné řádky se zahazují — v klávesnici by po nich zbyla mezera.
 *
 * `when` nad druhem tlačítka je bez `else`: nový druh v novější TDLib má rozbít překlad, ne se
 * tiše nakreslit jako něco jiného.
 */
internal fun ReplyMarkupInlineKeyboard.toBotKeyboard(inlineBot: String?): BotKeyboard? {
    val rows = rows.map { row ->
        row.filterNotNull().map { button ->
            BotButton(
                text = button.text,
                kind = when (val type = button.type) {
                    is InlineKeyboardButtonTypeCallback -> BotButtonKind.Callback
                    is InlineKeyboardButtonTypeUrl -> BotButtonKind.Url(type.url)
                    is InlineKeyboardButtonTypeCopyText -> BotButtonKind.CopyText(type.text)
                    is InlineKeyboardButtonTypeUser -> BotButtonKind.User(type.userId)
                    is InlineKeyboardButtonTypeDisabled -> BotButtonKind.Disabled
                    is InlineKeyboardButtonTypeWebApp -> BotButtonKind.WebApp(type.url)
                    is InlineKeyboardButtonTypeLoginUrl -> BotButtonKind.LoginUrl(type.url, type.id)
                    is InlineKeyboardButtonTypeSwitchInline -> type.toSwitchInline(inlineBot)
                        ?: BotButtonKind.Unsupported(UnsupportedBotButton.SwitchInline)
                    is InlineKeyboardButtonTypeBuy -> BotButtonKind.Unsupported(UnsupportedBotButton.Buy)
                    is InlineKeyboardButtonTypeCallbackGame -> BotButtonKind.Unsupported(UnsupportedBotButton.Game)
                    is InlineKeyboardButtonTypeCallbackWithPassword -> BotButtonKind.Unsupported(UnsupportedBotButton.Password)
                },
                style = button.style.toBotButtonStyle(),
                // Nula = tlačítko ikonu nemá.
                iconCustomEmojiId = button.iconCustomEmojiId.takeIf { it != 0L },
            )
        }
    }.filter { it.isNotEmpty() }
    return BotKeyboard(rows).takeIf { rows.isNotEmpty() }
}

/**
 * Tlačítko s inline dotazem. `null` = Plume ho neumí: bot bez jména (dotaz by nešlo napsat)
 * a cíl daný odkazem (`TargetChatInternalLink`), který by chtěl odkaz nejdřív otevřít.
 */
private fun InlineKeyboardButtonTypeSwitchInline.toSwitchInline(bot: String?): BotButtonKind.SwitchInline? {
    bot ?: return null
    val target = when (val chat = targetChat) {
        is TargetChatCurrent -> SwitchInlineTarget.Current
        is TargetChatChosen -> chat.types.toChosen()
        is TargetChatInternalLink -> return null
    }
    return BotButtonKind.SwitchInline(bot = bot, query = query, target = target)
}

/**
 * Vlastní klávesnice nebo vynucená odpověď ze zprávy bota. Inline klávesnice sem nepatří (ta je
 * u zprávy, viz [toBotKeyboard]) a „odebrat klávesnici" znamená žádnou.
 */
internal fun Message.toChatReplyMarkup(): ChatReplyMarkup? = when (val markup = replyMarkup) {
    is ReplyMarkupShowKeyboard -> {
        val rows = markup.rows.map { row ->
            row.filterNotNull().map { button ->
                ReplyKeyboardButton(
                    text = button.text,
                    kind = when (val type = button.type) {
                        is KeyboardButtonTypeText -> ReplyKeyboardButtonKind.Text
                        is KeyboardButtonTypeRequestPhoneNumber -> ReplyKeyboardButtonKind.PhoneNumber
                        is KeyboardButtonTypeRequestLocation -> ReplyKeyboardButtonKind.Location
                        is KeyboardButtonTypeRequestPoll -> ReplyKeyboardButtonKind.Poll(
                            when {
                                type.forceQuiz -> PollComposerMode.QuizOnly
                                type.forceRegular -> PollComposerMode.RegularOnly
                                else -> PollComposerMode.Any
                            },
                        )
                        is KeyboardButtonTypeRequestUsers -> ReplyKeyboardButtonKind.Users(type.toBotUsersRequest())
                        is KeyboardButtonTypeRequestChat -> ReplyKeyboardButtonKind.Chat(type.toBotChatRequest())
                        is KeyboardButtonTypeWebApp -> ReplyKeyboardButtonKind.WebApp(type.url)
                        is KeyboardButtonTypeRequestManagedBot -> ReplyKeyboardButtonKind.Unsupported(UnsupportedKeyboardButton.ManagedBot)
                    },
                    style = button.style.toBotButtonStyle(),
                    iconCustomEmojiId = button.iconCustomEmojiId.takeIf { it != 0L },
                )
            }
        }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) {
            null
        } else {
            ChatReplyMarkup.Keyboard(
                messageId = id,
                placeholder = markup.inputFieldPlaceholder.trim(),
                rows = rows,
                oneTime = markup.oneTime,
            )
        }
    }
    is ReplyMarkupForceReply -> ChatReplyMarkup.ForceReply(messageId = id, placeholder = markup.inputFieldPlaceholder.trim())
    is ReplyMarkupRemoveKeyboard, is ReplyMarkupInlineKeyboard, null -> null
}

private fun ButtonStyle?.toBotButtonStyle(): BotButtonStyle = when (this) {
    is ButtonStylePrimary -> BotButtonStyle.Primary
    is ButtonStyleSuccess -> BotButtonStyle.Success
    is ButtonStyleDanger -> BotButtonStyle.Danger
    else -> BotButtonStyle.Default
}

internal fun BotShareSource.toTdl(): KeyboardButtonSource = when (this) {
    is BotShareSource.Message -> KeyboardButtonSourceMessage(chatId = chatId, messageId = messageId)
    is BotShareSource.WebApp -> KeyboardButtonSourceWebApp(botUserId = botUserId, preparedButtonId = preparedButtonId)
}

internal fun KeyboardButtonTypeRequestUsers.toBotUsersRequest() = BotUsersRequest(
    buttonId = id,
    bots = userIsBot.takeIf { restrictUserIsBot },
    maxQuantity = maxQuantity.coerceAtLeast(1),
)

internal fun KeyboardButtonTypeRequestChat.toBotChatRequest() = BotChatRequest(
    buttonId = id,
    channel = chatIsChannel,
    forum = chatIsForum.takeIf { restrictChatIsForum },
    botIsMember = botIsMember,
    botAdministrator = botAdministratorRights != null,
)

/** Druhy chatů, kam bot dovolil poslat výsledek (`TargetChatTypes`). */
internal fun TargetChatTypes.toChosen() = SwitchInlineTarget.Chosen(
    users = allowUserChats,
    bots = allowBotChats,
    groups = allowGroupChats,
    channels = allowChannelChats,
)
