package eu.tintera.plume.core.platform

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Most mezi oknem aplikace (`:client:desktopApp`) a platformní vrstvou ve sdíleném modulu.
 * Okno vzniká až ve vstupním bodu, kdežto notifikace a jejich proklik žijí tady.
 */
object DesktopWindow {

    private val _focused = MutableStateFlow(false)

    /**
     * Některé okno aplikace má fokus — uživatel se dívá do Plume. Hlavní okno zapisuje vstupní bod
     * ([setFocused]), okna s chatem každé za sebe ([setExtraWindow]).
     */
    val focused: StateFlow<Boolean> = _focused.asStateFlow()

    private var mainFocused = false
    private var mainShown = true

    /** Okna s chatem (`DesktopChatWindows`): id → (vidět, fokus). */
    private val extraWindows = HashMap<String, Pair<Boolean, Boolean>>()

    fun setFocused(focused: Boolean) = synchronized(this) {
        mainFocused = focused
        recompute()
    }

    /**
     * Stav okna s chatem [id]: je vidět ([shown]) a má fokus ([focused]). `null` = okno zaniklo.
     * Aplikace je v popředí, když je vidět aspoň jedno okno, ať hlavní, nebo okno s chatem —
     * jinak by se v okně s chatem nehlásilo přečtení, když je hlavní okno schované.
     */
    fun setExtraWindow(id: String, state: Pair<Boolean, Boolean>?) = synchronized(this) {
        if (state == null) extraWindows.remove(id) else extraWindows[id] = state
        recompute()
    }

    private fun recompute() {
        _focused.value = mainFocused || extraWindows.values.any { it.second }
        _shown.value = mainShown || extraWindows.values.any { it.first }
    }

    /**
     * Okno aplikace pro to, co se váže k jeho tlačítku na hlavním panelu ([DesktopTaskbar]).
     * Zapisuje vstupní bod, `null` když okno není.
     */
    private val _window = MutableStateFlow<java.awt.Window?>(null)

    val window: StateFlow<java.awt.Window?> = _window.asStateFlow()

    val awtWindow: java.awt.Window? get() = _window.value

    fun attach(window: java.awt.Window?) {
        _window.value = window
    }

    private val _shown = MutableStateFlow(true)

    /**
     * Okno je na obrazovce — ne schované (Dock, oznamovací oblast) ani minimalizované. Podle toho
     * je aplikace v popředí ([eu.tintera.plume.core.connectivity.AppForeground]). Zapisuje
     * vstupní bod.
     */
    val shown: StateFlow<Boolean> = _shown.asStateFlow()

    fun setShown(shown: Boolean) = synchronized(this) {
        mainShown = shown
        recompute()
    }

    private val _fullscreen = MutableStateFlow(false)

    /** Okno je přes celou obrazovku. Zapisuje vstupní bod podle `WindowState.placement`. */
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    fun setFullscreen(fullscreen: Boolean) {
        _fullscreen.value = fullscreen
    }

    private val _fullscreenRequests =
        MutableSharedFlow<Boolean>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Žádosti o celou obrazovku a návrat z ní (video v prohlížeči). Vyřizuje vstupní bod. */
    val fullscreenRequests: SharedFlow<Boolean> = _fullscreenRequests.asSharedFlow()

    fun requestFullscreen(on: Boolean) {
        _fullscreenRequests.tryEmit(on)
    }

    private val _activations = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Žádosti o vytažení okna dopředu (klik na notifikaci). Vyřizuje vstupní bod. */
    val activations: SharedFlow<Unit> = _activations.asSharedFlow()

    fun activate() {
        _activations.tryEmit(Unit)
    }
}
