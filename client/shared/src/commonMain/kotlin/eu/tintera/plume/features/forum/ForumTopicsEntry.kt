package eu.tintera.plume.features.forum

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import eu.tintera.plume.core.navigation.JoinRequestsRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.features.conversation.ColoredChatContainer
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Témata skupiny s tématy stojí na místě konverzace (detail panel); téma se otevře jako
 * konverzace NAD nimi, takže zpět vede do seznamu témat.
 */
@ShellEntry(pane = EntryPane.Detail, kind = EntryKind.ChatScreen)
@Composable
internal fun ChatsEntryScope.ForumTopicsEntry(route: ForumTopicsRoute) {
    ColoredChatContainer(route.chatId, fromList = remember(route) { liesOnChatList(route) }, onBack = { back(route) }) {
        ForumTopicsScreen(
            viewModel = koinViewModel(key = "forum-${route.chatId}", parameters = { parametersOf(route.chatId) }),
            onBack = { back(route) },
            onOpenTopic = { topicId -> openTopic(ConversationRoute(route.slot, route.chatId, topicId = topicId, archive = route.archive)) },
            onOpenProfile = { toggleProfile(route) },
            // Volba se pamatuje (na serveru) a konverzace seznam témat nahradí, jako u Uložených zpráv.
            onViewAsMessages = { openConversation(route.slot, route.chatId, archive = route.archive) },
            onOpenJoinRequests = { open(JoinRequestsRoute(route.slot, route.chatId, archive = route.archive)) },
            // Chat s botem: celý chat NAD seznamem témat, zpět vede zase do seznamu.
            onOpenAllMessages = { open(ConversationRoute(route.slot, route.chatId, archive = route.archive)) },
        )
    }
}
