package eu.tintera.plume.features.digest

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChannelDigestRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/** Přehled kanálů (menu účtu): seznam vlevo, kanál vedle. */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.ChannelDigestEntry(route: ChannelDigestRoute) {
    ChannelDigestScreen(
        viewModel = koinViewModel(key = "channel-digest-${route.slot.id}"),
        onBack = { back(route) },
        onOpenChannel = { chatId -> openConversation(route.slot, chatId) },
        onOpenAiSettings = { openAiSettings(route.slot) },
    )
}
