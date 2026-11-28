package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ForwardOrigin
import eu.tintera.plume.core.telegram.GiftKind
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Druh bloku pro zprávu. Telefon to má navíc pokryté přes bloky (`ConversationItemsTest`); tady
 * jde o samotné pravidlo, které berou i televize a hodinky.
 */
class MessageKindTest {

    private val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 2, width = 1080, height = 1920)
    private val sticker = MessageMedia.Sticker(
        stickerFileId = 1, setId = 5L, fileId = 1, animationFileId = null, thumbnailFileId = null, width = 512, height = 512, emoji = "🙂",
    )
    private val note = MessageMedia.VideoNote(fileId = 1, thumbnailFileId = null, durationSeconds = 5, sizeBytes = 1000, isViewed = false)
    private val origin = ForwardOrigin.User(userId = 5, name = "Jana")
    private val preview = LinkPreview(
        url = "https://example.com", siteName = "Example", title = "Titulek", description = null,
        photo = null, largePhoto = false, showAboveText = false,
    )

    @Test
    fun servisníOznámeníADárek() {
        assertEquals(MessageKind.Service, messageKind(testMessage(1).copy(isService = true)))
        val gift = MessageMedia.Gift(kind = GiftKind.RefundedUpgrade, sticker = null, text = "", senderName = null, receiverName = null)
        assertEquals(MessageKind.GiftNotice, messageKind(testMessage(1).copy(isService = true, media = gift)))
    }

    @Test
    fun párEmojiJeVelkéBezBubliny() {
        assertEquals(MessageKind.LargeEmoji(2), messageKind(testMessage(1, text = "👍🙂", emojiOnlyCount = 2)))
        // Nad stropem je to odstavec, ne gesto.
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "👍👍👍👍", emojiOnlyCount = 4)))
        // Citace je údaj navíc — vynutí bublinu.
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "👍", emojiOnlyCount = 1).copy(replyToMessageId = 9)))
        // Text, ve kterém TDLib emoji jako celý text nenašla, je bublina.
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "👍")))
    }

    @Test
    fun fotkaJeNaPloše() {
        assertEquals(MessageKind.BareMedia, messageKind(testMessage(1, text = "").copy(media = photo)))
        // Přeposlaná taky: značku nese hlavička karty, bublinu nepotřebuje.
        assertEquals(MessageKind.BareMedia, messageKind(testMessage(1, text = "").copy(media = photo, forwardOrigin = origin)))
        // S náhledem odkazu zůstává v bublině.
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "odkaz").copy(media = photo, linkPreview = preview)))
    }

    @Test
    fun albumZEmojiJePořádAlbum() {
        val album = listOf(
            testMessage(1, text = "🙂", album = 3, emojiOnlyCount = 1).copy(media = photo),
            testMessage(2, text = "", album = 3).copy(media = photo),
        )
        assertEquals(MessageKind.BareMedia, messageKind(album[0], album))
    }

    @Test
    fun náhledOdkazuBezPřílohyJeKarta() {
        assertEquals(MessageKind.LinkPreviewCard, messageKind(testMessage(1, text = "odkaz").copy(linkPreview = preview)))
        // S citací ne: karta by se s citací přela o hlavní obsah.
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "odkaz").copy(linkPreview = preview, replyToMessageId = 9)))
    }

    @Test
    fun koleckoASamolepkaBezBublinyJenBezÚdajeNavíc() {
        assertEquals(MessageKind.VideoNote, messageKind(testMessage(1, text = "").copy(media = note)))
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "").copy(media = note, replyToMessageId = 9)))
        assertEquals(MessageKind.Sticker, messageKind(testMessage(1, text = "").copy(media = sticker)))
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "").copy(media = sticker, forwardOrigin = origin)))
    }

    @Test
    fun citaceKořeneVláknaBublinuNevynutí() {
        // Ve vlákně komentářů odpovídá kořeni skoro každý komentář; jeho citace se nekreslí.
        assertEquals(MessageKind.Sticker, messageKind(testMessage(1, text = "").copy(media = sticker, replyToMessageId = 50), threadRootId = 50))
    }

    @Test
    fun obyčejnýTextJeBublina() {
        assertEquals(MessageKind.Bubble, messageKind(testMessage(1, text = "ahoj")))
    }
}
