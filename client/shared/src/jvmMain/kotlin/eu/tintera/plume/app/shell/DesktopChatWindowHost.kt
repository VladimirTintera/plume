package eu.tintera.plume.app.shell

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import eu.tintera.plume.core.platform.DesktopOs
import eu.tintera.plume.core.platform.desktopOs
import eu.tintera.plume.core.ui.DesktopMenuBar
import eu.tintera.plume.core.ui.KeyboardShortcut
import eu.tintera.plume.core.ui.KeyboardShortcuts
import eu.tintera.plume.core.ui.LocalKeyboardShortcuts
import eu.tintera.plume.core.ui.rememberDesktopShortcutHandler
import eu.tintera.plume.core.ui.UiScaled
import eu.tintera.plume.features.conversation.ConversationSearchRequests
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import eu.tintera.plume.core.platform.LocalInChatWindow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import eu.tintera.plume.AppRoot
import eu.tintera.plume.core.accounts.AccountScope
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.navigation.ChatOpenRequests
import eu.tintera.plume.core.platform.ChatWindow
import eu.tintera.plume.core.platform.DesktopChatWindows
import eu.tintera.plume.core.platform.DesktopDevMark
import eu.tintera.plume.core.platform.DesktopTitleBar
import eu.tintera.plume.core.platform.DesktopWindow
import eu.tintera.plume.features.profile.rememberChatTitle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import eu.tintera.plume.core.platform.SavedWindowBounds
import kotlin.math.roundToInt
import org.koin.compose.koinInject
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener

/**
 * Okna s chatem (desktop, [DesktopChatWindows]): každé otevřené je samostatné okno vedle hlavního.
 * Skládá se v `application {}` vstupního bodu, vedle hlavního okna a okénka hovoru.
 *
 * **V okně je [BubbleShell]**, tatáž jedna konverzace s prohlížečem médií jako v bublině na Androidu,
 * jen s bočním panelem: profil a vlákno komentářů kanálu se otevřou vedle konverzace a okno se
 * o panel roztáhne (po zavření zase zúží).
 * Druhý `AppShell` by si s hlavním oknem přebíral navigační požadavky (`ChatOpenRequests`, zkratky),
 * které jsou na proces. Co do konverzace nepatří (přeposlání, jiný chat, úprava, mini aplikace),
 * otevře hlavní okno ([ChatOpenRequests] a [DesktopWindow.activate]).
 *
 * **Okno má vlastní [AppRoot]** (`mainWindow = false`): motiv a zámek aplikace — zamčená aplikace
 * zakryje i okno s chatem —, ale bez přihlašování dalšího účtu a dialogů od Telegramu, ty jsou
 * v hlavním okně.
 */
@Composable
fun DesktopChatWindowHost(icon: Painter?) {
    // `collectAsState`, ne `…WithLifecycle`: v `application {}` lifecycle není (viz „Okno mimo hlavní").
    val windows by DesktopChatWindows.open.collectAsState()
    windows.forEach { chat -> key(chat.id) { ChatWindowFrame(chat, icon) } }
}

@OptIn(FlowPreview::class)
@Composable
private fun ChatWindowFrame(chat: ChatWindow, icon: Painter?) {
    // Kde okno bylo minule (DesktopChatWindows pamatuje okna mezi spuštěními), jinak kam ho dá systém.
    val saved = remember(chat) { DesktopChatWindows.boundsOf(chat) }
    val state = rememberWindowState(
        position = saved?.x?.let { x -> saved.y?.let { y -> WindowPosition(x.dp, y.dp) } } ?: WindowPosition.PlatformDefault,
        size = DpSize((saved?.width ?: WIDTH).dp, (saved?.height ?: HEIGHT).dp),
    )
    var title by remember { mutableStateOf(APP_NAME) }
    // O kolik se okno roztáhlo kvůli bočnímu panelu; po zavření panelu se o tolik zase zúží.
    var widenedBy by remember { mutableStateOf(0.dp) }
    val onSidePanel: (Boolean) -> Unit = { open ->
        val floating = state.placement == WindowPlacement.Floating
        if (open && widenedBy == 0.dp && floating) {
            widenedBy = BUBBLE_SIDE_WIDTH
            state.size = DpSize(state.size.width + widenedBy, state.size.height)
        } else if (!open && widenedBy > 0.dp) {
            if (floating) state.size = DpSize((state.size.width - widenedBy).coerceAtLeast(WIDTH.dp), state.size.height)
            widenedBy = 0.dp
        }
    }
    val close = { DesktopChatWindows.close(chat) }
    // Vlastní zkratky okna: jen ty, které v jedné konverzaci dávají smysl. Společné (z Koinu) by
    // ⌥⌘I přepnul panel i v hlavním okně; přepínání chatů a sbalení seznamu tu nemá co dělat.
    val windowShortcuts = remember { KeyboardShortcuts(accepted = { it in CHAT_WINDOW_SHORTCUTS }) }
    val shortcutHandler = rememberDesktopShortcutHandler(windowShortcuts)
    Window(
        onCloseRequest = close,
        // ⌘W / Ctrl+W zavře okno jako v ostatních aplikacích; zbytek jde na zkratky okna.
        onPreviewKeyEvent = { event ->
            if (event.isCloseWindow()) {
                close()
                true
            } else {
                shortcutHandler(event)
            }
        },
        title = DesktopDevMark.name(title),
        icon = icon,
        state = state,
    ) {
        // Poloha a velikost se ukládají se zpožděním (tah oknem pošle desítky změn), bez rozšíření
        // o boční sloupec — po dalším spuštění je sloupec zavřený.
        LaunchedEffect(chat) {
            snapshotFlow { Triple(state.placement, state.position, state.size) to widenedBy }
                .filter { (window, _) -> window.first == WindowPlacement.Floating && window.second is WindowPosition.Absolute && !state.isMinimized }
                .debounce(BOUNDS_SAVE_DELAY_MS)
                .collect { (window, widened) ->
                    val (_, position, size) = window
                    val absolute = position as? WindowPosition.Absolute ?: return@collect
                    DesktopChatWindows.setBounds(
                        chat,
                        SavedWindowBounds(
                            x = absolute.x.value.roundToInt(),
                            y = absolute.y.value.roundToInt(),
                            width = (size.width - widened).value.roundToInt().coerceAtLeast(WIDTH),
                            height = size.height.value.roundToInt(),
                            maximized = false,
                        ),
                    )
                }
        }
        // Druhé otevření téhož chatu: okno dopředu, i minimalizované.
        LaunchedEffect(chat) {
            DesktopChatWindows.focusRequests.filter { it == chat }.collect {
                state.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
        }
        // Popředí aplikace a oznámení počítají i s tímhle oknem (DesktopWindow.setExtraWindow).
        DisposableEffect(window) {
            val report = { DesktopWindow.setExtraWindow(chat.id, !state.isMinimized to window.isFocused) }
            val listener = object : WindowFocusListener {
                override fun windowGainedFocus(event: WindowEvent) = report()

                override fun windowLostFocus(event: WindowEvent) = report()
            }
            window.addWindowFocusListener(listener)
            report()
            onDispose {
                window.removeWindowFocusListener(listener)
                DesktopWindow.setExtraWindow(chat.id, null)
            }
        }
        LaunchedEffect(window) {
            snapshotFlow { state.isMinimized }.collect { DesktopWindow.setExtraWindow(chat.id, !it to window.isFocused) }
        }
        // Nabídka „Chaty" v liště macOS patří oknu, které má fokus: bez ní by s oknem s chatem vpředu
        // z lišty zmizela. Ukazuje jen zkratky, které okno bere.
        DesktopMenuBar(windowShortcuts)
        UiScaled { DesktopTitleBar.Content(window) {
            AppRoot(mainWindow = false) {
                val accounts = koinInject<Accounts>()
                val account = accounts.find(chat.slot)
                if (account == null) {
                    // Účet se mezitím odhlásil: okno nemá co ukázat.
                    LaunchedEffect(Unit) { close() }
                    return@AppRoot
                }
                val openRequests = koinInject<ChatOpenRequests>()
                AccountScope(account) {
                    val chatTitle = rememberChatTitle(chat.chatId)
                    LaunchedEffect(chatTitle) { if (chatTitle.isNotBlank()) title = chatTitle }
                    // ⌘F hledá v konverzaci okna; ⌘K vytáhne hlavní okno s hledáním v chatech.
                    // Panel profilu (⌥⌘I) obslouží přepínač v hlavičce sám (`LocalKeyboardShortcuts`).
                    val searchRequests = koinInject<ConversationSearchRequests>()
                    val mainShortcuts = koinInject<KeyboardShortcuts>()
                    LaunchedEffect(windowShortcuts) {
                        windowShortcuts.shortcuts.collect { shortcut ->
                            when (shortcut) {
                                KeyboardShortcut.SearchInChat -> searchRequests.request(chat.chatId)
                                KeyboardShortcut.SearchChats -> {
                                    DesktopWindow.activate()
                                    mainShortcuts.trigger(KeyboardShortcut.SearchChats)
                                }
                                else -> Unit
                            }
                        }
                    }
                }
                // Konverzace a boční sloupec kreslí scéna panelů s kartami (`PaneCard`), jako zadokovaný
                // chat v hlavním okně: hlavička v řádku se semafory a místo pro tlačítka okna zařídí karta.
                // „Otevřít v novém okně" se v okně s chatem nenabízí (LocalInChatWindow).
                CompositionLocalProvider(LocalInChatWindow provides true, LocalKeyboardShortcuts provides windowShortcuts) {
                    BubbleShell(
                        slot = chat.slot,
                        chatId = chat.chatId,
                        onOpenInApp = { chatId ->
                            openRequests.request(chat.slot, chatId)
                            DesktopWindow.activate()
                        },
                        // Zavírá se tlačítkem okna; šipka zpět by vedla do ničeho.
                        onClose = close,
                        showBack = false,
                        // Profil a komentáře kanálu vedle konverzace, jako v hlavním okně.
                        sidePanel = true,
                        onSidePanel = onSidePanel,
                    )
                }
            }
        } }
    }
}

/** Jméno aplikace, než se načte název chatu; nepřekládá se. */
private const val APP_NAME = "Plume"
private const val WIDTH = 480
private const val HEIGHT = 760
private const val BOUNDS_SAVE_DELAY_MS = 500L

/** Zkratky, které okno s chatem bere; ostatní klávesy jdou dál. */
private val CHAT_WINDOW_SHORTCUTS = setOf(KeyboardShortcut.SearchChats, KeyboardShortcut.SearchInChat, KeyboardShortcut.ToggleProfilePane)

/** ⌘W na macOS, Ctrl+W jinde — zavřít okno. */
private fun KeyEvent.isCloseWindow(): Boolean {
    if (type != KeyEventType.KeyDown || key != Key.W || isAltPressed || isShiftPressed) return false
    return if (desktopOs == DesktopOs.MacOs) isMetaPressed && !isCtrlPressed else isCtrlPressed && !isMetaPressed
}
