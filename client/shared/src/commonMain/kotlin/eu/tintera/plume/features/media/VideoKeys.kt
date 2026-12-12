package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import eu.tintera.plume.video.PlayerCommand
import eu.tintera.plume.video.SeekKeys
import eu.tintera.plume.video.UpNextCountdown
import eu.tintera.plume.video.VideoKey
import eu.tintera.plume.video.VideoKeyContext
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.videoKeyCommands
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Klávesy přehrávače jako na YouTube, převedené na logickou klávesu ([VideoKey] z `:client:video`);
 * co udělá, rozhodne společná tabulka `videoKeyCommands` na stránce s videem (v režimu
 * [SeekKeys.Jump]: šipka 5 s, číslice hned). J/L o 10 s zpět a vpřed, číslice skok na desetiny
 * délky (0 začátek, 5 polovina), `<` / `>` pomaleji a rychleji, Shift+N / Shift+P další
 * a předchozí video (i mediální klávesy Další / Předchozí na klávesnici a sluchátkách). Šipky
 * jsou videa jen tam, kde by tahem nelistovaly ([seekWithArrows]) — jinak listují ([viewerKey]);
 * doleva je zpět i v RTL, jako na časové ose přehrávače.
 *
 * - **Bez Ctrl, Alt a ⌘** — s nimi patří zkratkám aplikace (Ctrl+0 vrátí přiblížení).
 * - **Číslice podle znaku, když nějaký je**: na české klávesnici je nad písmeny „+ěščřžýáíé" a
 *   číslice až se Shiftem; podle klávesy by „+" (klávesa 1) skočilo na 10 % místo přiblížení.
 *   Bez znaku (numerická klávesnice bez NumLocku, některé platformy) rozhoduje klávesa.
 * - **`<` a `>` jen podle znaku** — na každém rozložení jsou jinde.
 * - **N a P se Shiftem**, jako na YouTube (Shift+N / Shift+P v playlistu); holé písmeno by se
 *   stisklo omylem a skok pryč z videa se nevrací tak snadno jako posun.
 */
internal fun videoKey(
    key: Key,
    char: Char?,
    ctrl: Boolean,
    alt: Boolean,
    shift: Boolean,
    meta: Boolean,
    seekWithArrows: Boolean,
): VideoKey? {
    if (ctrl || alt || meta) return null
    val digit = if (char != null) char.takeIf { it in '0'..'9' }?.digitToInt() else DIGIT_KEYS[key]?.takeIf { !shift }
    return when {
        seekWithArrows && !shift && key == Key.DirectionLeft -> VideoKey.Left()
        seekWithArrows && !shift && key == Key.DirectionRight -> VideoKey.Right()
        !shift && key == Key.J -> VideoKey.J
        !shift && key == Key.L -> VideoKey.L
        (shift && key == Key.N) || key == Key.MediaNext -> VideoKey.Next
        (shift && key == Key.P) || key == Key.MediaPrevious -> VideoKey.Previous
        char == '<' -> VideoKey.Slower
        char == '>' -> VideoKey.Faster
        digit != null -> VideoKey.Digit(digit)
        else -> null
    }
}

/**
 * Klávesy videa v prohlížeči: [handle] převede stisk na [VideoKey] a vrátí `true`, když ho
 * vzal (volá se jen, když je na stránce video); hrající stránka je čte z [commands].
 */
@Stable
internal class ViewerVideoKeys {
    private val keys = MutableSharedFlow<VideoKey>(extraBufferCapacity = 4)

    val commands: Flow<VideoKey> get() = keys

    fun handle(event: KeyEvent, seekWithArrows: Boolean): Boolean {
        val key = videoKey(
            key = event.key,
            char = event.utf16CodePoint.takeIf { it > 0 }?.toChar(),
            ctrl = event.isCtrlPressed,
            alt = event.isAltPressed,
            shift = event.isShiftPressed,
            meta = event.isMetaPressed,
            seekWithArrows = seekWithArrows,
        )
        if (key != null) keys.tryEmit(key)
        return key != null
    }

    /** Přehrát / pozastavit z klávesy, kterou vyřizuje sám prohlížeč (mezerník). */
    fun playPause() {
        keys.tryEmit(VideoKey.PlayPause)
    }
}

@Composable
internal fun rememberVideoKeys(): ViewerVideoKeys = remember { ViewerVideoKeys() }

/**
 * Klávesa na stránce s videem: co udělá, rozhodne společná tabulka `videoKeyCommands` (táž jako
 * na televizi, šipky a číslice skáčou hned — [SeekKeys.Jump]); tady se jen provede. Další
 * a Předchozí jdou na sousední video prohlížeče ([skip]), Předchozí bez něj vrátí video na začátek.
 */
internal fun runVideoKey(
    key: VideoKey,
    session: VideoSession,
    upNext: UpNextCountdown<() -> Unit>,
    skip: VideoSkip?,
    restart: () -> Unit,
) {
    val context = VideoKeyContext(
        state = session.state.value,
        upNextRunning = upNext.state.value.running,
        hasNext = skip?.onNext != null,
        seekKeys = SeekKeys.Jump,
    )
    for (command in videoKeyCommands(key, context).commands) {
        when (command) {
            is PlayerCommand.Session -> session.dispatch(command.action)
            PlayerCommand.Next -> skip?.onNext?.invoke()
            PlayerCommand.Previous -> skip?.previous(session.progress.value.positionMs, restart) ?: restart()
            PlayerCommand.PlayUpNext -> upNext.playNow()?.invoke()
            PlayerCommand.CancelUpNext -> upNext.cancel()
            // Výběr kvality a řada akcí jsou ovladač televize; klávesnice telefonu je nemá.
            PlayerCommand.OpenQuality, PlayerCommand.OpenActions, PlayerCommand.CloseActions -> Unit
        }
    }
}

/** Číslice podle klávesy (řada nad písmeny i numerická klávesnice) — jen když znak chybí. */
private val DIGIT_KEYS: Map<Key, Int> =
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .withIndex().associate { it.value to it.index } +
        listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)
            .withIndex().associate { it.value to it.index }
