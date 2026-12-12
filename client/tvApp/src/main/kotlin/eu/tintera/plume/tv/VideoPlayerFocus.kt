package eu.tintera.plume.tv

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import co.touchlab.kermit.Logger
import kotlinx.coroutines.delay

private val logger = Logger.withTag("TvVideo")

/** Kolikrát po snímcích si přehrávač zkusí vzít fokus, než přejde na [FOCUS_RETRY_MS]. */
private const val INITIAL_FOCUS_ATTEMPTS = 10
private const val FOCUS_RETRY_MS = 500L

/**
 * Box přehrávače jako cíl fokusu. Klávesy bere jen on (`onPreviewKeyEvent` nad ním), takže
 * fokus z něj nesmí utéct: obrazovka POD přehrávačem (konverzace, feed) zůstává v kompozici
 * a fokus brát smí. Skupina fokusu ho ven nepustí — `onExit` zruší i výslovné `requestFocus`
 * jinam (ověřeno ve zdrojích Compose 1.12, `performCustomClearFocus`); zmenšený přehrávač ho
 * pouští, aplikace pod ním se dá procházet.
 *
 * `hasFocus`, ne `isFocused`: tlačítko v řadě akcí je potomek boxu a fokus na něm je pořád
 * fokus přehrávače — jinak by si ho pojistka ([PlayerFocusGuard]) vzala zpátky.
 */
fun Modifier.playerFocusTarget(playback: TvVideoPlayback, ui: PlayerUiState): Modifier = this
    .focusProperties { onExit = { if (!playback.minimized) cancelFocusChange() } }
    .focusGroup()
    .focusRequester(playback.focus)
    .onFocusChanged { ui.focused = it.hasFocus }
    .focusable()

/**
 * Pojistka fokusu přehrávače — jedno místo pro celé sledování, i když se videa ve frontě střídají
 * (box s fokusem zůstává, viz [TvVideoPlayback]).
 *
 * - **Fokus se bere, dokud ho přehrávač nemá — i když ho ještě nikdy neměl.** Na Shieldu se po
 *   odpočtu dalšího videa přehrávač přestal ovládat: tehdy to byla nová instance, která si o fokus
 *   řekla jednou, a pojistka se zapínala až po prvním fokusu. Napřed několik pokusů po snímcích,
 *   pak každou půlvteřinu; selhání i ztráta se hlásí (Crashlytics).
 * - **Řada akcí**: otevřená dostane fokus na první tlačítko (až je složené), zavřená ho vrátí boxu.
 * - **Dialogy (kvalita, kapitoly, popisek) jsou vlastní okna** a zmenšený přehrávač fokus pouští —
 *   tehdy se nic nebere.
 */
@Composable
fun PlayerFocusGuard(playback: TvVideoPlayback, ui: PlayerUiState, firstAction: FocusRequester) {
    var everFocused by remember { mutableStateOf(false) }
    var lossReported by remember { mutableStateOf(false) }
    val minimized = playback.minimized
    LaunchedEffect(ui.actionsOpen) {
        if (ui.actionsOpen) {
            withFrameNanos { }
            runCatching { firstAction.requestFocus() }
        } else if (everFocused && !minimized) {
            runCatching { playback.focus.requestFocus() }
        }
    }
    LaunchedEffect(ui.focused, ui.dialogOpen, minimized) {
        if (ui.focused) {
            everFocused = true
            return@LaunchedEffect
        }
        if (ui.dialogOpen || minimized) return@LaunchedEffect
        val videoId = playback.current?.video?.fileId
        if (everFocused && !lossReported) {
            lossReported = true
            logger.e(IllegalStateException("Přehrávač na televizi ztratil fokus")) {
                "Video $videoId: přehrávač ztratil fokus (fáze=${playback.engine?.state?.value?.phase}, ovládání=${playback.session?.state?.value?.controlsVisible}), beru ho zpátky."
            }
        }
        var attempt = 0
        while (true) {
            if (runCatching { playback.focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            attempt++
            if (attempt == INITIAL_FOCUS_ATTEMPTS && !everFocused) {
                logger.e(IllegalStateException("Přehrávač na televizi nedostal fokus")) {
                    "Video $videoId: přehrávač nedostal fokus ani po $attempt pokusech, zkouším dál."
                }
            }
            if (attempt < INITIAL_FOCUS_ATTEMPTS) withFrameNanos { } else delay(FOCUS_RETRY_MS)
        }
    }
    // Ztratí-li fokus celé okno (systémový panel, cizí okno), klávesy do aplikace nechodí vůbec;
    // aspoň stopa v záznamu, ať se to od úniku fokusu uvnitř aplikace pozná.
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (!windowFocused && !ui.dialogOpen) logger.w { "Video ${playback.current?.video?.fileId}: okno aplikace ztratilo fokus." }
    }
}
