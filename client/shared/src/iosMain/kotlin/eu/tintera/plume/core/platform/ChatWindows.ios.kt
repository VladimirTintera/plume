package eu.tintera.plume.core.platform

import eu.tintera.plume.core.accounts.AccountSlot

actual val chatWindowsSupported: Boolean = false

actual fun openChatWindow(slot: AccountSlot, chatId: Long) = Unit
