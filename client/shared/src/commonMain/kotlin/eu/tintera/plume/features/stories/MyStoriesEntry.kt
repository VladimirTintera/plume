package eu.tintera.plume.features.stories

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MyStoriesRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/**
 * Moje příběhy (menu účtu): mřížka přes list panel, prohlížeč z ní přes celou plochu (jako
 * z profilu). Routa účet nenese, obrazovka je v účtu shellu.
 */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.MyStoriesEntry(route: MyStoriesRoute) {
    val slot = LocalAccount.current.slot
    MyStoriesScreen(
        viewModel = koinViewModel(),
        onBack = { back(route) },
        onOpenStories = { chatId, storyIds, start -> openStories(slot, chatId, storyIds, start) },
    )
}
