package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import eu.tintera.plume.core.audio.VoiceSpeed
import eu.tintera.plume.core.settings.AppSettings
import kotlinx.coroutines.flow.MutableSharedFlow
import org.koin.compose.koinInject

/** Povel z klávesnice pro vybrané video; prohlížeč ho posílá stránce, která má přehrávač. */
internal sealed interface VideoCommand {
    data object PlayPause : VideoCommand

    /** Posun o [deltaMs], s [toFraction] skok na takovou část délky (číslice na klávesnici). */
    data class Seek(val deltaMs: Long, val toFraction: Float? = null) : VideoCommand {
        fun deltaFrom(positionMs: Long, durationMs: Long): Long =
            toFraction?.let { (it * durationMs).toLong() - positionMs } ?: deltaMs
    }

    /** Další ([next]) nebo předchozí video v chatu, stejně jako tlačítka u Přehrát ([VideoSkip.go]). */
    data class Skip(val next: Boolean) : VideoCommand
}

/** Co udělá klávesa s videem v prohlížeči ([videoKey]). */
internal sealed interface VideoKey {
    /** Posun o [deltaMs] (šipky 5 s, J/L 10 s). */
    data class Seek(val deltaMs: Long) : VideoKey

    /** Skok na [fraction] délky (číslice 0–9 = 0–90 %). */
    data class SeekTo(val fraction: Float) : VideoKey

    /** Rychlejší / pomalejší o stupeň ([VoiceSpeed]), bez přetočení dokola. */
    data class Speed(val faster: Boolean) : VideoKey

    /** Další ([next]) nebo předchozí video (Shift+N / Shift+P, mediální klávesy). */
    data class Skip(val next: Boolean) : VideoKey
}

/**
 * Klávesy přehrávače jako na YouTube: J/L o 10 s zpět a vpřed, číslice skok na desetiny délky
 * (0 začátek, 5 polovina), `<` / `>` pomaleji a rychleji, Shift+N / Shift+P další a předchozí
 * video (i mediální klávesy Další / Předchozí na klávesnici a sluchátkách). Šipky posouvají o 5 s jen tam, kde by
 * tahem nelistovaly ([seekWithArrows]) — jinak listují ([viewerKey]); doleva je zpět i v RTL,
 * jako na časové ose přehrávače.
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
        seekWithArrows && !shift && key == Key.DirectionLeft -> VideoKey.Seek(-ARROW_SEEK_MS)
        seekWithArrows && !shift && key == Key.DirectionRight -> VideoKey.Seek(ARROW_SEEK_MS)
        !shift && key == Key.J -> VideoKey.Seek(-JUMP_SEEK_MS)
        !shift && key == Key.L -> VideoKey.Seek(JUMP_SEEK_MS)
        (shift && key == Key.N) || key == Key.MediaNext -> VideoKey.Skip(next = true)
        (shift && key == Key.P) || key == Key.MediaPrevious -> VideoKey.Skip(next = false)
        char == '<' -> VideoKey.Speed(faster = false)
        char == '>' -> VideoKey.Speed(faster = true)
        digit != null -> VideoKey.SeekTo(digit / 10f)
        else -> null
    }
}

/** Další rychlost směrem [faster]; na kraji zůstane. */
internal fun VoiceSpeed.step(faster: Boolean): VoiceSpeed =
    VoiceSpeed.entries[(ordinal + if (faster) 1 else -1).coerceIn(0, VoiceSpeed.entries.lastIndex)]

/**
 * Obsluha kláves videa pro prohlížeč: vrací `true`, když klávesu vzala. Posuny jdou hrající
 * stránce přes [commands], rychlost rovnou do nastavení (stránka ho sleduje, jako po čipu
 * rychlosti). Volá se jen, když je na stránce video.
 */
@Composable
internal fun rememberVideoKeys(commands: MutableSharedFlow<VideoCommand>): (KeyEvent, Boolean) -> Boolean {
    val settings = koinInject<AppSettings>()
    return remember(commands, settings) {
        { event, seekWithArrows ->
            val action = videoKey(
                key = event.key,
                char = event.utf16CodePoint.takeIf { it > 0 }?.toChar(),
                ctrl = event.isCtrlPressed,
                alt = event.isAltPressed,
                shift = event.isShiftPressed,
                meta = event.isMetaPressed,
                seekWithArrows = seekWithArrows,
            )
            when (action) {
                is VideoKey.Seek -> commands.tryEmit(VideoCommand.Seek(action.deltaMs))
                is VideoKey.SeekTo -> commands.tryEmit(VideoCommand.Seek(0, toFraction = action.fraction))
                is VideoKey.Skip -> commands.tryEmit(VideoCommand.Skip(action.next))
                is VideoKey.Speed -> settings.setVideoSpeed(settings.videoSpeed.value.step(action.faster))
                null -> Unit
            }
            action != null
        }
    }
}

/** Číslice podle klávesy (řada nad písmeny i numerická klávesnice) — jen když znak chybí. */
private val DIGIT_KEYS: Map<Key, Int> =
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        .withIndex().associate { it.value to it.index } +
        listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)
            .withIndex().associate { it.value to it.index }

/** Šipka; jako YouTube (dvojí ťuknutí skáče o 10 s, šipka jemněji). */
private const val ARROW_SEEK_MS = 5_000L

/** J a L, jako dvojí ťuknutí. */
private const val JUMP_SEEK_MS = 10_000L
