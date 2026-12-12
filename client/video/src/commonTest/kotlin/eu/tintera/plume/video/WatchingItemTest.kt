package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.continue_watching_progress
import eu.tintera.plume.resources.sender_you
import kotlin.test.Test
import kotlin.test.assertEquals

/** Co ukáže karta rozkoukaného videa na telefonu i televizi (název, odesílatel, průběh). */
class WatchingItemTest {
    private fun item(
        caption: String = "",
        entities: List<MessageEntity> = emptyList(),
        fileName: String? = null,
        outgoing: Boolean = false,
        sender: String? = null,
        durationSeconds: Int = 600,
    ) = WatchingItem(
        position = VideoPosition("k", positionMs = 42_000, durationMs = 3_728_000),
        source = VideoSource(accountId = 1, chatId = 2, messageId = 3),
        chatTitle = "Kanál",
        isOutgoing = outgoing,
        senderName = sender,
        video = MessageMedia.Video(fileId = 1, thumbnailFileId = null, width = 1, height = 1, durationSeconds = durationSeconds, fileName = fileName),
        caption = caption,
        captionEntities = entities,
    )

    @Test
    fun titleIsTheCaptionOnOneLineWithMaskedSpoiler() {
        val caption = "Díl 3\n\nTajný konec"
        val spoiler = MessageEntity(offset = 7, length = 5, type = MessageEntityType.Spoiler)
        assertEquals("Díl 3 ▒▒▒▒▒ konec", item(caption, listOf(spoiler)).title)
    }

    @Test
    fun titleFallsBackToAMeaningfulFileName() {
        assertEquals("Přednáška 3", item(fileName = "Přednáška 3.mp4").title)
        assertEquals("", item(fileName = "VID_20261129_183512.mp4").title, "vygenerované jméno o videu nic neříká")
    }

    @Test
    fun detailsSaySenderAndProgress() {
        val progress = UiText(Res.string.continue_watching_progress, "0:42", "10:00")
        assertEquals(listOf(UiText(Res.string.sender_you), progress), item(outgoing = true, sender = "Jana").details)
        assertEquals(listOf(UiText.Raw("Jana"), progress), item(sender = "Jana").details)
        assertEquals(listOf(progress), item(sender = " ").details, "kanál jméno nenese, řekne ho název chatu")
    }

    @Test
    fun progressFallsBackToTheRememberedLength() {
        val progress = UiText(Res.string.continue_watching_progress, "0:42", "1:02:08")
        assertEquals(listOf(progress), item(durationSeconds = 0).details)
    }
}
