package eu.tintera.plume.features.forward

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.BotShareRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ForwardRoute
import eu.tintera.plume.core.navigation.ReplyElsewhereRoute
import eu.tintera.plume.core.navigation.ShareContactRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.telegram.BotShareSource
import eu.tintera.plume.features.conversation.ConversationReplyRequests
import eu.tintera.plume.features.conversation.chatRequest
import eu.tintera.plume.features.conversation.usersRequest
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/*
 * Výběry cílového chatu přes celou plochu. Po odeslání výběr zmizí a otevře se cílový chat
 * ([ChatsEntryScope.replaceWithChat]) — uživatel skončí tam, kam zprávu poslal, a zpět ho vrátí
 * do původní konverzace.
 */

@ShellEntry
@Composable
internal fun ChatsEntryScope.ForwardEntry(route: ForwardRoute) {
    ForwardScreen(
        viewModel = koinViewModel(
            key = "forward-${route.fromChatId}-${route.messageIds.joinToString("-")}-${route.storyId}",
            parameters = { parametersOf(route.fromChatId, route.messageIds, route.storyId) },
        ),
        onBack = { back(route) },
        onForwarded = { chatId -> replaceWithChat(route, route.slot, chatId) },
    )
}

/**
 * Odpovědět v jiném chatu: vybraný chat se otevře s rozepsanou odpovědí
 * (`ConversationReplyRequests`); zpět vede do původní konverzace, jako po přeposlání.
 */
@ShellEntry
@Composable
internal fun ChatsEntryScope.ReplyElsewhereEntry(route: ReplyElsewhereRoute) {
    val replyRequests = koinInject<ConversationReplyRequests>()
    ReplyElsewhereScreen(
        viewModel = koinViewModel(
            key = "reply-elsewhere-${route.fromChatId}-${route.messageId}",
            parameters = { parametersOf(route.fromChatId) },
        ),
        onBack = { back(route) },
        onPicked = { chatId ->
            replyRequests.request(chatId, route.messageId, fromChatId = route.fromChatId)
            replaceWithChat(route, route.slot, chatId)
        },
    )
}

/** Sdílení kontaktu: jako po přeposlání se otevře první vybraný chat, je vidět, že kontakt dorazil. */
@ShellEntry
@Composable
internal fun ChatsEntryScope.ShareContactEntry(route: ShareContactRoute) {
    ShareContactScreen(
        viewModel = koinViewModel(key = "share-contact-${route.userId}", parameters = { parametersOf(route.userId) }),
        onBack = { back(route) },
        onSent = { chatId -> replaceWithChat(route, route.slot, chatId) },
    )
}

/** Výběr lidí / chatu pro tlačítko bota. Po sdílení se vrátí do konverzace, kde tlačítko bylo. */
@ShellEntry
@Composable
internal fun ChatsEntryScope.BotShareEntry(route: BotShareRoute) {
    val users = route.usersRequest()
    val chat = route.chatRequest()
    BotShareScreen(
        viewModel = koinViewModel(
            key = "bot-share-${route.chatId}-${route.messageId}-${route.buttonId}",
            parameters = { parametersOf(BotShareSource.Message(route.chatId, route.messageId), users, chat) },
        ),
        users = users,
        chat = chat,
        onBack = { back(route) },
        onShared = { back(route) },
    )
}
