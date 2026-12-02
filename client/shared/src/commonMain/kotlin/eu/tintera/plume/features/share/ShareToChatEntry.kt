package eu.tintera.plume.features.share

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ShareToChatRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Potvrzení sdílení do chatu vybraného v systémové nabídce (Direct Share). Po odeslání ho
 * nahradí ta konverzace — je tím vidět, že zpráva dorazila, jako u přeposílání. Zavření bez
 * odeslání vrátí do aplikace, ze které sdílení přišlo.
 */
@ShellEntry
@Composable
internal fun ChatsEntryScope.ShareToChatEntry(route: ShareToChatRoute) {
    ShareToChatScreen(
        viewModel = koinViewModel(key = "share-to-chat-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onClose = { closeShare() },
        onSent = { shareSent(route.slot, route.chatId) },
    )
}
