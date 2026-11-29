package eu.tintera.plume.core.platform

import eu.tintera.plume.core.accounts.AccountSlot
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopChatWindowsTest {

    private val slot = AccountSlot("test")

    private val file = kotlin.io.path.createTempFile("chat-windows", ".properties").toFile()

    @AfterTest
    fun cleanUp() {
        // Zpátky do stavu „neobnoveno": bez toho by další test zapisoval do skutečných dat aplikace.
        DesktopChatWindows.resetForTest(file)
        file.delete()
        DesktopWindow.setExtraWindow("a", null)
        DesktopWindow.setExtraWindow("b", null)
        DesktopWindow.setShown(true)
        DesktopWindow.setFocused(false)
    }

    @Test
    fun sameChatOpensOnceAndIsBroughtToFront() = runTest {
        DesktopChatWindows.open(slot, 1)
        val focus = async { DesktopChatWindows.focusRequests.first() }
        yield()
        DesktopChatWindows.open(slot, 1)
        DesktopChatWindows.open(slot, 2)
        assertEquals(listOf(ChatWindow(slot, 1), ChatWindow(slot, 2)), DesktopChatWindows.open.value)
        assertEquals(ChatWindow(slot, 1), focus.await(), "druhé otevření okno jen vytáhne")
        DesktopChatWindows.close(ChatWindow(slot, 1))
        assertEquals(listOf(ChatWindow(slot, 2)), DesktopChatWindows.open.value)
    }

    @Test
    fun anyVisibleWindowKeepsAppInForeground() {
        DesktopWindow.setShown(false)
        DesktopWindow.setFocused(false)
        assertFalse(DesktopWindow.shown.value)
        DesktopWindow.setExtraWindow("a", true to true)
        assertTrue(DesktopWindow.shown.value, "okno s chatem je vidět, i když hlavní je schované")
        assertTrue(DesktopWindow.focused.value)
        DesktopWindow.setExtraWindow("b", true to false)
        DesktopWindow.setExtraWindow("a", null)
        assertTrue(DesktopWindow.shown.value)
        assertFalse(DesktopWindow.focused.value)
        DesktopWindow.setExtraWindow("b", false to false)
        assertFalse(DesktopWindow.shown.value, "minimalizované okno s chatem aplikaci v popředí nedrží")
    }

    @Test
    fun windowsSurviveRestart() {
        DesktopChatWindows.resetForTest(file)
        DesktopChatWindows.restore(screens = emptyList())
        DesktopChatWindows.open(slot, 1)
        DesktopChatWindows.open(slot, 2)
        DesktopChatWindows.setBounds(ChatWindow(slot, 1), SavedWindowBounds(x = 100, y = 120, width = 500, height = 700, maximized = false))
        DesktopChatWindows.close(ChatWindow(slot, 2))

        // „Restart": nový stav, týž soubor.
        DesktopChatWindows.resetForTest(file)
        DesktopChatWindows.restore(screens = listOf(java.awt.Rectangle(0, 0, 1920, 1080)))
        assertEquals(listOf(ChatWindow(slot, 1)), DesktopChatWindows.open.value, "zavřené okno se zapomene")
        assertEquals(SavedWindowBounds(100, 120, 500, 700, false), DesktopChatWindows.boundsOf(ChatWindow(slot, 1)))
    }

    @Test
    fun nothingIsOverwrittenBeforeRestore() {
        DesktopChatWindows.resetForTest(file)
        file.writeText("count=1\n0.slot=test\n0.chat=7\n")
        DesktopChatWindows.open(slot, 9)
        DesktopChatWindows.close(ChatWindow(slot, 9))
        assertTrue("0.chat=7" in file.readText(), "před obnovou se soubor nepřepisuje")
        DesktopChatWindows.restore(screens = emptyList())
        assertEquals(listOf(ChatWindow(slot, 7)), DesktopChatWindows.open.value)
        assertEquals(null, DesktopChatWindows.boundsOf(ChatWindow(slot, 7)), "bez uložené velikosti rozhodne systém")
    }

    @Test
    fun brokenEntriesAreSkipped() {
        val properties = java.util.Properties().apply {
            setProperty("count", "3")
            setProperty("0.slot", "test")
            setProperty("0.chat", "nečíslo")
            setProperty("1.slot", "test")
            setProperty("1.chat", "5")
            setProperty("1.width", "400")
        }
        assertEquals(listOf(ChatWindow(slot, 5) to null), DesktopChatWindows.parse(properties), "bez výšky není velikost")
    }
}
