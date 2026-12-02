package eu.tintera.plume.features.watching

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ContinueWatchingRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/**
 * Rozkoukaná videa (menu účtu): seznam vlevo, video přes celou plochu v prohlížeči, který sám
 * pokračuje z pamatované pozice; „Zobrazit v chatu" jako nalezená zpráva.
 */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.ContinueWatchingEntry(route: ContinueWatchingRoute) {
    ContinueWatchingScreen(
        viewModel = koinViewModel(key = "continue-watching-${route.slot.id}"),
        onBack = { back(route) },
        onOpenVideo = { chatId, messageId -> push(MediaRoute(route.slot, chatId, messageId)) },
        onShowInChat = { chatId, messageId -> openFoundMessage(route.slot, chatId, messageId) },
    )
}
