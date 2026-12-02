package eu.tintera.plume.features.instantview

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.InstantViewRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Článek je detail jako konverzace: na širokém rozvržení ji v pravém panelu nahradí. */
@ShellEntry(pane = EntryPane.Detail, ownSurface = true)
@Composable
internal fun ChatsEntryScope.InstantViewEntry(route: InstantViewRoute) {
    InstantViewScreen(
        viewModel = koinViewModel(key = "instant-view-${route.url}", parameters = { parametersOf(route.url) }),
        onBack = { back(route) },
    )
}
