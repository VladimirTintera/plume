package eu.tintera.plume.tv

import androidx.compose.foundation.shape.RoundedCornerShape
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Převod zpráv na položky konverzace televize, rozhodnutí „ukáže jen telefon" a tvar bubliny
 * v bloku. Pravidla samotná testuje `ui-model`; tady jde o to, jak je televize skládá (obrácený
 * seznam od nejnovější, předěl dne ZA první zprávou dne, alba jako jedna položka).
 */
class TvMappingTest {

    /** Poledne jednoho dne v UTC — daleko od půlnoci v každém rozumném časovém pásmu. */
    private val day = 86_400 * 20_000 + 43_200

    private fun message(
        id: Long,
        at: Int = day + id.toInt() * 60,
        outgoing: Boolean = false,
        media: MessageMedia? = null,
        album: Long = 0L,
    ): ChatMessage = testMessage(id, outgoing = outgoing, album = album).copy(timestamp = at, media = media)

    private val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 2, width = 100, height = 100)
    private val document = MessageMedia.Document(fileId = 1, fileName = "a.pdf", mimeType = "application/pdf", sizeBytes = 10, thumbnailFileId = null)
    private val gif = MessageMedia.Animation(fileId = 1, thumbnailFileId = null, width = 10, height = 10, sizeBytes = 10)
    private val sticker = MessageMedia.Sticker(
        stickerFileId = 1, setId = 5L, fileId = 1, animationFileId = null, thumbnailFileId = null, width = 512, height = 512, emoji = "🙂",
    )
    private val music = MessageMedia.Audio(
        fileId = 1, title = "Píseň", performer = "Kapela", fileName = "a.mp3", mimeType = "audio/mpeg", durationSeconds = 3, sizeBytes = 10,
    )

    @Test
    fun nejnovějšíNahořeAPředělDneZaPrvníZprávouDne() {
        val result = conversationEntries(listOf(message(1), message(2)), keyOf = { it })
        // Obrácený seznam: index 0 je nejnovější zpráva dole, předěl stojí nad první zprávou dne.
        assertEquals(2L, assertIs<Entry.Message>(result[0]).album.first().id)
        assertEquals(1L, assertIs<Entry.Message>(result[1]).album.first().id)
        assertIs<Entry.Day>(result[2])
    }

    @Test
    fun albumJeJednaPoložkaSKlíčemNejstaršíZprávy() {
        val result = conversationEntries(
            listOf(message(1, media = photo, album = 9), message(2, media = photo, album = 9)),
            keyOf = { it },
        ).filterIsInstance<Entry.Message>()
        assertEquals(1, result.size)
        assertEquals(listOf(1L, 2L), result[0].album.map { it.id })
        assertEquals(1L, result[0].key)
    }

    @Test
    fun blokAPřečteno() {
        val result = conversationEntries(listOf(message(1, outgoing = true), message(2, outgoing = true)), keyOf = { it })
            .filterIsInstance<Entry.Message>()
        // Od nejnovější: novější navazuje na starší, starší na novější.
        assertTrue(result[0].joinsOlder)
        assertTrue(result[1].joinsNewer)
        assertEquals(listOf(true, false), result.map { it.readBadge })
    }

    @Test
    fun ukážeJenTelefon() {
        assertTrue(message(1, media = gif).phoneOnlyOnTv())
        assertTrue(message(1, media = document).phoneOnlyOnTv())
        assertFalse(message(1, media = music).phoneOnlyOnTv())
        assertFalse(message(1, media = MessageMedia.Location(50.0, 14.0)).phoneOnlyOnTv())
        assertFalse(message(1, media = sticker).phoneOnlyOnTv())
        // Citlivou samolepku televize odkrýt neumí.
        assertTrue(message(1, media = sticker.copy(isSensitive = true)).phoneOnlyOnTv())
        assertFalse(message(1).phoneOnlyOnTv())
    }

    @Test
    fun tvarBublinyVBloku() {
        assertEquals(RoundedCornerShape(BUBBLE_CORNER), bubbleShapes(outgoing = false, MessageBlock()).bubble)
        // Odchozí: stažené rohy vpravo, nahoře k starší, dole k novější zprávě.
        assertEquals(
            RoundedCornerShape(BUBBLE_CORNER, JOINED_CORNER, JOINED_CORNER, BUBBLE_CORNER),
            bubbleShapes(outgoing = true, MessageBlock(joinsOlder = true, joinsNewer = true)).bubble,
        )
        // Příchozí: stažený roh vlevo nahoře.
        assertEquals(
            RoundedCornerShape(JOINED_CORNER, BUBBLE_CORNER, BUBBLE_CORNER, BUBBLE_CORNER),
            bubbleShapes(outgoing = false, MessageBlock(joinsOlder = true)).bubble,
        )
    }
}
