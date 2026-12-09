package eu.tintera.plume.core.telegram

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Co úprava pošle (`editToSend`) — společné pro telefon a televizi. */
class MessageEditingTest {

    private val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 2, width = 1080, height = 1920)

    @Test
    fun zmenenyTextJdeJakoText() {
        val message = testMessage(1, text = "ahoj", outgoing = true)
        assertEquals(ComposerEdit.Text, editToSend(message, ComposedText("ahoj světe")))
    }

    @Test
    fun bezeZmenyANicSeNeposila() {
        val message = testMessage(1, text = "ahoj", outgoing = true)
        assertNull(editToSend(message, ComposedText("ahoj")))
        assertEquals(ComposerEdit.Text, editToSend(message, ComposedText("ahoj"), optionsChanged = true), "změna náhledu odkazu je změna")
    }

    @Test
    fun prazdnyTextZpravyNePrazdnyPopisekAno() {
        assertNull(editToSend(testMessage(1, text = "ahoj", outgoing = true), ComposedText("")))
        val captioned = testMessage(1, text = "popisek", outgoing = true).copy(media = photo)
        assertEquals(ComposerEdit.Caption, editToSend(captioned, ComposedText("")), "prázdný popisek ho odebere")
    }

    @Test
    fun mediumBezPopiskuJdeDoplnit() {
        val bare = testMessage(1, text = "", outgoing = true).copy(media = photo)
        assertEquals(ComposerEdit.Caption, bare.composerEdit())
        assertEquals(ComposerEdit.Caption, editToSend(bare, ComposedText("nový popisek")))
    }
}
