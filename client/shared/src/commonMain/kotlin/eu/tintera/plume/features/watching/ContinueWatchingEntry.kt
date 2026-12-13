package eu.tintera.plume.features.watching

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ContinueWatchingRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/**
 * Rozkoukaná videa (menu účtu): mřížka karet přes celou plochu, video přes celou plochu
 * v prohlížeči, který sám pokračuje z pamatované pozice; „Zobrazit v chatu" jako nalezená zpráva.
 *
 * Přes celou plochu, ne seznamový panel: výběr vlevo by vpravo nic neukázal (video jde do
 * prohlížeče), takže vedle zůstávala cizí konverzace nebo „vyber chat vlevo".
 */
@ShellEntry(pane = EntryPane.None)
@Composable
internal fun ChatsEntryScope.ContinueWatchingEntry(route: ContinueWatchingRoute) {
    ContinueWatchingScreen(
        viewModel = koinViewModel(key = "continue-watching-${route.slot.id}"),
        onBack = { back(route) },
        onOpenVideo = { chatId, messageId -> push(MediaRoute(route.slot, chatId, messageId)) },
        onShowInChat = { chatId, messageId -> openFoundMessage(route.slot, chatId, messageId) },
    )
}
