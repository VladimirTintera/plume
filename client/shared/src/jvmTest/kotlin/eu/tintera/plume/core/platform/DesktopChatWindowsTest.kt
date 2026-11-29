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

    @AfterTest
    fun cleanUp() {
        DesktopChatWindows.open.value.forEach(DesktopChatWindows::close)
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
}
