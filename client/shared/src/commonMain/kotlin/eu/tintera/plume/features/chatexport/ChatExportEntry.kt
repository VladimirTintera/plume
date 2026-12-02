package eu.tintera.plume.features.chatexport

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatExportRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Z ⋮ konverzace, ve třetím panelu vedle ní (`entry` generuje procesor `@ShellEntry`). */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatExportEntry(route: ChatExportRoute) {
    ChatExportScreen(
        viewModel = koinViewModel(key = "chat-export-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}
