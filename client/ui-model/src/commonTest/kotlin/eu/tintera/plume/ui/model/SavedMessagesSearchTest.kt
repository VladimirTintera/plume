package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.MessageSearchFilter
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Řádek Uložených zpráv ve výsledcích hledání (`showsSavedMessages`) — telefon, televize i hodinky. */
class SavedMessagesSearchTest {

    /** Bez ohledu na velikost písmen a diakritiku: diktování na hodinkách háčky vynechá. */
    @Test
    fun odpovidaNazvuIBezDiakritiky() {
        assertTrue(showsSavedMessages("ulozene", "Uložené zprávy"))
        assertTrue(showsSavedMessages(" Zprávy ", "Uložené zprávy"))
        assertFalse(showsSavedMessages("jana", "Uložené zprávy"))
    }

    /** Výběr chatu má Uložené zprávy první i bez dotazu. */
    @Test
    fun prazdnyDotazOdpovida() {
        assertTrue(showsSavedMessages("", "Uložené zprávy"))
    }

    /** Zúžení na období, druh obsahu nebo skupiny a kanály chaty vynechá, a s nimi Uložené zprávy. */
    @Test
    fun filtrZpravRadekSchova() {
        assertTrue(showsSavedMessages("ulo", "Uložené zprávy", MessageSearchFilter(chatKind = ChatKind.Private)))
        assertFalse(showsSavedMessages("ulo", "Uložené zprávy", MessageSearchFilter(chatKind = ChatKind.Channel)))
    }
}
