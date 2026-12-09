package eu.tintera.plume.features.chatinsights

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Z ⋮ konverzace nebo profilu, ve třetím panelu (`entry` generuje procesor `@ShellEntry`).
 *
 * Po skoku na den ([ChatInsightsScreen]) musí být vidět konverzace téhož chatu. Z konverzace
 * stačí výchozí chování obrazovky (vedle zůstane, sama se zavře). **Z profilu** se zavře
 * statistika i profil a konverzace se ukáže, nebo otevře, jako u zprávy z profilu
 * (`showMessageBelowProfile`) — vedle může stát konverzace JINÉHO chatu (profil člena otevřený
 * ze skupiny) a skok by proběhl tam, kde není vidět.
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatInsightsEntry(route: ChatInsightsRoute) {
    ChatInsightsScreen(
        viewModel = koinViewModel(key = "chat-insights-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onJumped = if (route.fromProfile) {
            {
                back(route)
                back(ChatProfileRoute(route.slot, route.chatId, archive = route.archive))
                openConversationAbove(route.slot, route.chatId, route.archive)
            }
        } else {
            null
        },
    )
}
