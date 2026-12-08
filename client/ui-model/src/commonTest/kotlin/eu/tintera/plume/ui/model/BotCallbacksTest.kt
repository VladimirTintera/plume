package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.BotAnswer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** Tlačítko bota se zpětným voláním (`BotCallbacks`) — telefon i hodinky. */
class BotCallbacksTest {

    @Test
    fun narazJenJednoTlacitkoVCeleKonverzaci() = runTest {
        val answer = CompletableDeferred<Result<BotAnswer>>()
        var sent = 0
        val reported = mutableListOf<BotButtonRef?>()
        val callbacks = BotCallbacks(this, send = { _, _ -> sent++; answer.await() }, onPressing = { reported += it })
        var result: Result<BotCallbackOutcome>? = null
        assertTrue(callbacks.press(BotButtonRef(1, 0, 0), "A") { result = it })
        // Tlačítko u JINÉ zprávy hned potom, ještě než korutina běžela: nic se nepošle.
        assertFalse(callbacks.press(BotButtonRef(2, 0, 0), "B") {})
        assertEquals(BotButtonRef(1, 0, 0), callbacks.pressing.value)
        advanceUntilIdle()
        answer.complete(Result.success(BotAnswer(text = "Hotovo", alert = false, url = "")))
        advanceUntilIdle()
        assertEquals(BotCallbackOutcome(note = "Hotovo"), result?.getOrNull())
        assertEquals(1, sent)
        assertNull(callbacks.pressing.value)
        assertEquals(listOf(BotButtonRef(1, 0, 0), null), reported)
    }

    @Test
    fun odpověďBota() {
        assertEquals(BotCallbackOutcome(alert = "Pozor"), BotAnswer("Pozor", alert = true, url = "").outcome())
        assertEquals(BotCallbackOutcome(), BotAnswer(" ", alert = true, url = "").outcome())
        assertEquals(BotCallbackOutcome(url = "https://hra.cz"), BotAnswer("", alert = false, url = "https://hra.cz").outcome())
    }

    @Test
    fun odkazMimoTelegramSePotvrzuje() {
        assertTrue(botLinkNeedsConfirmation("https://example.com/overit"))
        assertFalse(botLinkNeedsConfirmation("https://t.me/nejaky_bot?start=1"))
    }
}
