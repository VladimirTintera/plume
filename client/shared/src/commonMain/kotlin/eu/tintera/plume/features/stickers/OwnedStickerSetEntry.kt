package eu.tintera.plume.features.stickers

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.EntryWidth
import eu.tintera.plume.core.navigation.OwnedStickerSetRoute
import eu.tintera.plume.core.navigation.SettingsEntryScope
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StickerComposerRoute
import eu.tintera.plume.core.stickers.StickerMaker
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Úprava vlastní sady samolepek, nad seznamem sad v Nastavení. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.OwnedStickerSetEntry(route: OwnedStickerSetRoute) {
    val slot = LocalAccount.current.slot
    val stickersCanBeMade = getKoin().getOrNull<StickerMaker>() != null
    OwnedStickerSetScreen(
        viewModel = koinViewModel(key = "owned-sticker-set-${route.setId}") { parametersOf(route.setId) },
        onBack = { back(route) },
        onAddSticker = if (stickersCanBeMade) {
            { path, width, height, setId -> push(StickerComposerRoute(slot, path, width, height, targetSetId = setId)) }
        } else {
            null
        },
    )
}
