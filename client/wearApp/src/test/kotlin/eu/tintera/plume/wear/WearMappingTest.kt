package eu.tintera.plume.wear

import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Převod zpráv na položky konverzace hodinek a rozhodnutí „ukáže jen telefon". Pravidla samotná
 * testuje `ui-model`; tady jde o to, jak je hodinky skládají (pořadí od nejstarší, předěly,
 * seskupení alb jen u fotek a videí).
 */
class WearMappingTest {

    /** Poledne jednoho dne v UTC — daleko od půlnoci v každém rozumném časovém pásmu. */
    private val day = 86_400 * 20_000 + 43_200

    private fun message(
        id: Long,
        at: Int = day + id.toInt() * 60,
        outgoing: Boolean = false,
        media: MessageMedia? = null,
        album: Long = 0L,
        text: String = "zpráva $id",
    ): ChatMessage = testMessage(id, text = text, outgoing = outgoing, album = album).copy(timestamp = at, media = media)

    private val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 2, width = 100, height = 100)
    private val document = MessageMedia.Document(fileId = 1, fileName = "a.pdf", mimeType = "application/pdf", sizeBytes = 10, thumbnailFileId = null)
    private val gif = MessageMedia.Animation(fileId = 1, thumbnailFileId = null, width = 10, height = 10, sizeBytes = 10)
    private val sticker = MessageMedia.Sticker(
        stickerFileId = 1, setId = 5L, fileId = 1, animationFileId = null, thumbnailFileId = null, width = 512, height = 512, emoji = "🙂",
    )
    private val music = MessageMedia.Audio(
        fileId = 1, title = "Píseň", performer = "Kapela", fileName = "a.mp3", mimeType = "audio/mpeg", durationSeconds = 3, sizeBytes = 10,
    )

    private fun entries(vararg messages: ChatMessage) = conversationEntries(messages.toList(), ZoneId.of("UTC"))

    @Test
    fun předělDneStojíNadPrvníZprávou() {
        val result = entries(message(1), message(2))
        assertIs<ConversationEntry.Day>(result[0])
        assertEquals(listOf(1L, 2L), result.filterIsInstance<ConversationEntry.Message>().map { it.message.id })
    }

    @Test
    fun poHodinovéPauzeČasovýPředěl() {
        val result = entries(message(1, at = day), message(2, at = day + 3_600))
        assertEquals(
            listOf("Day", "Message", "Time", "Message"),
            result.map { it::class.simpleName },
        )
        // Za časovým předělem začíná nový blok.
        val (first, second) = result.filterIsInstance<ConversationEntry.Message>()
        assertFalse(first.joinsNext)
        assertFalse(second.joinsPrevious)
    }

    @Test
    fun albumFotekJeJednaPoložkaSPopiskem() {
        val album = listOf(
            message(1, media = photo, album = 9, text = ""),
            message(2, media = photo, album = 9, text = "popisek"),
            message(3, media = photo, album = 9, text = ""),
        )
        val items = entries(*album.toTypedArray()).filterIsInstance<ConversationEntry.Message>()
        assertEquals(1, items.size)
        assertEquals(listOf(1L, 2L, 3L), items[0].album.map { it.id })
        // Popisek, odpověď a nabídka patří zprávě s popiskem; klíč nejstarší zprávě.
        assertEquals(2L, items[0].message.id)
        assertEquals(1L, items[0].key)
    }

    @Test
    fun albumSouborůSeNeseskupuje() {
        val items = entries(message(1, media = document, album = 9), message(2, media = document, album = 9))
            .filterIsInstance<ConversationEntry.Message>()
        assertEquals(2, items.size)
    }

    @Test
    fun blokAPřečtenoJenUNejnovějšíVlastní() {
        val items = entries(message(1, outgoing = true), message(2, outgoing = true)).filterIsInstance<ConversationEntry.Message>()
        assertTrue(items[0].joinsNext)
        assertTrue(items[1].joinsPrevious)
        assertEquals(listOf(false, true), items.map { it.readBadge })
    }

    @Test
    fun ukážeJenTelefon() {
        assertTrue(message(1, media = gif).phoneOnlyOnWear(null, null))
        assertTrue(message(1, media = music).phoneOnlyOnWear(null, null))
        assertFalse(message(1, media = document).phoneOnlyOnWear(null, null))
        assertFalse(message(1).phoneOnlyOnWear(null, null))
        // Fotku hodinky kreslí, jen když ji ukázat smějí (bez spoileru, citlivého, mizejícího).
        assertFalse(message(1, media = photo).phoneOnlyOnWear(photo, null))
        assertTrue(message(1, media = photo).phoneOnlyOnWear(null, null))
        // Citlivou samolepku hodinky odkrýt neumí.
        assertFalse(message(1, media = sticker).phoneOnlyOnWear(null, null))
        assertTrue(message(1, media = sticker.copy(isSensitive = true)).phoneOnlyOnWear(null, null))
    }
}
