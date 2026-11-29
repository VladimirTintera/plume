package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.ui.components.FULL_STICKER_FRAME_RATE
import eu.tintera.plume.ui.components.StickerPlayback
import eu.tintera.plume.ui.components.TgsSticker

/**
 * Animovaná samolepka `.tgs` podle id souboru TDLib: stáhne ho ([rememberFileState]) a kreslí
 * sdíleným [TgsSticker] z `:client:ui-components` (tam je i přehrávač a jeho poučení; televize
 * ho bere taky). Parametry viz [TgsSticker].
 */
@Composable
fun AnimatedSticker(
    fileId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    playback: StickerPlayback = StickerPlayback.Loop,
    maxFrameRate: Int = FULL_STICKER_FRAME_RATE,
    onFinished: () -> Unit = {},
    markerFrame: Int = 0,
    onMarker: () -> Unit = {},
    placeholder: @Composable () -> Unit,
) {
    val path = (rememberFileState(fileId) as? FileState.Ready)?.path
    TgsSticker(
        path = path,
        contentDescription = contentDescription,
        modifier = modifier,
        isPlaying = isPlaying,
        playback = playback,
        maxFrameRate = maxFrameRate,
        onFinished = onFinished,
        markerFrame = markerFrame,
        onMarker = onMarker,
        placeholder = placeholder,
    )
}
