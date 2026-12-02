package eu.tintera.plume.features.saved

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.tintera.plume.core.accounts.SharedChats
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.SavedTopicsRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.features.conversation.ColoredChatContainer
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Témata Uložených zpráv stojí na místě konverzace (detail panel), jako témata skupiny; téma se
 * otevře jako konverzace nad nimi. Jen v hlavní větvi — Uložené zprávy archivovat nejdou.
 */
@ShellEntry(pane = EntryPane.Detail, kind = EntryKind.ChatScreen)
@Composable
internal fun ChatsEntryScope.SavedTopicsEntry(route: SavedTopicsRoute) {
    val sharedChats = koinInject<SharedChats>()
    ColoredChatContainer(route.chatId, fromList = remember(route) { liesOnChatList(route) }, onBack = { back(route) }) {
        SavedTopicsScreen(
            viewModel = koinViewModel(key = "saved-topics-${route.chatId}", parameters = { parametersOf(route.chatId) }),
            onBack = { back(route) },
            onOpenTopic = { topicId -> openTopic(ConversationRoute(route.slot, route.chatId, savedTopicId = topicId)) },
            onViewAsMessages = { openConversation(route.slot, route.chatId) },
            // Uložené zprávy jiného účtu (jiné id) na místě téhle větve.
            onSwitchAccount = { target, chatId ->
                sharedChats.prefer(chatId, target)
                switchSavedTopics(route, target, chatId)
            },
        )
    }
}
