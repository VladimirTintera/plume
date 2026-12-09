package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.MessageMedia
import kotlin.test.Test
import kotlin.test.assertEquals

/** Díly karty odkazu (`linkCardParts`) — telefon, televize i hodinky. */
class LinkCardTest {

    private val photo = MessageMedia.Photo(fileId = 1, thumbnailFileId = null, fullFileId = 1, width = 4, height = 3)

    private fun preview(
        title: String? = "Článek",
        photo: MessageMedia.Photo? = null,
        large: Boolean = false,
        above: Boolean = false,
    ) = LinkPreview(
        url = "https://example.com",
        siteName = "Example",
        title = title,
        description = null,
        photo = photo,
        largePhoto = large,
        showAboveText = above,
    )

    @Test
    fun textObrazekPopis() {
        assertEquals(
            listOf(LinkCardPart.Message, LinkCardPart.Photo, LinkCardPart.Info),
            linkCardParts(preview(photo = photo, large = true)),
        )
    }

    /** Náhled nad textem: obrázek a popis nahoře, text zprávy dole. */
    @Test
    fun nahledNadTextem() {
        assertEquals(
            listOf(LinkCardPart.Photo, LinkCardPart.Info, LinkCardPart.Message),
            linkCardParts(preview(photo = photo, large = true, above = true)),
        )
    }

    /** Hodinky velký obrázek nekreslí: zbude text a popis. */
    @Test
    fun kompaktniBezObrazku() {
        assertEquals(
            listOf(LinkCardPart.Message, LinkCardPart.Info),
            linkCardParts(preview(photo = photo, large = true), largePhoto = false, thumbnail = false),
        )
    }

    /** Jen malý obrázek bez textu popisu: díl popisu ho nese, když ho platforma kreslí. */
    @Test
    fun malyObrazekBezPopisu() {
        val bare = preview(title = null, photo = photo).copy(siteName = null)
        assertEquals(listOf(LinkCardPart.Message, LinkCardPart.Info), linkCardParts(bare))
        assertEquals(listOf(LinkCardPart.Message), linkCardParts(bare, thumbnail = false))
    }
}
