package eu.tintera.plume.features.videochat

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.VideoChatRoute
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Videochat skupiny přes celou plochu. */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.VideoChatEntry(route: VideoChatRoute) {
    VideoChatScreen(
        viewModel = koinViewModel(
            key = "video-chat-${route.groupCallId}",
            parameters = { parametersOf(route.chatId, route.groupCallId) },
        ),
        onBack = { back(route) },
    )
}
