package eu.tintera.plume.core.platform

import eu.tintera.plume.core.accounts.AccountSlot
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Okno s chatem: chat [chatId] účtu [slot]. */
data class ChatWindow(val slot: AccountSlot, val chatId: Long) {
    /** Klíč pro `DesktopWindow.setExtraWindow` a `key` v kompozici. */
    val id: String get() = "${slot.id}:$chatId"
}

/**
 * Otevřená okna s chatem (desktop). Okna skládá vstupní bod (`ChatWindowHost` v `application {}`)
 * podle [open]; tady je jen seznam, ať je jde otevírat odkudkoli (nabídka nad chatem, ⋮ konverzace).
 *
 * - **Jeden chat = jedno okno.** Druhé otevření téhož chatu okno jen vytáhne dopředu ([focusRequests]).
 * - **Okna se mezi spuštěními nepamatují** — po restartu je jen hlavní okno.
 */
object DesktopChatWindows {

    private val _open = MutableStateFlow<List<ChatWindow>>(emptyList())
    val open: StateFlow<List<ChatWindow>> = _open.asStateFlow()

    private val _focusRequests = MutableSharedFlow<ChatWindow>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Okno, které se má vytáhnout dopředu (otevřené podruhé). */
    val focusRequests: SharedFlow<ChatWindow> = _focusRequests.asSharedFlow()

    fun open(slot: AccountSlot, chatId: Long) {
        val window = ChatWindow(slot, chatId)
        var added = false
        _open.update { current ->
            if (window in current) current else (current + window).also { added = true }
        }
        if (!added) _focusRequests.tryEmit(window)
    }

    fun close(window: ChatWindow) {
        _open.update { it - window }
    }
}
