package eu.tintera.plume.app.shell

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.adaptive.PaneCard
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.navigation.CommunitiesRoute
import eu.tintera.plume.core.navigation.DownloadsRoute
import eu.tintera.plume.core.navigation.LockedChatsRoute
import eu.tintera.plume.core.navigation.MyBotsRoute
import eu.tintera.plume.features.conversation.ConversationPlaceholder
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.communities_placeholder_text
import eu.tintera.plume.resources.download_24dp
import eu.tintera.plume.resources.downloads_placeholder_text
import eu.tintera.plume.resources.downloads_placeholder_title
import eu.tintera.plume.resources.group_24dp
import eu.tintera.plume.resources.lock_24dp
import eu.tintera.plume.resources.locked_chats_placeholder_text
import eu.tintera.plume.resources.my_bots_placeholder_text
import eu.tintera.plume.resources.my_bots_placeholder_title
import eu.tintera.plume.resources.smart_toy_24dp

/**
 * Pravý panel scény Chatů bez otevřené konverzace podle seznamu vlevo ([shownList], poslední
 * položka v roli seznamu).
 *
 * Obvykle „vyber chat vlevo". Text o chatu ale nesedí tam, kde vlevo chaty nejsou:
 * - **Stahování**: zprávu se souborem vedle otevře jen „Zobrazit v chatu" nebo ťuknutí na
 *   rozestahovaný soubor (stažený soubor jde do prohlížeče nebo do jiné aplikace).
 * - **Seznam komunit**: napřed se vybírá komunita (detail se otevře ve stejném panelu), chat
 *   až v ní. Detail komunity chaty nabízí, takže má obyčejný placeholder.
 * - **Moji boti**: vlevo jsou boti, ne chaty — vybere se bot (otevře se jako chat) a upravuje se
 *   v jeho profilu.
 * - **Zamčené chaty**: dokud se neodemknou, je vlevo číselník, ne chaty. Text platí před
 *   odemčením i po něm, takže shell stav sezení znát nemusí.
 *
 * Lambdy jsou stálé instance — scéna je porovnává (`PaneSceneSpec`).
 */
internal fun detailPlaceholderFor(shownList: NavKey?): @Composable () -> Unit = when (shownList) {
    DownloadsRoute -> DownloadsDetailPlaceholder
    is CommunitiesRoute -> CommunitiesDetailPlaceholder
    is LockedChatsRoute -> LockedChatsDetailPlaceholder
    is MyBotsRoute -> MyBotsDetailPlaceholder
    else -> ChatDetailPlaceholder
}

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

/** Vedle seznamu komunit: chat se vybírá až v komunitě. */
private val CommunitiesDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) {
        ConversationPlaceholder(icon = Res.drawable.group_24dp, text = Res.string.communities_placeholder_text)
    }
}

/** Vedle Zamčených chatů: napřed odemknout, pak vybrat chat. */
private val LockedChatsDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) {
        ConversationPlaceholder(icon = Res.drawable.lock_24dp, text = Res.string.locked_chats_placeholder_text)
    }
}

/** Vedle Mých botů: vybrat bota; úprava je v jeho profilu. */
private val MyBotsDetailPlaceholder: @Composable () -> Unit = {
    PaneCard(PaneRole.Detail, ownSurface = true, headerOutside = true) {
        ConversationPlaceholder(
            icon = Res.drawable.smart_toy_24dp,
            title = Res.string.my_bots_placeholder_title,
            text = Res.string.my_bots_placeholder_text,
        )
    }
}
