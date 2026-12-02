package eu.tintera.plume.features.aiplayground

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.AiPlaygroundRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.EntryWidth
import eu.tintera.plume.core.navigation.SettingsEntryScope
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/** Vyzkoušet model nad sekcí AI v zařízení. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.AiPlaygroundEntry(route: AiPlaygroundRoute) {
    AiPlaygroundScreen(viewModel = koinViewModel(), onBack = { back(route) })
}
