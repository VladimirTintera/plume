package eu.tintera.plume.tv

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import eu.tintera.plume.video.PlayerCommand
import eu.tintera.plume.video.VideoKey
import eu.tintera.plume.video.VideoKeyContext
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.videoKeyCommands

/**
 * Klávesy ovladače v přehrávači (`onPreviewKeyEvent` boxu s fokusem); `true` = spotřebováno.
 * Co klávesa udělá, rozhoduje společná tabulka `videoKeyCommands` z `:client:video` (pořadí
 * priorit tam); televize jen převede kód klávesy na [VideoKey] ([videoKeyOf]) a povely vykoná.
 * Tlačítko médií spotřebované tady už `MediaSession` nedostane.
 */
fun handlePlayerKey(event: KeyEvent, playback: TvVideoPlayback, session: VideoSession, ui: PlayerUiState, canChooseQuality: Boolean): Boolean {
    val native = event.nativeKeyEvent
    val key = if (videoKeyOf(native) == VideoKey.Ok && !ui.actionsOpen) {
        okKey(event.type, native.repeatCount, ui) ?: return ui.okDown || event.type == KeyEventType.KeyDown
    } else {
        if (event.type != KeyEventType.KeyDown) return false
        videoKeyOf(native)
    }
    // Podržení, které nezrychlilo (pauza, přetáčení…), se při puštění počítá jako ťuknutí.
    if (key == VideoKey.OkRelease && !session.state.value.boosting) return handleKey(VideoKey.Ok, playback, session, ui, canChooseQuality)
    return handleKey(key, playback, session, ui, canChooseQuality)
}

private fun handleKey(key: VideoKey, playback: TvVideoPlayback, session: VideoSession, ui: PlayerUiState, canChooseQuality: Boolean): Boolean {
    // Stav PŘED stiskem (první OK při schovaném ovládání ho jen ukáže).
    val context = VideoKeyContext(
        state = session.state.value,
        upNextRunning = playback.upNext.state.value.running,
        hasNext = playback.queue.upcoming() != null,
        minimized = playback.minimized,
        actionsOpen = ui.actionsOpen,
        canChooseQuality = canChooseQuality,
    )
    val result = videoKeyCommands(key, context)
    result.commands.forEach { command -> perform(command, playback, session, ui) }
    return result.consumed
}

/**
 * OK na ovladači: ťuknutí, nebo podržení (zrychlení 2×, `VideoKey.OkHold`). Ťuknutí se proto
 * pozná až při PUŠTĚNÍ — při stisku ještě není jasné, jestli nepřijde podržení. Podržení je
 * první opakování stisku (systém ho posílá po `longPressTimeout`); puštění po něm je
 * `VideoKey.OkRelease`, ne další ťuknutí. Puštění bez stisku v přehrávači (OK, kterým se video
 * v seznamu otevřelo) se nepočítá. `null` = nic neposílat (OK se jen spotřebuje, viz volající).
 */
private fun okKey(type: KeyEventType, repeatCount: Int, ui: PlayerUiState): VideoKey? = when {
    type == KeyEventType.KeyDown && repeatCount == 0 -> {
        ui.okDown = true
        ui.okHeld = false
        null
    }
    type == KeyEventType.KeyDown -> if (ui.okDown && !ui.okHeld) {
        ui.okHeld = true
        VideoKey.OkHold
    } else {
        null
    }
    type == KeyEventType.KeyUp && ui.okDown -> {
        ui.okDown = false
        if (ui.okHeld) VideoKey.OkRelease else VideoKey.Ok
    }
    else -> null
}

private fun perform(command: PlayerCommand, playback: TvVideoPlayback, session: VideoSession, ui: PlayerUiState) {
    when (command) {
        is PlayerCommand.Session -> session.dispatch(command.action)
        PlayerCommand.Next -> playback.next()
        PlayerCommand.Previous -> playback.previous()
        PlayerCommand.PlayUpNext -> playback.queue.playUpNext()
        PlayerCommand.CancelUpNext -> playback.upNext.cancel()
        PlayerCommand.OpenQuality -> ui.choosingQuality = true
        PlayerCommand.OpenActions -> ui.actionsOpen = true
        // Zpět se musí chytit tady, ne v `BackHandler`: s fokusem na tlačítku řady ho Compose
        // převede na pohyb fokusu ven (`FocusDirection.Exit`, fokus skočil na box přehrávače)
        // a událost spotřebuje dřív, než dojde k aktivitě. Řada pak zůstala otevřená bez fokusu.
        PlayerCommand.CloseActions -> ui.actionsOpen = false
    }
}

/** Kód klávesy ovladače (i klávesnice a tlačítek médií) jako logická klávesa přehrávače. */
internal fun videoKeyOf(event: AndroidKeyEvent): VideoKey = when (val code = event.keyCode) {
    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> VideoKey.Ok
    AndroidKeyEvent.KEYCODE_SPACE -> VideoKey.Space
    AndroidKeyEvent.KEYCODE_BACK -> VideoKey.Back
    AndroidKeyEvent.KEYCODE_DPAD_UP -> VideoKey.Up
    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> VideoKey.Down
    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> VideoKey.Left(event.repeatCount)
    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> VideoKey.Right(event.repeatCount)
    in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> VideoKey.Digit(code - AndroidKeyEvent.KEYCODE_0)
    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> VideoKey.PlayPause
    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> VideoKey.Play
    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> VideoKey.Pause
    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> VideoKey.Rewind
    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> VideoKey.FastForward
    AndroidKeyEvent.KEYCODE_MEDIA_NEXT -> VideoKey.Next
    AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS -> VideoKey.Previous
    else -> VideoKey.Other
}
