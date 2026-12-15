package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.adaptive.PaneInfo
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.EditChatRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private val slot = AccountSlot.Primary

/**
 * Konverzace jako vrstva ([ConversationRoute.layer], odkaz z úpravy bota na BotFathera): boční
 * panel pod ní ji nenásleduje ([followProfile]) a šipka zpět zavře jen ji ([closeConversation]),
 * takže se uživatel vrátí do úpravy i s rozepsaným obsahem.
 */
class LayerConversationTest {

    private val paneOf: (NavKey) -> PaneInfo? = { key ->
        when (key) {
            ChatsRoute -> PaneInfo(PaneRole.List, Unit)
            is ConversationRoute -> PaneInfo(PaneRole.Detail, Unit)
            is ChatProfileRoute, is EditChatRoute -> PaneInfo(PaneRole.Extra, Unit)
            else -> null
        }
    }

    private val bot = ConversationRoute(slot, 1)
    private val editing = listOf<NavKey>(ChatsRoute, bot, ChatProfileRoute(slot, 1), EditChatRoute(slot, 1))
    private val botFather = ConversationRoute(slot, 2, layer = true)

    @Test
    fun upravaPodVrstvouZustane() {
        val stack = (editing + botFather).toMutableList()
        assertFalse(stack.followProfile(paneOf))
        assertEquals(editing + botFather, stack)
    }

    @Test
    fun zminkaZeVrstvyPrevezmeJenPanelNadVrstvou() {
        val mention = ConversationRoute(slot, 3)
        val stack = (editing + botFather + ChatProfileRoute(slot, 2) + mention).toMutableList()
        stack.followProfile(paneOf)
        assertEquals(editing + botFather + mention + ChatProfileRoute(slot, 3), stack)
    }

    @Test
    fun sipkaZpetVedleSeznamuZavreJenVrstvu() {
        val stack = (editing + botFather + ChatProfileRoute(slot, 2)).toMutableList()
        stack.closeConversation(botFather, list = ChatsRoute, sideBySide = true)
        assertEquals(editing, stack)
    }

    @Test
    fun obycejnaKonverzaceUpravuDalVystrida() {
        // Bez příznaku platí dosavadní pravidlo: panel přejde na profil nové konverzace.
        val stack = (editing + ConversationRoute(slot, 2)).toMutableList()
        stack.followProfile(paneOf)
        assertEquals(listOf<NavKey>(ChatsRoute, bot, ConversationRoute(slot, 2), ChatProfileRoute(slot, 2)), stack)
    }
}
