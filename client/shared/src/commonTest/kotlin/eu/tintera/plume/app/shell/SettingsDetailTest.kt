package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.EditProfileRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.OwnedStickerSetRoute
import eu.tintera.plume.core.navigation.SettingsRoute
import eu.tintera.plume.core.navigation.SettingsSection
import eu.tintera.plume.core.navigation.SettingsSectionRoute
import eu.tintera.plume.core.navigation.StickerSetsRoute
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Výměna detailu Nastavení ([replaceSettingsDetail]): jiná sekce nebo úprava profilu zavře vše,
 * co leželo nad starou. Dřív se mazalo podle vyjmenovaného seznamu podstránek a vlastní sada
 * samolepek ani prohlížeč fotek profilu v něm nebyly — po přepnutí sekce zůstaly viset nad novou.
 */
class SettingsDetailTest {

    private val slot = AccountSlot.Primary
    private val chats = SettingsSectionRoute(SettingsSection.Chats)
    private val privacy = SettingsSectionRoute(SettingsSection.Privacy)

    @Test
    fun jinaSekceZavreVlastniSaduSamolepek() {
        val stack = mutableListOf<NavKey>(SettingsRoute, chats, StickerSetsRoute, OwnedStickerSetRoute(slot, setId = 3))

        stack.replaceSettingsDetail(privacy)

        assertEquals(listOf<NavKey>(SettingsRoute, privacy), stack)
    }

    @Test
    fun jinaSekceZavreProhlizecFotekProfilu() {
        val stack = mutableListOf<NavKey>(SettingsRoute, EditProfileRoute, MediaRoute(slot, chatId = 1, messageId = 0L, profilePhotos = true))

        stack.replaceSettingsDetail(privacy)

        assertEquals(listOf<NavKey>(SettingsRoute, privacy), stack)
    }

    /** Ťuknutí na otevřenou sekci bez podstránky nic nezmění. */
    @Test
    fun tataSekceBezPodstrankyNicNezmeni() {
        val stack = mutableListOf<NavKey>(SettingsRoute, chats)

        stack.replaceSettingsDetail(chats)

        assertEquals(listOf<NavKey>(SettingsRoute, chats), stack)
    }
}
