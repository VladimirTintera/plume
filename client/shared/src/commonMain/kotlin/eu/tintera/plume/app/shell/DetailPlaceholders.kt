package eu.tintera.plume.app.shell

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.adaptive.PaneCard
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.navigation.DownloadsRoute
import eu.tintera.plume.features.conversation.ConversationPlaceholder
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.downloads_placeholder_text
import eu.tintera.plume.resources.downloads_placeholder_title

/**
 * Pravý panel scény Chatů bez otevřené konverzace podle seznamu vlevo ([shownList], poslední
 * položka v roli seznamu).
 *
 * Obvykle „vyber chat vlevo". Stahování ale chaty nenabízí: zprávu se souborem vedle otevře
 * jen „Zobrazit v chatu" nebo ťuknutí na rozestahovaný soubor (stažený soubor jde do prohlížeče
 * nebo do jiné aplikace), takže text o chatu nesedí. Lambdy jsou stálé instance — scéna je
 * porovnává (`PaneSceneSpec`).
 */
internal fun detailPlaceholderFor(shownList: NavKey?): @Composable () -> Unit =
    if (shownList == DownloadsRoute) DownloadsDetailPlaceholder else ChatDetailPlaceholder

/** „Žádný chat není otevřený — vyber chat vlevo." */
private val ChatDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) { ConversationPlaceholder() }
}

/** Vedle Stahování: kde se zpráva se souborem ukáže a jak ji otevřít. */
private val DownloadsDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) {
        ConversationPlaceholder(
            icon = Res.drawable.download_24dp,
            title = Res.string.downloads_placeholder_title,
            text = Res.string.downloads_placeholder_text,
        )
    }
}
