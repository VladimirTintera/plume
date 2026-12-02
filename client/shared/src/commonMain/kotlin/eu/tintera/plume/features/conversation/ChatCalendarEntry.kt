package eu.tintera.plume.features.conversation

import androidx.compose.runtime.Composable
import eu.tintera.plume.app.root.presentation.theme.ChatColorTheme
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.ShellEntry

/**
 * Kalendář zpráv jako třetí panel (extra), jako profil: na velké ploše vedle seznamu
 * a konverzace, na střední vedle konverzace (seznam se schová). Šířku sdílí s profilem — třetí
 * panel je jeden a táhlo profilu ji nastavuje. Jiná konverzace otevřená vedle ho vystřídá
 * kalendářem té nové (`followProfile`).
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatCalendarEntry(route: ChatCalendarRoute) {
    ChatColorTheme(route.chatId, onBack = { back(route) }) {
        ChatCalendarPaneHost(route.chatId, route.savedTopicId, route.directTopicId, route.anchor, onClose = { back(route) })
    }
}
