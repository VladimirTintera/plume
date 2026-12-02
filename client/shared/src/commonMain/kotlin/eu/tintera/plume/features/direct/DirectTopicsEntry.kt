package eu.tintera.plume.features.direct

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.DirectTopicsRoute
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.features.conversation.ColoredChatContainer
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Přímé zprávy kanálu, jak je vidí správce: vlákna po odběratelích na místě konverzace; vlákno se
 * otevře jako konverzace nad nimi.
 */
@ShellEntry(pane = EntryPane.Detail, kind = EntryKind.ChatScreen)
@Composable
internal fun ChatsEntryScope.DirectTopicsEntry(route: DirectTopicsRoute) {
    ColoredChatContainer(route.chatId, fromList = remember(route) { liesOnChatList(route) }, onBack = { back(route) }) {
        DirectTopicsScreen(
            viewModel = koinViewModel(key = "direct-topics-${route.chatId}", parameters = { parametersOf(route.chatId) }),
            onBack = { back(route) },
            onOpenTopic = { topicId ->
                openTopic(ConversationRoute(route.slot, route.chatId, directTopicId = topicId, archive = route.archive))
            },
            onOpenProfile = { toggleProfile(route) },
        )
    }
}
