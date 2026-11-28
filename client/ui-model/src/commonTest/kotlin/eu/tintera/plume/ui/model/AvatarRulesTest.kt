package eu.tintera.plume.ui.model

import kotlin.test.Test
import kotlin.test.assertEquals

class AvatarRulesTest {

    @Test
    fun dveIniciályZPrvníchDvouSlov() {
        assertEquals("GC", avatarInitials("GFN Catalog - Updates"))
        assertEquals("JN", avatarInitials("jana novák"))
    }

    @Test
    fun jednoSlovoDáJednuIniciálu() {
        assertEquals("P", avatarInitials("Plume"))
    }

    @Test
    fun emojiAInterpunkceSePřeskakují() {
        assertEquals("NK", avatarInitials("🎉 Nová kapela"))
        assertEquals("A", avatarInitials("— Alfa"))
        assertEquals("2D", avatarInitials("«2024» Dovolená"))
    }

    @Test
    fun názevBezPísmeneDáOtazník() {
        assertEquals("?", avatarInitials(""))
        assertEquals("?", avatarInitials("   "))
        assertEquals("?", avatarInitials("🎉🎉"))
    }

    @Test
    fun tónJeStabilníAOdpovídáTelefonu() {
        // Stejný výpočet jako dřív telefon: hashCode id modulo čtyři tóny.
        assertEquals(AvatarTone.entries[0], avatarTone(0))
        assertEquals(AvatarTone.Secondary, avatarTone(1))
        assertEquals(AvatarTone.Error, avatarTone(3))
        assertEquals(avatarTone(-1001234567890), avatarTone(-1001234567890))
        val id = 777000L
        assertEquals(AvatarTone.entries[id.hashCode() % 4], avatarTone(id))
    }
}
