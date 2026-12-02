package eu.tintera.plume.features.places

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatPlacesRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Z ⋮ konverzace, ve třetím panelu vedle ní (`entry` generuje procesor `@ShellEntry`). */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatPlacesEntry(route: ChatPlacesRoute) {
    ChatPlacesScreen(
        viewModel = koinViewModel(key = "chat-places-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}
