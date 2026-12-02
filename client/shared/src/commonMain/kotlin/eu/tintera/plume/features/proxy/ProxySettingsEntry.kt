package eu.tintera.plume.features.proxy

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.EntryWidth
import eu.tintera.plume.core.navigation.ProxySettingsRoute
import eu.tintera.plume.core.navigation.SettingsEntryScope
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel

/** Proxy nad sekcí Úložiště. */
@ShellEntry(pane = EntryPane.Extra, scene = EntryScene.Settings, width = EntryWidth.Reading)
@Composable
internal fun SettingsEntryScope.ProxySettingsEntry(route: ProxySettingsRoute) {
    ProxySettingsScreen(viewModel = koinViewModel(), onBack = { back(route) })
}
