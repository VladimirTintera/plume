package eu.tintera.plume.app.shell

import eu.tintera.plume.core.accounts.AccountSlot
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.telegram.SharedMediaKind
import eu.tintera.plume.features.profile.ProfileTabRequests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val slot = AccountSlot.Primary

/** „Všechna média" z prohlížeče ([showAllMedia]): kde se profil ukáže a na které záložce. */
class ShowAllMediaTest {

    private val tabs = ProfileTabRequests()

    /** Z konverzace: prohlížeč se zavře a nad konverzaci přibude profil na záložce Média. */
    @Test
    fun zKonverzacePridaProfil() {
        val media = MediaRoute(slot, chatId = 7, messageId = 10)
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7), media)

        val shown = stack.showAllMedia(media)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7), ChatProfileRoute(slot, 7)), stack)
        assertTrue(shown)
    }

    /** Z mřížky v profilu: profil pod prohlížečem už je, žádný druhý nepřibude. */
    @Test
    fun zProfiluSeJenVrati() {
        val media = MediaRoute(slot, chatId = 7, messageId = 10, fromSharedMedia = true)
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7), ChatProfileRoute(slot, 7), media)

        val shown = stack.showAllMedia(media)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7), ChatProfileRoute(slot, 7)), stack)
        assertTrue(shown)
    }

    @Test
    fun archivDostaneArchivniProfil() {
        val media = MediaRoute(slot, chatId = 7, messageId = 10)
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7, archive = true), media)

        val shown = stack.showAllMedia(media)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7, archive = true), ChatProfileRoute(slot, 7, archive = true)), stack)
    }

    /** Prohlížeč, který už v zásobníku není, nic nezmění ani nic nevyžádá. */
    @Test
    fun zavrenyProhlizecNicNemeni() {
        val media = MediaRoute(slot, chatId = 7, messageId = 10)
        val stack = mutableListOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7))

        val shown = stack.showAllMedia(media)

        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 7)), stack)
        assertFalse(shown)
    }

    /** Požadavek vyřídí jen profil téhož chatu. */
    @Test
    fun pozadavekPatriJednomuChatu() {
        tabs.request(7, SharedMediaKind.Media)
        tabs.consume(3)
        assertEquals(7L to SharedMediaKind.Media, tabs.request.value)
        tabs.consume(7)
        assertEquals(null, tabs.request.value)
    }
}
