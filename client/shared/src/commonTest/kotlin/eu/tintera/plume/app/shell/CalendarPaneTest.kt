package eu.tintera.plume.app.shell

import eu.tintera.plume.core.navigation.ChatBranchRoute
import eu.tintera.plume.core.accounts.AccountSlot
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.adaptive.PaneInfo
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import kotlin.test.Test
import kotlin.test.assertEquals

private val slot = AccountSlot.Primary

/**
 * Kalendář zpráv jako třetí panel: otevírá se a zavírá z ⋮ ([toggleCalendar]) a při přepnutí
 * chatu přejde na kalendář nového ([followProfile]), jako profil. Role zrcadlí `AppShell`.
 */
class CalendarPaneTest {

    private val paneOf: (NavKey) -> PaneInfo? = { key ->
        val scene: Any = if ((key as? ChatBranchRoute)?.archive == true) ARCHIVE else Unit
        when (key) {
            ChatsRoute -> PaneInfo(PaneRole.List, Unit)
            is ConversationRoute, is ForumTopicsRoute -> PaneInfo(PaneRole.Detail, scene)
            is ChatProfileRoute, is ChatCalendarRoute -> PaneInfo(PaneRole.Extra, scene)
            ArchiveRoute -> PaneInfo(PaneRole.List, ARCHIVE)
            else -> null
        }
    }

    @Test
    fun jinyChatPrevezmeKalendarNeProfil() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ChatCalendarRoute(slot, 1, anchor = 40), ConversationRoute(slot, 2))
        stack.followProfile(paneOf)
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 2), ChatCalendarRoute(slot, 2)), stack)
    }

    @Test
    fun tematuSkupinyKalendarNepatriPanelSeZavre() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ChatCalendarRoute(slot, 1), ConversationRoute(slot, 2, topicId = 7))
        stack.followProfile(paneOf)
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 2, topicId = 7)), stack)
    }

    @Test
    fun kalendarNahradiOtevrenyProfil() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1), ChatProfileRoute(slot, 1))
        stack.toggleCalendar(ConversationRoute(slot, 1), ChatCalendarRoute(slot, 1, anchor = 9))
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1), ChatCalendarRoute(slot, 1, anchor = 9)), stack)
    }

    @Test
    fun druheOtevreniKalendarZavre() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1), ChatCalendarRoute(slot, 1, anchor = 9))
        stack.toggleCalendar(ConversationRoute(slot, 1), ChatCalendarRoute(slot, 1, anchor = 12))
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1)), stack)
    }

    @Test
    fun vArchivuPrevezmeKalendarJinyArchivniChat() {
        val stack = mutableListOf<NavKey>(
            ChatsRoute, ArchiveRoute, ConversationRoute(slot, 1, archive = true), ChatCalendarRoute(slot, 1, anchor = 4, archive = true),
            ConversationRoute(slot, 2, archive = true),
        )
        stack.followProfile(paneOf)
        assertEquals(
            listOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, 1, archive = true), ConversationRoute(slot, 2, archive = true), ChatCalendarRoute(slot, 2, archive = true)),
            stack,
        )
    }

    @Test
    fun archivniKalendarSeDruhymOtevrenimZavre() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, 1, archive = true), ChatCalendarRoute(slot, 1, anchor = 4, archive = true))
        stack.toggleCalendar(ConversationRoute(slot, 1, archive = true), ChatCalendarRoute(slot, 1, anchor = 8, archive = true))
        assertEquals(listOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, 1, archive = true)), stack)
    }

    @Test
    fun zavreniArchivuZavreIKalendar() {
        val stack = mutableListOf<NavKey>(ChatsRoute, ArchiveRoute, ConversationRoute(slot, 1, archive = true), ChatCalendarRoute(slot, 1, archive = true))
        stack.closeArchive()
        assertEquals(listOf<NavKey>(ChatsRoute), stack)
    }
}

private const val ARCHIVE = "archive"
