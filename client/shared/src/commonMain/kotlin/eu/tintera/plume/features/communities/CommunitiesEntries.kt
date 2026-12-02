package eu.tintera.plume.features.communities

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatSearchRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.CommunitiesRoute
import eu.tintera.plume.core.navigation.CommunityRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Komunity (menu účtu): seznam i detail vlevo jako Fotky a videa, chat z komunity vedle. Detail
 * se otevírá i nad konverzací a profilem — list panel nahradí seznam chatů a zpět se vrátí.
 */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.CommunitiesEntry(route: CommunitiesRoute) {
    CommunitiesScreen(
        onBack = { back(route) },
        onOpenCommunity = { communityId -> openCommunity(route.slot, communityId) },
    )
}

@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.CommunityEntry(route: CommunityRoute) {
    CommunityScreen(
        viewModel = koinViewModel(
            key = "community-${route.slot.id}-${route.communityId}",
            parameters = { parametersOf(route.communityId) },
        ),
        onBack = { back(route) },
        onOpenChat = { chatId -> openConversation(route.slot, chatId) },
        // Hledání nad detailem komunity: zpět z něj vede do komunity.
        onSearch = { communityId, name -> push(ChatSearchRoute(route.slot, communityId = communityId, communityName = name)) },
    )
}
