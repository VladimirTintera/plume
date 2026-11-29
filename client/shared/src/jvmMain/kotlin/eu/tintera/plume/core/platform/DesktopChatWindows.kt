package eu.tintera.plume.core.platform

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.accounts.AccountSlot
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.awt.Rectangle
import java.io.File
import java.util.Properties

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
 * - **Okna se pamatují mezi spuštěními** (`chat-windows.properties` v datech aplikace, vedle polohy
 *   hlavního okna): které chaty, kde a jak velká. Okno zavřené uživatelem se zapomene, okna otevřená
 *   při ukončení aplikace se po dalším spuštění vrátí ([restore]). Poloha se ověří proti dnešním
 *   monitorům stejně jako u hlavního okna (`DesktopWindowBounds.fitted`).
 * - **Ukládá se až po [restore]**: dřív by prázdný seznam přepsal okna z minula, kdyby aplikace
 *   skončila dřív, než je hlavní okno poprvé vidět (spuštění schovaně do oznamovací oblasti).
 */
object DesktopChatWindows {

    private val logger = Logger.withTag("DesktopChatWindows")

    private val _open = MutableStateFlow<List<ChatWindow>>(emptyList())
    val open: StateFlow<List<ChatWindow>> = _open.asStateFlow()

    private val _focusRequests = MutableSharedFlow<ChatWindow>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Okno, které se má vytáhnout dopředu (otevřené podruhé). */
    val focusRequests: SharedFlow<ChatWindow> = _focusRequests.asSharedFlow()

    /** Poloha a velikost oken (bez rozšíření o boční sloupec); jen u oken, která se už pohnula nebo obnovila. */
    private val bounds = HashMap<ChatWindow, SavedWindowBounds>()

    @Volatile private var restored = false

    /** Soubor se seznamem; v testech jiný. */
    internal var file: File = File(desktopDataDirectory, FILE_NAME)

    fun open(slot: AccountSlot, chatId: Long) {
        val window = ChatWindow(slot, chatId)
        var added = false
        _open.update { current ->
            if (window in current) current else (current + window).also { added = true }
        }
        if (added) persist() else _focusRequests.tryEmit(window)
    }

    fun close(window: ChatWindow) {
        _open.update { it - window }
        synchronized(bounds) { bounds.remove(window) }
        persist()
    }

    /** Kde má okno [window] stát a jak má být velké; `null` = kam ho dá systém, výchozí velikost. */
    fun boundsOf(window: ChatWindow): SavedWindowBounds? = synchronized(bounds) { bounds[window] }

    /** Okno se přesunulo nebo změnilo velikost (volá ho okno se zpožděním, jako hlavní okno). */
    fun setBounds(window: ChatWindow, saved: SavedWindowBounds) {
        if (window !in _open.value) return
        synchronized(bounds) { bounds[window] = saved }
        persist()
    }

    /**
     * Vrátí okna z minulého spuštění. Volá ho vstupní bod, až je hlavní okno poprvé vidět; podruhé
     * nic nedělá. Okna otevřená mezitím zůstanou a obnovená se přidají za ně.
     */
    fun restore(screens: List<Rectangle> = runCatching { DesktopWindowBounds.screenBounds() }.getOrDefault(emptyList())) {
        if (restored) return
        restored = true
        val saved = runCatching { file.takeIf { it.isFile }?.reader()?.use { reader -> Properties().apply { load(reader) } } }
            .onFailure { logger.w(it) { "Okna s chatem z minula se nepodařilo přečíst." } }
            .getOrNull()
            ?.let(::parse)
            .orEmpty()
        synchronized(bounds) {
            saved.forEach { (window, position) -> if (position != null) bounds[window] = DesktopWindowBounds.fitted(position, screens) }
        }
        _open.update { current -> current + saved.map { it.first }.filterNot { it in current } }
        if (saved.isNotEmpty()) logger.i { "Obnovená okna s chatem: ${saved.size}" }
    }

    private fun persist() {
        if (!restored) return
        val snapshot = _open.value
        val positions = synchronized(bounds) { HashMap(bounds) }
        runCatching {
            file.parentFile?.mkdirs()
            file.writer().use { writer -> serialize(snapshot, positions).store(writer, null) }
        }.onFailure { logger.w(it) { "Okna s chatem se nepodařilo uložit." } }
    }

    internal fun parse(properties: Properties): List<Pair<ChatWindow, SavedWindowBounds?>> {
        val count = properties.getProperty(KEY_COUNT)?.toIntOrNull() ?: return emptyList()
        return (0 until count).mapNotNull { index ->
            val slot = properties.getProperty("$index.$KEY_SLOT")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val chatId = properties.getProperty("$index.$KEY_CHAT")?.toLongOrNull() ?: return@mapNotNull null
            val window = runCatching { ChatWindow(AccountSlot(slot), chatId) }.getOrNull() ?: return@mapNotNull null
            val width = properties.getProperty("$index.$KEY_WIDTH")?.toIntOrNull()
            val height = properties.getProperty("$index.$KEY_HEIGHT")?.toIntOrNull()
            val position = if (width != null && height != null) {
                SavedWindowBounds(
                    x = properties.getProperty("$index.$KEY_X")?.toIntOrNull(),
                    y = properties.getProperty("$index.$KEY_Y")?.toIntOrNull(),
                    width = width,
                    height = height,
                    maximized = false,
                )
            } else {
                null
            }
            window to position
        }.distinctBy { it.first }
    }

    internal fun serialize(windows: List<ChatWindow>, positions: Map<ChatWindow, SavedWindowBounds>): Properties = Properties().apply {
        setProperty(KEY_COUNT, windows.size.toString())
        windows.forEachIndexed { index, window ->
            setProperty("$index.$KEY_SLOT", window.slot.id)
            setProperty("$index.$KEY_CHAT", window.chatId.toString())
            positions[window]?.let { position ->
                position.x?.let { setProperty("$index.$KEY_X", it.toString()) }
                position.y?.let { setProperty("$index.$KEY_Y", it.toString()) }
                setProperty("$index.$KEY_WIDTH", position.width.toString())
                setProperty("$index.$KEY_HEIGHT", position.height.toString())
            }
        }
    }

    /** Jen pro testy: zapomene stav, jako by aplikace právě startovala. */
    internal fun resetForTest(file: File) {
        this.file = file
        restored = false
        _open.value = emptyList()
        synchronized(bounds) { bounds.clear() }
    }

    private const val FILE_NAME = "chat-windows.properties"
    private const val KEY_COUNT = "count"
    private const val KEY_SLOT = "slot"
    private const val KEY_CHAT = "chat"
    private const val KEY_X = "x"
    private const val KEY_Y = "y"
    private const val KEY_WIDTH = "width"
    private const val KEY_HEIGHT = "height"
}
