package eu.tintera.plume.features.stories

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MyStoriesRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/**
 * Moje příběhy (menu účtu): mřížka přes celou plochu, prohlížeč z ní taky (jako z profilu).
 * Routa účet nenese, obrazovka je v účtu shellu.
 *
 * Ne seznamový panel: výběr by vpravo nic neukázal (příběh jde do prohlížeče přes celou plochu),
 * takže vedle zůstávala cizí konverzace nebo „vyber chat vlevo" (jako u Galerie).
 */
@ShellEntry(pane = EntryPane.None)
@Composable
internal fun ChatsEntryScope.MyStoriesEntry(route: MyStoriesRoute) {
    val slot = LocalAccount.current.slot
    MyStoriesScreen(
        viewModel = koinViewModel(),
        onBack = { back(route) },
        onOpenStories = { chatId, storyIds, start -> openStories(slot, chatId, storyIds, start) },
    )
}
