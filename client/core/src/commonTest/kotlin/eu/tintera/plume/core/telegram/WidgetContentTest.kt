package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.MessageWidget
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.content_widget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** HTML widget ve zprávě (TDLib 1.8.70): převod do domény a jeho popis slovy. */
class WidgetContentTest {

    private fun widget(caption: String = "", publicData: String = "", chatData: String = "", widgetId: Long = 0) = MessageWidget(
        width = 0,
        height = 240,
        html = "<p>Hlasuj</p>",
        publicData = publicData,
        chatData = chatData,
        widgetId = widgetId,
        caption = FormattedText(caption, arrayOf()),
        showCaptionAboveMedia = true,
        isCopy = false,
        canSendQueries = true,
        canSendBackgroundQueries = false,
    )

    @Test
    fun prazdnyStavJeNull() {
        val chatWidget = widget().toChatWidget()
        assertNull(chatWidget.publicData)
        assertNull(chatWidget.chatData)
        assertFalse(chatWidget.isShared)
        assertTrue(chatWidget.captionAbove)
        assertEquals(240, chatWidget.height)
    }

    @Test
    fun sdilenyWidgetMaId() {
        val chatWidget = widget(publicData = "{\"v\":1}", widgetId = 42).toChatWidget()
        assertTrue(chatWidget.isShared)
        assertEquals("{\"v\":1}", chatWidget.publicData)
    }

    @Test
    fun nahledJePopisekNeboSlovoWidget() {
        assertEquals(UiText(Res.string.content_widget), widget().previewTextOrNull(isOutgoing = false, isChannelPost = false))
        assertEquals(UiText.Raw("Anketa o obědě"), widget(caption = "Anketa o obědě").previewTextOrNull(isOutgoing = false, isChannelPost = false))
    }
}
