package eu.tintera.plume.core.files

import kotlin.test.Test
import kotlin.test.assertEquals

/** Jméno souboru z cizího zdroje (`safeFileName`) — Android, iOS i desktop. */
class SafeFileNameTest {

    @Test
    fun lomítkaNevedouMimoSložku() {
        assertEquals(".._.._.bashrc", safeFileName("../../.bashrc"))
        assertEquals("C__Windows_evil.exe", safeFileName("C:\\Windows\\evil.exe"))
    }

    @Test
    fun znakyNepovolenéVeWindows() {
        assertEquals("Faktura_ leden_.pdf", safeFileName("Faktura: leden?.pdf"))
        assertEquals("a_b", safeFileName("a\u0007b"))
    }

    @Test
    fun tečkyAPrázdnéJménoDostanouNáhradu() {
        assertEquals("file", safeFileName(".."))
        assertEquals("file", safeFileName(" . "))
        assertEquals("zprava", safeFileName("", fallback = "zprava"))
        assertEquals("report", safeFileName("report. "))
    }

    @Test
    fun běžnéJménoZůstává() {
        assertEquals("Dovolená 2026.jpg", safeFileName("Dovolená 2026.jpg"))
    }

    @Test
    fun volnéJménoOdJedničky() {
        val taken = setOf("foto.jpg", "foto (1).jpg")
        assertEquals("foto (2).jpg", uniqueFileName("foto.jpg", taken::contains))
        assertEquals("zprava", uniqueFileName("zprava") { false })
        assertEquals("zprava (1)", uniqueFileName("zprava", setOf("zprava")::contains))
    }
}
