package eu.tintera.plume.features.chatinsights

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.jumpOverProfile
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Z ⋮ konverzace nebo profilu, ve třetím panelu (`entry` generuje procesor `@ShellEntry`). Skok
 * na den z profilu zavře i profil ([jumpOverProfile]).
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatInsightsEntry(route: ChatInsightsRoute) {
    ChatInsightsScreen(
        viewModel = koinViewModel(key = "chat-insights-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onJumped = jumpOverProfile(route, route.fromProfile),
    )
}
