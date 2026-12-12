package eu.tintera.plume.tv

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import eu.tintera.plume.video.ScrubEvent
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoSession

/** Tlačítka médií, která zmenšený přehrávač obsluhuje dál (ostatní klávesy patří aplikaci). */
private val MEDIA_KEYS = setOf(
    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_MEDIA_PLAY, AndroidKeyEvent.KEYCODE_MEDIA_PAUSE,
    AndroidKeyEvent.KEYCODE_MEDIA_NEXT, AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS,
    AndroidKeyEvent.KEYCODE_MEDIA_REWIND, AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
)

private fun isConfirm(key: Int) =
    key == AndroidKeyEvent.KEYCODE_DPAD_CENTER || key == AndroidKeyEvent.KEYCODE_ENTER || key == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER

/**
 * Klávesy ovladače v přehrávači (`onPreviewKeyEvent` boxu s fokusem); `true` = spotřebováno.
 *
 * - OK / Přehrát-Pozastavit přepíná (první OK při schovaném ovládání ho jen ukáže); tlačítka médií
 *   přepínají vždycky — klávesa se tu spotřebuje a `MediaSession` ji už nedostane.
 * - Šipky vlevo a vpravo a číslice posouvají cíl přetáčení (OK skočí, Zpět zruší), tlačítka
 *   přetáčení na ovladači skáčou o 10 s hned (vyhrazená, omylem se nemačkají).
 * - Šipka nahoru otevře výběr kvality, dolů řadu akcí. Další / předchozí na ovladači jdou do fronty.
 * - OK během odpočtu pustí další video, během „Pokračuje od…" pustí video od začátku.
 * - Zmenšený přehrávač bere jen OK (zpátky přes celou obrazovku) a tlačítka médií.
 */
fun handlePlayerKey(event: KeyEvent, playback: TvVideoPlayback, session: VideoSession, ui: PlayerUiState, canChooseQuality: Boolean): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    // Jak to bylo PŘED stiskem: první OK při schovaném ovládání ho jen ukáže.
    val controlsShown = session.state.value.controlsVisible
    session.dispatch(VideoAction.ShowControls)
    val key = event.nativeKeyEvent.keyCode
    if (playback.minimized) {
        when {
            isConfirm(key) -> {
                playback.restore()
                return true
            }
            key !in MEDIA_KEYS -> return false
        }
    }
    // Otevřená řada akcí: šipky do strany a OK patří tlačítkům, nahoru řadu zavře.
    if (ui.actionsOpen) {
        when (key) {
            // Zpět se musí chytit tady, ne v `BackHandler`: s fokusem na tlačítku ho Compose
            // převede na pohyb fokusu ven (`FocusDirection.Exit`, fokus skočil na box přehrávače)
            // a událost spotřebuje dřív, než dojde k aktivitě. Řada pak zůstala otevřená bez fokusu.
            AndroidKeyEvent.KEYCODE_BACK, AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                ui.actionsOpen = false
                return true
            }
            AndroidKeyEvent.KEYCODE_DPAD_DOWN -> return true
            AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
            AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
            -> return false
        }
    }
    if (key == AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS) {
        session.dispatch(VideoAction.Scrub(ScrubEvent.Cancel))
        playback.previous()
        return true
    }
    val upNext = playback.upNext
    // Další video: OK během odpočtu, nebo kdykoli tlačítko „další" na ovladači.
    val queued = upNext.state.value.next ?: playback.current?.next()
    if (key == AndroidKeyEvent.KEYCODE_MEDIA_NEXT && queued != null) {
        playback.next(queued)
        return true
    }
    val state = session.state.value
    // OK potvrdí cíl přetáčení (před „Od začátku" i odpočtem, ty během přetáčení nejsou vidět).
    if (state.scrub != null && isConfirm(key)) {
        session.dispatch(VideoAction.Scrub(ScrubEvent.Commit))
        return true
    }
    if (upNext.state.value.running) {
        if (isConfirm(key)) {
            upNext.playNow()?.let(playback::next)
            return true
        }
        // Cokoli jiného (skok zpět, pauza) odpočet zruší a udělá, co dělá vždycky.
        upNext.cancel()
    }
    if (state.resumedFromMs != null && isConfirm(key)) {
        session.dispatch(VideoAction.FromBeginning)
        return true
    }
    val action: VideoAction? = when (key) {
        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_SPACE ->
            // První OK při schovaném ovládání ho jen ukáže (pozastavené video přepne hned).
            VideoAction.TogglePlay.takeIf { controlsShown || !state.playing }
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> VideoAction.TogglePlay
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> VideoAction.Play
        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> VideoAction.Pause
        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> VideoAction.SeekBy(-1)
        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> VideoAction.SeekBy(1)
        AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT ->
            VideoAction.Scrub(ScrubEvent.Step(forward = key == AndroidKeyEvent.KEYCODE_DPAD_RIGHT, repeatCount = event.nativeKeyEvent.repeatCount))
        in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> VideoAction.Scrub(ScrubEvent.ToTenth(key - AndroidKeyEvent.KEYCODE_0))
        // Šipka nahoru při vidět ovládání otevře výběr kvality, jinak šipky nahoru a dolů jen
        // ukážou ovládání; jinam fokus nemá kam jít.
        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
            if (controlsShown && canChooseQuality) ui.choosingQuality = true
            null
        }
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
            if (state.failure == null) ui.actionsOpen = true
            null
        }
        else -> return false
    }
    action?.let(session::dispatch)
    return true
}
