package eu.tintera.plume.features.widget

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WidgetDocumentTest {

    private val theme = widgetTheme(
        WidgetColors(
            background = Color(0xFF112233),
            content = Color.White,
            accent = Color(0xFFABCDEF),
            inset = Color(0xFF223344),
            error = Color.Red,
        ),
        dark = true,
        fontSizeSp = 16f,
    )

    private fun init(publicData: String? = null) = WidgetInit(
        theme = theme,
        publicData = publicData,
        chatData = null,
        chatType = WidgetChatType.Private,
        isForward = false,
        viewer = null,
        active = true,
    )

    @Test
    fun nasDoctypeJePrvniABotuvZmizi() {
        val document = widgetDocument("  <!DOCTYPE html><html><body>Ahoj</body></html>", init())
        assertTrue(document.startsWith("<!DOCTYPE html>"))
        assertEquals(1, Regex("<!doctype", RegexOption.IGNORE_CASE).findAll(document).count())
        assertTrue(document.endsWith("<html><body>Ahoj</body></html>"))
    }

    @Test
    fun cspZaviraSitPredKodemBota() {
        val document = widgetDocument("<script>fetch('https://x')</script>", init())
        val csp = document.indexOf("Content-Security-Policy")
        assertTrue(csp in 0 until document.indexOf("fetch("))
        assertTrue("connect-src 'none'" in WIDGET_CSP && "default-src 'none'" in WIDGET_CSP)
    }

    @Test
    fun stavSUkoncenimSkriptuDokumentNerozbije() {
        val document = widgetDocument("<p>x</p>", init(publicData = "</script><img src=x>"))
        // Jediné ukončení našeho skriptu; data ho ukončit nesmí.
        assertEquals(1, Regex("</script>").findAll(document).count())
    }

    @Test
    fun motivJeZBublinyVeFormatuBotApi() {
        assertEquals("#112233", theme.params["bg_color"])
        assertEquals("#ffffff", theme.params["text_color"])
        assertEquals("#abcdef", theme.params["button_color"])
        assertEquals("#112233", theme.vars["--tg-theme-bg-color"])
        assertEquals("16px", theme.vars["--tg-text-font-size"])
        assertEquals("dark", theme.colorScheme)
        assertFalse(theme.params.values.any { it.length != 7 || !it.startsWith("#") })
    }

    @Test
    fun originJeNaUcetChatAZpravu() {
        assertEquals("https://w5-cn100-m7.widget.plume.invalid", widgetOrigin(5, -100, 7))
    }

    @Test
    fun vyskaJeVMezichBotApi() {
        assertEquals(50, widgetHeight(10, null).value.toInt())
        assertEquals(600, widgetHeight(0, 2000).value.toInt())
        assertEquals(120, widgetHeight(0, null).value.toInt())
        assertEquals(300, widgetHeight(300, 80).value.toInt())
    }
}
