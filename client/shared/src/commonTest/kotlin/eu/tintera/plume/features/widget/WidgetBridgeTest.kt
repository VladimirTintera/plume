package eu.tintera.plume.features.widget

import eu.tintera.plume.core.telegram.ChatWidget
import eu.tintera.plume.core.telegram.WidgetErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetBridgeTest {

    private var time = 1_000_000L

    private fun widget(
        canSendQueries: Boolean = true,
        canSendBackgroundQueries: Boolean = false,
        isShared: Boolean = false,
    ) = ChatWidget(
        html = "<p>x</p>",
        width = 0,
        height = 0,
        publicData = null,
        chatData = null,
        widgetId = if (isShared) 42L else 0L,
        captionAbove = false,
        canSendQueries = canSendQueries,
        canSendBackgroundQueries = canSendBackgroundQueries,
    )

    private fun bridge(
        widget: ChatWidget = widget(),
        chatType: WidgetChatType? = WidgetChatType.Private,
        isForward: Boolean = false,
    ) = WidgetBridge(widget, chatType, isForward, now = { time })

    private fun request(id: Int = 1, data: String = "vote:1", wallet: Boolean = false) =
        """{"t":"request","id":$id,"data":"$data","wallet":$wallet}"""

    /** `setResizeAnchor` jde aplikaci; nárok gest podle `touch-action` taky (bez ťuknutí, nic nedělá). */
    @Test
    fun kotvaANarokGest() {
        val bridge = bridge()
        assertEquals(WidgetCommand.ResizeAnchor(bottom = true), bridge.handle("""{"t":"anchor","bottom":true}"""))
        assertEquals(WidgetCommand.ResizeAnchor(bottom = false), bridge.handle("""{"t":"anchor","bottom":false}"""))
        assertEquals(WidgetCommand.Gesture(horizontal = true, hold = true), bridge.handle("""{"t":"gesture","h":true,"hold":true}"""))
        assertEquals(WidgetCommand.Gesture(horizontal = false, hold = false), bridge.handle("""{"t":"gesture"}"""))
    }

    @Test
    fun dotazPoTuknutiProjde() {
        val bridge = bridge()
        bridge.onTap()
        assertEquals(WidgetCommand.Request(1, "vote:1"), bridge.handle(request()))
    }

    @Test
    fun dotazBezTuknutiBezPovoleniPozadiNeprojde() {
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), bridge().handle(request()))
    }

    @Test
    fun staleTuknutiNeplati() {
        val bridge = bridge()
        bridge.onTap()
        time += WidgetBridge.TAP_WINDOW_MS + 1
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), bridge.handle(request()))
    }

    @Test
    fun jednoTuknutiOdemkneJedinyHovor() {
        val bridge = bridge()
        bridge.onTap()
        assertTrue(bridge.handle("""{"t":"copy","text":"abc"}""") is WidgetCommand.CopyText)
        assertNull(bridge.handle("""{"t":"copy","text":"abc"}"""))
    }

    @Test
    fun druhyDotazBehemPrvnihoJeBusy() {
        val bridge = bridge()
        bridge.onTap()
        bridge.handle(request(id = 1))
        bridge.onTap()
        assertEquals(WidgetCommand.Reject(2, WidgetErrorCode.BUSY), bridge.handle(request(id = 2)))
        bridge.requestFinished()
        assertEquals(WidgetCommand.Request(3, "vote:1"), bridge.handle(request(id = 3)))
    }

    @Test
    fun dotazNaPozadiJenVSoukromemChatuANejvysJednouZaPetVterin() {
        val bridge = bridge(widget(canSendBackgroundQueries = true))
        assertEquals(WidgetCommand.Request(1, "vote:1"), bridge.handle(request(id = 1)))
        bridge.requestFinished()
        time += 4_000
        assertEquals(WidgetCommand.Reject(2, WidgetErrorCode.NOT_ALLOWED), bridge.handle(request(id = 2)))
        time += 1_000
        assertEquals(WidgetCommand.Request(3, "vote:1"), bridge.handle(request(id = 3)))

        val group = bridge(widget(canSendBackgroundQueries = true), chatType = WidgetChatType.Supergroup)
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), group.handle(request()))
        val forward = bridge(widget(canSendBackgroundQueries = true, isShared = true), isForward = true)
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), forward.handle(request()))
    }

    @Test
    fun widgetBezDotazuSeNeptaANiPoTuknuti() {
        val bridge = bridge(widget(canSendQueries = false))
        bridge.onTap()
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), bridge.handle(request()))
    }

    @Test
    fun preposlanyStatickyWidgetSeNepta() {
        val static = bridge(isForward = true)
        static.onTap()
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), static.handle(request()))
        val shared = bridge(widget(isShared = true), chatType = null, isForward = true)
        shared.onTap()
        assertEquals(WidgetCommand.Request(1, "vote:1"), shared.handle(request()))
    }

    @Test
    fun penezenkaSeOdmita() {
        val bridge = bridge()
        bridge.onTap()
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), bridge.handle(request(wallet = true)))
    }

    @Test
    fun dataNadSedesatCtyriBajtuNeprojdou() {
        val bridge = bridge()
        bridge.onTap()
        // 33 dvoubajtových znaků = 66 bajtů.
        assertEquals(WidgetCommand.Reject(1, WidgetErrorCode.NOT_ALLOWED), bridge.handle(request(data = "č".repeat(33))))
    }

    @Test
    fun odkazyPodleBotApi() {
        assertTrue(isAllowedLink("https://example.com/a?b#c"))
        assertFalse(isAllowedLink("http://example.com"))
        assertFalse(isAllowedLink("https://user:pass@example.com"))
        assertFalse(isAllowedLink("https://t.me/durov"))
        assertFalse(isAllowedLink("https://TELEGRAM.me./x"))
        assertFalse(isAllowedLink("https://example.com/" + "a".repeat(300)))
        assertTrue(isWidgetTelegramLink("https://t.me/durov"))
        assertFalse(isWidgetTelegramLink("https://t.me.evil.com/x"))
    }

    @Test
    fun odkazBezTuknutiNeprojde() {
        val bridge = bridge()
        assertNull(bridge.handle("""{"t":"link","url":"https://example.com"}"""))
        bridge.onTap()
        assertEquals(WidgetCommand.OpenLink("https://example.com"), bridge.handle("""{"t":"link","url":"https://example.com"}"""))
    }

    @Test
    fun haptikaNejvysDesetZaVterinu() {
        val bridge = bridge()
        val impact = """{"t":"haptic","kind":"impact","style":"light"}"""
        repeat(10) { assertEquals(WidgetCommand.Haptic(WidgetHaptic.Light), bridge.handle(impact)) }
        assertNull(bridge.handle(impact))
        time += 1_000
        assertEquals(WidgetCommand.Haptic(WidgetHaptic.Light), bridge.handle(impact))
        assertNull(bridge.handle("""{"t":"haptic","kind":"impact","style":"loud"}"""))
    }

    @Test
    fun sledovaniStavuJenUSdilenehoWidgetu() {
        assertNull(bridge().handle("""{"t":"watch","on":true}"""))
        assertEquals(WidgetCommand.WatchPublicData(true), bridge(widget(isShared = true)).handle("""{"t":"watch","on":true}"""))
    }

    @Test
    fun nesmyslSeZahodi() {
        val bridge = bridge()
        assertNull(bridge.handle("not json"))
        assertNull(bridge.handle("""{"t":"unknown"}"""))
        assertNull(bridge.handle("""{"t":"request","data":"x"}"""))
    }

    @Test
    fun odpovedDelsiNezKilobajtJeInvalidAnswer() {
        assertEquals(errorPayload(1, WidgetErrorCode.INVALID_ANSWER), answerPayload(1, "x".repeat(1025)))
        assertEquals("answer", answerPayload(1, "ok")["t"].toString().trim('"'))
    }

    @Test
    fun dorucenaZpravaNeukonciSkript() {
        val script = deliver(statePayload(publicData = "</script><b>", chatData = null))
        assertFalse("</script>" in script)
    }
}
