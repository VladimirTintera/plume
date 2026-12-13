package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.DownloadsRoute
import eu.tintera.plume.core.navigation.LockedChatsRoute
import eu.tintera.plume.core.navigation.MyQrCodeRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val slot = AccountSlot.Primary

/** Který seznam rozhoduje o jednom panelu na široké ploše — viz `shownListReport`. */
class EmptyListPanesTest {

    private fun panes(vararg reports: Pair<NavKey, Boolean>) = EmptyListPanes().apply {
        reports.forEach { (route, nothing) -> report(route, nothing) }
    }

    @Test
    fun prazdnySeznamNavrchuDostaneCelouPlochu() {
        val panes = panes(LockedChatsRoute(slot) to true)
        val stack = listOf<NavKey>(ChatsRoute, LockedChatsRoute(slot))

        assertEquals(true, stack.shownListReport(panes::reported))
    }

    @Test
    fun neprazdnySeznamZustavaVeDvou() {
        val panes = panes(DownloadsRoute to false)
        val stack = listOf<NavKey>(ChatsRoute, DownloadsRoute)

        assertEquals(false, stack.shownListReport(panes::reported))
    }

    @Test
    fun konverzacePodSeznamemNevadi() {
        // Regrese: vedle Zamčených chatů nad konverzací hlavního seznamu stojí placeholder,
        // ne ta konverzace — prázdný seznam má dostat celou plochu.
        val panes = panes(LockedChatsRoute(slot) to true)
        val stack = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, chatId = 1), LockedChatsRoute(slot))

        assertEquals(true, stack.shownListReport(panes::reported))
    }

    @Test
    fun konverzaceNadSeznamemRozvrzeniNeprestavi() {
        val panes = panes(LockedChatsRoute(slot) to true)
        val stack = listOf<NavKey>(ChatsRoute, LockedChatsRoute(slot), ConversationRoute(slot, chatId = 1))

        assertEquals(false, stack.shownListReport(panes::reported))
    }

    @Test
    fun sheetNavrchuSeNepocita() {
        val panes = panes(DownloadsRoute to true)
        val stack = listOf<NavKey>(ChatsRoute, DownloadsRoute, MyQrCodeRoute)

        assertEquals(true, stack.shownListReport(panes::reported))
    }

    @Test
    fun seznamChatuNadHlasicimSeznamemRozhodujeSam() {
        // Archiv nad Stahováním: vidět je archiv a ten se čte z repository.
        val panes = panes(DownloadsRoute to true)
        val stack = listOf<NavKey>(ChatsRoute, DownloadsRoute, ArchiveRoute)

        assertNull(stack.shownListReport(panes::reported))
    }

    @Test
    fun seznamKteryJesteNehlasilNerozhoduje() {
        val stack = listOf<NavKey>(ChatsRoute, LockedChatsRoute(slot))

        assertNull(stack.shownListReport(EmptyListPanes()::reported))
    }

    @Test
    fun hlaseniZmizeleObrazovkySeZapomene() {
        val panes = panes(DownloadsRoute to true)
        panes.retain(listOf(ChatsRoute))

        assertNull(panes.reported(DownloadsRoute))
    }
}
