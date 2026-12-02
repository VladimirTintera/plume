package eu.tintera.plume.features.calls

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.CallsRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry

/** Historie hovorů (menu účtu): seznam vlevo, konverzace z ní vedle (jako nová konverzace). */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.CallsEntry(route: CallsRoute) {
    CallsScreen(
        sources = rememberCallSources(),
        onBack = { back(route) },
        onOpenChat = { slot, chatId -> openConversation(slot, chatId) },
    )
}
