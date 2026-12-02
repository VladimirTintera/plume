package eu.tintera.plume.features.downloads

import androidx.compose.runtime.Composable
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.DownloadsRoute
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ShellEntry

/**
 * Stahování (menu účtu): seznam vlevo, zpráva se souborem vedle (jako nalezená zpráva); stažené
 * video a obrázek přes celou plochu v prohlížeči.
 */
@ShellEntry(pane = EntryPane.List)
@Composable
internal fun ChatsEntryScope.DownloadsEntry(route: DownloadsRoute) {
    DownloadsScreen(
        sources = rememberDownloadSources(),
        onBack = { back(route) },
        onOpenMessage = { slot, chatId, messageId -> openFoundMessage(slot, chatId, messageId) },
        onOpenMedia = { slot, chatId, messageId -> push(MediaRoute(slot, chatId, messageId)) },
    )
}
