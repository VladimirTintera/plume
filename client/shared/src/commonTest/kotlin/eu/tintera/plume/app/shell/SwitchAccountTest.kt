package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.SavedTopicsRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Přepnutí účtu ve spojeném chatu (`ChatsEntryScope.switchAccount`): `switchedTo`
 * a `switchSavedTopicsBelow` z `ChatsStack.kt`. Dokud byly soukromé v `AppShell`, test na ně nebyl;
 * na zařízení chce přepnutí dva přihlášené účty.
 */
class SwitchAccountTest {

    private val first = AccountSlot.Primary
    private val second = AccountSlot("a1b2")

    @Test
    fun spolecnaSkupinaZustaneNaZpraveBezSkokuAVeSveVetvi() {
        val route = ConversationRoute(first, chatId = 10, messageId = 5, archive = true)

        val switched = route.switchedTo(second, chatId = 10, position = 42)

        assertEquals(ConversationRoute(second, chatId = 10, restoreMessageId = 42, archive = true), switched)
    }

    @Test
    fun jineIdZahodiTemaUlozenychZprav() {
        val route = ConversationRoute(first, chatId = 1, savedTopicId = 7)

        assertEquals(null, route.switchedTo(second, chatId = 2, position = null).savedTopicId)
        assertEquals(7, route.switchedTo(second, chatId = 1, position = null).savedTopicId)
    }

    @Test
    fun temaUlozenychZpravVymeniSeznamTematPodNimAOdejde() {
        val topic = ConversationRoute(first, chatId = 1, savedTopicId = 7)
        val stack = mutableListOf<NavKey>(ChatsRoute, SavedTopicsRoute(first, chatId = 1), topic)

        assertTrue(stack.switchSavedTopicsBelow(topic, second, chatId = 2))

        assertEquals(listOf<NavKey>(ChatsRoute, SavedTopicsRoute(second, chatId = 2)), stack)
    }

    @Test
    fun bezSeznamuTematPodTematemSeVymeniJenKonverzace() {
        val topic = ConversationRoute(first, chatId = 1, savedTopicId = 7)
        val stack = mutableListOf<NavKey>(ChatsRoute, topic)

        assertFalse(stack.switchSavedTopicsBelow(topic, second, chatId = 2))
        assertEquals(listOf<NavKey>(ChatsRoute, topic), stack)
    }
}
