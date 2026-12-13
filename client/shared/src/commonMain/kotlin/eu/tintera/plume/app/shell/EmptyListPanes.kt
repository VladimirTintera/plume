package eu.tintera.plume.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.adaptive.LocalNothingToPick
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.telegram.ChatListState
import eu.tintera.plume.core.telegram.ChatRepository
import org.koin.compose.koinInject

/**
 * Seznamové panely, ze kterých podle jejich vlastního hlášení není co vybrat
 * ([eu.tintera.plume.core.adaptive.ReportNothingToPick]): Zamčené chaty, Přehled kanálů, Hovory,
 * Stahování, Komunity. Seznam chatů a archiv to vědí z repository a nehlásí ([rememberNothingToPick]).
 */
@Stable
internal class EmptyListPanes {
    private val reports = mutableStateMapOf<NavKey, Boolean>()

    fun report(route: NavKey, nothing: Boolean) {
        reports[route] = nothing
    }

    /** Co seznam [route] naposled ohlásil; `null`, když o sobě nehlásí (nebo ještě nestihl). */
    fun reported(route: NavKey): Boolean? = reports[route]

    /** Zapomene hlášení obrazovek, které už v zásobníku nejsou (vrátí-li se, ohlásí se znovu). */
    fun retain(stack: List<NavKey>) {
        val kept = stack.toSet()
        reports.keys.filterNot { it in kept }.forEach { reports.remove(it) }
    }
}

/**
 * Dá obsahu položky v roli seznamu ([listRoute] z metadat) adresu pro hlášení
 * ([LocalNothingToPick]). Routa jde přes metadata: `NavEntry` klíč ven nedává a obrazovky
 * se tak nemusí o hlášení starat jinak než jedním voláním v obsahu.
 */
@Composable
internal fun rememberEmptyListPanesDecorator(panes: EmptyListPanes): NavEntryDecorator<NavKey> = remember(panes) {
    NavEntryDecorator { entry ->
        val route = entry.listRoute
        if (route == null) {
            entry.Content()
        } else {
            val report = remember(route) { { nothing: Boolean -> panes.report(route, nothing) } }
            CompositionLocalProvider(LocalNothingToPick provides report) { entry.Content() }
        }
    }
}

private const val LIST_ROUTE_KEY = "eu.tintera.plume.listRoute"

/** Metadata položky v roli seznamu: její routa, ať jí dekorátor dá adresu pro hlášení. */
internal fun listRouteMetadata(route: NavKey): Map<String, Any> = mapOf(LIST_ROUTE_KEY to route)

private val NavEntry<*>.listRoute: NavKey? get() = metadata[LIST_ROUTE_KEY] as? NavKey

/**
 * Hlášení seznamu, který je vlevo vidět, pokud o sobě hlásí sám; `null`, když je vidět seznam
 * chatů nebo archiv (ty se čtou z repository).
 *
 * Vidět je POSLEDNÍ seznam v zásobníku (jako u `shownChatFolder`). Prázdný je jen tehdy, když
 * nad ním nic neleží: konverzace otevřená z něj by na jednom panelu zůstala sama a rozvržení by
 * se přestavělo pod rukama. Konverzace POD ním (Zamčené chaty otevřené nad chatem hlavního
 * seznamu) nevadí — vpravo vedle něj stojí placeholder, ne ona.
 */
internal fun List<NavKey>.shownListReport(reported: (NavKey) -> Boolean?): Boolean? {
    val stack = withoutSheets()
    val shown = stack.lastOrNull { it == ChatsRoute || it == ArchiveRoute || reported(it) != null } ?: return null
    val nothing = reported(shown) ?: return null
    return nothing && shown == stack.last()
}

/**
 * Výjimka z „na široké ploše jsou dva panely VŽDYCKY": seznam, ze kterého není co vybrat.
 *
 * Prázdný archiv (nebo prázdný hlavní seznam) vedle placeholderu „vyber chat vlevo" by byly dva
 * prázdné stavy vedle sebe a ten pravý by radil něco, co udělat nejde. Scéna proto přejde na
 * jeden panel a prázdný stav seznamu dostane celou plochu. Počítá se jen se seznamem, který je
 * vidět, a jen bez otevřené konverzace. Načítání prázdné není — jinak by se rozvržení přepínalo
 * tam a zpátky, než seznam dorazí.
 *
 * - **Seznam chatů a archiv** se čtou z repository (`shownChatFolder`); otevřená konverzace se
 *   hledá jen v TÉ větvi, jejíž seznam je vidět — viz `hasOpenConversation`.
 * - **Ostatní seznamy z menu účtu** to, že jsou prázdné, hlásí samy ([EmptyListPanes], [shownListReport]).
 */
@Composable
internal fun rememberNothingToPick(inChats: Boolean, chatsStack: List<NavKey>, emptyListPanes: EmptyListPanes): Boolean {
    val chatRepository = koinInject<ChatRepository>()
    val shownFolder = chatsStack.shownChatFolder()
    val shownList by remember(shownFolder) { chatRepository.chats(shownFolder) }.collectAsStateWithLifecycle()
    if (!inChats) return false
    chatsStack.shownListReport(emptyListPanes::reported)?.let { return it }
    return !chatsStack.hasOpenConversation(shownFolder) &&
        (shownList as? ChatListState.Ready)?.chats?.isEmpty() == true
}
