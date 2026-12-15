package eu.tintera.plume.app.shell

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ChatTarget
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.SettingsRoute
import eu.tintera.plume.core.navigation.TopLevelRoute
import eu.tintera.plume.features.links.ExternalDestination
import kotlin.test.Test
import kotlin.test.assertEquals

private val slot = AccountSlot.Primary

/**
 * Cíl odkazu ([openExternal]): zvenčí nad srovnaný seznam chatů, s `over` (úprava bota →
 * BotFather) nad to, co je otevřené, jako vrstva ([ConversationRoute.layer]).
 */
class ExternalLinkNavigationTest {

    private val editing = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1), ChatProfileRoute(slot, 1), EditChatRoute(slot, 1))

    private fun navigation(chats: List<NavKey>): AppNavigation {
        val stacks = mapOf<TopLevelRoute, NavBackStack<NavKey>>(
            ChatsRoute to NavBackStack<NavKey>().apply { addAll(chats) },
            SettingsRoute to NavBackStack<NavKey>().apply { add(SettingsRoute) },
        )
        return AppNavigation(mutableStateOf<TopLevelRoute>(ChatsRoute), stacks, mutableStateOf(null))
    }

    @Test
    fun odkazZUpravyJdeNadNiJakoVrstva() {
        val navigation = navigation(editing)
        navigation.openExternal(slot, ExternalDestination.Chat(ChatTarget(2)), twoPane = true, over = true)
        assertEquals(editing + ConversationRoute(slot, 2, layer = true), navigation.stack(ChatsRoute).toList())
    }

    @Test
    fun odkazZvenciSrovnaSeznam() {
        val navigation = navigation(editing)
        navigation.openExternal(slot, ExternalDestination.Chat(ChatTarget(2)), twoPane = true)
        assertEquals(listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 2)), navigation.stack(ChatsRoute).toList())
    }

    @Test
    fun vrstvaJdeDoVetveVrcholu() {
        val archived = listOf<NavKey>(ChatsRoute, ConversationRoute(slot, 1, archive = true), EditChatRoute(slot, 1, archive = true))
        val navigation = navigation(archived)
        navigation.openExternal(slot, ExternalDestination.Chat(ChatTarget(2)), twoPane = true, over = true)
        assertEquals(archived + ConversationRoute(slot, 2, archive = true, layer = true), navigation.stack(ChatsRoute).toList())
    }
}
