package eu.tintera.plume.core.video

import androidx.compose.runtime.Composable
import eu.tintera.plume.video.SystemControl

@Composable
internal actual fun VideoSystemControls(player: VideoPlayer, title: String, onControl: (SystemControl) -> Unit) = Unit
