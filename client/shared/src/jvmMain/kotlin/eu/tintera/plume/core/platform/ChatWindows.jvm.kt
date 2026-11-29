package eu.tintera.plume.core.platform

import eu.tintera.plume.core.accounts.AccountSlot

actual val chatWindowsSupported: Boolean = true

actual fun openChatWindow(slot: AccountSlot, chatId: Long) = DesktopChatWindows.open(slot, chatId)
