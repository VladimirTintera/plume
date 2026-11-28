package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.testMessage
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_phone_only
import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneOnlyTest {

    @Test
    fun přílohaSePopíšeIKdyžMáZprávaPopisek() {
        val gif = MessageMedia.Animation(fileId = 1, thumbnailFileId = null, width = 10, height = 10, sizeBytes = 100)
        val message = testMessage(1, text = "popisek").copy(media = gif)
        assertEquals(UiText(Res.string.content_phone_only, gif.describeText()), message.phoneOnlyText())
    }

    @Test
    fun zprávaBezPřílohyBereNášPopis() {
        val poll = testMessage(1, text = "").copy(description = UiText.Raw("Anketa: Kam na oběd?"))
        assertEquals(UiText(Res.string.content_phone_only, UiText.Raw("Anketa: Kam na oběd?")), poll.phoneOnlyText())
    }
}
