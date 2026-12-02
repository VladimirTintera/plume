package eu.tintera.plume.features.lockedchats

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.LockedChatsRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.opensAsTopics
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import org.koin.compose.koinInject

/**
 * Zamčené chaty: seznam vlevo, konverzace vedle v hlavním zásobníku (jako historie hovorů).
 * Konverzaci pustí brána (`LockedChatGate`), protože je sezení po odemčení seznamu odemčené.
 */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.LockedChatsEntry(route: LockedChatsRoute) {
    val settings = koinInject<AppSettings>()
    val savedMessagesChatId = LocalSavedMessagesChatId.current
    LockedChatsScreen(
        onBack = { back(route) },
        onOpenChat = { chat ->
            when {
                chat.opensAsTopics -> openForum(route.slot, chat.id)
                chat.id == savedMessagesChatId && settings.savedMessagesAsChats.value -> openSavedTopics(route.slot, chat.id)
                else -> openConversation(route.slot, chat.id)
            }
        },
    )
}
