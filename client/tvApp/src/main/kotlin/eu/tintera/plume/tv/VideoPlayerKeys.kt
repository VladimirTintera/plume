package eu.tintera.plume.tv

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.VideoEngine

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
fun handlePlayerKey(event: KeyEvent, playback: TvVideoPlayback, item: VideoItemState, ui: PlayerUiState, canChooseQuality: Boolean): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val engine = playback.engine ?: return false
    ui.lastInteraction = System.nanoTime()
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
        item.cancelScrub()
        playback.previous()
        return true
    }
    // Další video: OK během odpočtu, nebo kdykoli tlačítko „další" na ovladači.
    val queued = item.upNext.state.value.next ?: item.request.next()
    if (key == AndroidKeyEvent.KEYCODE_MEDIA_NEXT && queued != null) {
        playback.next(queued)
        return true
    }
    // OK potvrdí cíl přetáčení (před „Od začátku" i odpočtem, ty během přetáčení nejsou vidět).
    if (item.scrubMs != null && isConfirm(key)) {
        item.commitScrub()?.let(engine::seekTo)
        return true
    }
    if (item.upNext.state.value.running) {
        if (isConfirm(key)) {
            item.upNext.playNow()?.let(playback::next)
            return true
        }
        // Cokoli jiného (skok zpět, pauza) odpočet zruší a udělá, co dělá vždycky.
        item.upNext.cancel()
    }
    if (item.resumeHint && isConfirm(key)) {
        engine.seekTo(0)
        item.resumeHint = false
        return true
    }
    return when (key) {
        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_SPACE -> {
            if (ui.controlsVisible || !engine.state.value.playing) engine.togglePlayback()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
            engine.togglePlayback()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
            engine.play()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
            engine.pause()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_REWIND, AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
            val target = item.jumpBy(forward = key == AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD, currentMs = engine.position())
            engine.seekTo(target)
            item.recorder.onSeek(target)
            true
        }
        AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
            item.scrubBy(forward = key == AndroidKeyEvent.KEYCODE_DPAD_RIGHT, event.nativeKeyEvent.repeatCount, engine.position())
            true
        }
        in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> {
            item.scrubToTenth(key - AndroidKeyEvent.KEYCODE_0, engine.position())
            true
        }
        // Šipka nahoru při vidět ovládání otevře výběr kvality, jinak šipky nahoru a dolů jen
        // ukážou ovládání; jinam fokus nemá kam jít.
        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
            if (ui.controlsVisible && canChooseQuality) ui.choosingQuality = true
            true
        }
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
            if (!item.failed) ui.actionsOpen = true
            true
        }
        else -> false
    }
}

private fun VideoEngine.togglePlayback() {
    val phase = state.value.phase
    if (phase == EnginePhase.Ended) seekTo(0)
    if (phase == EnginePhase.Playing) pause() else play()
}
