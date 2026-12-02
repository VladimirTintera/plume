package eu.tintera.plume.features.stickers

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StickerComposerRoute
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Samolepka z fotky přes celou plochu: nad prohlížečem v Chatech, nebo nad profilovou fotkou
 * v Nastavení ([ChatsEntryScope.back] ji najde v obou).
 */
@ShellEntry(pane = EntryPane.None, ownSurface = true)
@Composable
internal fun ChatsEntryScope.StickerComposerEntry(route: StickerComposerRoute) {
    StickerComposerScreen(
        viewModel = koinViewModel(
            key = "sticker-composer-${route.path}",
            parameters = { parametersOf(route.path, route.width, route.height, route.targetSetId) },
        ),
        onBack = { back(route) },
    )
}
