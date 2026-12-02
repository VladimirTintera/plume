package eu.tintera.plume.features.gallery

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.GalleryRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/** Fotky a videa ze všech chatů (menu účtu): mřížka vlevo, médium přes celou plochu v prohlížeči. */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.GalleryEntry(route: GalleryRoute) {
    GalleryScreen(
        viewModel = koinViewModel(key = "gallery-${route.slot.id}"),
        onBack = { back(route) },
        onOpen = { chatId, messageId -> push(MediaRoute(route.slot, chatId, messageId, fromSharedMedia = true)) },
        onShowInChat = { chatId, messageId -> openFoundMessage(route.slot, chatId, messageId) },
    )
}
