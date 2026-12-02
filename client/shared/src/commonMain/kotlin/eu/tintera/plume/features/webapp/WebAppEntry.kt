package eu.tintera.plume.features.webapp

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.WebAppRoute
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Mini aplikace bota přes celou plochu. Odkaz na chat z ní zavře ji a otevře chat nad konverzací
 * pod ní, ve větvi, ze které se otevřela.
 */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.WebAppEntry(route: WebAppRoute) {
    WebAppScreen(
        viewModel = koinViewModel(
            key = "web-app-${route.chatId}-${route.botUserId}-${route.url.hashCode()}-${route.main}-${route.shortName}-" +
                "${route.startParameter}-${route.guardQueryId}",
            parameters = {
                parametersOf(
                    route.chatId, route.botUserId, route.url, route.launch, route.keyboardButtonText,
                    route.main, route.startParameter, route.shortName, route.guardQueryId,
                )
            },
        ),
        onClose = { back(route) },
        onOpenChat = { target ->
            back(route)
            openTarget(route.slot, target, archive = route.archive)
        },
        onOpenProfile = { chatId ->
            back(route)
            push(ChatProfileRoute(route.slot, chatId, archive = route.archive))
        },
    )
}
