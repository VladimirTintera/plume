package eu.tintera.plume.app.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.adaptive.FullWindowControls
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
import kotlinx.coroutines.flow.filter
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

@Composable
private fun ChatWindowFrame(chat: ChatWindow, icon: Painter?) {
    val state = rememberWindowState(position = WindowPosition.PlatformDefault, size = DpSize(WIDTH.dp, HEIGHT.dp))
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
    Window(
        onCloseRequest = close,
        title = DesktopDevMark.name(title),
        icon = icon,
        state = state,
    ) {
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
        DesktopTitleBar.Content(window) {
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
                }
                // Hlavička v řádku se semafory, jako v hlavním okně: inset titulku se tu zkonzumuje
                // a lišta dostane místo pro tlačítka okna (FullWindowControls). Prohlížeč médií si
                // totéž dělá sám a s tímhle se nepere.
                Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
                    FullWindowControls {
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
            }
        }
    }
}

/** Jméno aplikace, než se načte název chatu; nepřekládá se. */
private const val APP_NAME = "Plume"
private const val WIDTH = 480
private const val HEIGHT = 760
