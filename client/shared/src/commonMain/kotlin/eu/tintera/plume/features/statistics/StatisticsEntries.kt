package eu.tintera.plume.features.statistics

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatStatisticsRoute
import eu.tintera.plume.core.navigation.ChatTarget
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.PostStatisticsRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Statistiky se vrší nad úpravu, statistika příspěvku nad ně nebo nad konverzaci. */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatStatisticsEntry(route: ChatStatisticsRoute) {
    ChatStatisticsScreen(
        viewModel = koinViewModel(key = "chat-statistics-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onOpenPost = { messageId -> open(PostStatisticsRoute(route.slot, route.chatId, messageId, archive = route.archive)) },
    )
}

@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.PostStatisticsEntry(route: PostStatisticsRoute) {
    PostStatisticsScreen(
        viewModel = koinViewModel(
            key = "post-statistics-${route.chatId}-${route.messageId}",
            parameters = { parametersOf(route.chatId, route.messageId) },
        ),
        onBack = { back(route) },
        onOpenMessage = { chatId, messageId -> openTarget(route.slot, ChatTarget(chatId, messageId), archive = route.archive) },
    )
}
