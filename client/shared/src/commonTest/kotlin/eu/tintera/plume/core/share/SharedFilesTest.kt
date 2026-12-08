package eu.tintera.plume.core.share

import eu.tintera.plume.core.ui.PICK_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Kolik sdílených souborů se vezme (`sharedFileLimit`) — Android i iOS. */
class SharedFilesTest {

    @Test
    fun exportChatuJeTxtMeziVíceSoubory() {
        assertTrue(looksLikeChatExport(listOf("WhatsApp Chat.TXT", "IMG-1.jpg")))
        assertFalse(looksLikeChatExport(listOf("poznamky.txt")))
        assertFalse(looksLikeChatExport(listOf("a.jpg", "b.jpg", null)))
    }

    @Test
    fun exportSBezMalaTřemiStySouboryJdeCelý() {
        // .txt až na konci, za stovkou příloh: rozhoduje celé sdílení, ne prvních sto.
        val export = List(250) { "IMG-$it.jpg" } + "chat.txt"
        assertEquals(EXPORT_FILE_LIMIT, sharedFileLimit(export))
        assertEquals(PICK_LIMIT, sharedFileLimit(List(250) { "IMG-$it.jpg" }))
    }
}
