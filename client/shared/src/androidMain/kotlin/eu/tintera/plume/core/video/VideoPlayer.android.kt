package eu.tintera.plume.core.video

import eu.tintera.plume.video.VideoDecoder
import eu.tintera.plume.video.mediaCodecVideoDecoder
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.EngineSource
import eu.tintera.plume.video.ExoVideoEngine
import eu.tintera.plume.video.LoadOptions
import eu.tintera.plume.video.VideoEngine
import android.graphics.Color
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import androidx.media3.common.VideoSize

/**
 * Android: obal nad [ExoVideoEngine] z `:client:video` — týž engine jako na televizi (krok 6
 * návrhu `docs/navrh-video-prehravac.md`). Co povely znamenají (fokus zvuku, smyčka, obsah bez
 * zvuku, `play()` po chybě a po dohrání, „hraje" za přetáčení), je smlouva enginu. Prohlížeč
 * médií jede přes [videoEngine] a `VideoSession` (krok 7); tady se překládá API pro ostatní
 * přehrávání (GIFy, kolečka, příběhy), obraz a obraz v obraze.
 */
actual class VideoPlayer(internal val engine: ExoVideoEngine) {
    actual val videoEngine: VideoEngine get() = engine


    /** Přehrávač pro obraz ([VideoSurface]) a obraz v obraze; povely jdou přes [engine]. */
    internal val exo: ExoPlayer get() = engine.player

    actual fun load(path: String, loop: Boolean, muted: Boolean) =
        engine.load(EngineSource.File(path), LoadOptions(loop = loop, silent = muted))

    /**
     * Streamování: zdroj, který **čeká na data** (`PartialFileDataSource`), místo `FileDataSource`,
     * který by na konci rozestavěného souboru ohlásil konec vstupu.
     */
    actual fun loadStreaming(source: StreamingSource, loop: Boolean, muted: Boolean) =
        engine.load(EngineSource.Stream(source), LoadOptions(loop = loop, silent = muted))

    actual fun play() = engine.play()

    actual fun pause() = engine.pause()

    /** Uvolní přehrávač i fokus (odchod z kompozice). */
    internal fun release() = engine.release()

    actual fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    actual fun setScrubbing(enabled: Boolean) = engine.setScrubbing(enabled)

    actual fun setSpeed(rate: Float) = engine.setSpeed(rate)

    actual fun setMuted(muted: Boolean) = engine.setMuted(muted)

    actual val positionMs: Long get() = engine.position()

    actual val durationMs: Long get() = engine.state.value.durationMs

    actual val isPlaying: Boolean get() = engine.state.value.playing

    actual val isEnded: Boolean get() = engine.state.value.phase == EnginePhase.Ended

    actual val isFailed: Boolean get() = engine.state.value.phase == EnginePhase.Failed

    actual val aspectRatio: Float? get() = engine.state.value.aspectRatio

}

/** Poměr stran obrazu i s poměrem pixelu; `null`, dokud ExoPlayer rozměry nezná. */
private fun VideoSize.displayAspectRatio(): Float? =
    if (width > 0 && height > 0) width * pixelWidthHeightRatio / height else null

@Composable
actual fun rememberVideoPlayer(audioFocus: Boolean): VideoPlayer {
    val context = LocalContext.current
    val player = remember { VideoPlayer(ExoVideoEngine(context.applicationContext, audioFocus = audioFocus)) }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}

/**
 * `TextureView` v `AspectRatioFrameLayout`, ne `PlayerView`.
 *
 * `PlayerView` kreslí do `SurfaceView`, a ten je samostatné okno pod aplikací: nepohne se
 * s `graphicsLayer` posunem, takže by video při tahu na zavření zůstalo stát a odjelo by jen
 * ovládání. `TextureView` je obyčejná vrstva a posouvá se s ostatními. Ovládání kreslí Compose
 * nad ním; dotyky view nebere, jdou do gest prohlížeče.
 */
@Composable
actual fun VideoSurface(player: VideoPlayer, modifier: Modifier) {
    val listener = remember { arrayOfNulls<Player.Listener>(1) }
    AndroidView(
        factory = { context ->
            val texture = TextureView(context)
            AspectRatioFrameLayout(context).apply {
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(Color.TRANSPARENT)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(texture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                val frame = this
                fun applySize(size: VideoSize) {
                    size.displayAspectRatio()?.let(frame::setAspectRatio)
                }
                applySize(player.exo.videoSize)
                listener[0] = object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) = applySize(videoSize)
                }.also(player.exo::addListener)
                player.exo.setVideoTextureView(texture)
            }
        },
        onRelease = { frame ->
            listener[0]?.let(player.exo::removeListener)
            (frame.getChildAt(0) as? TextureView)?.let(player.exo::clearVideoTextureView)
        },
        modifier = modifier,
    )
}

/** Android streamovat umí — čtení rozestavěného souboru řeší [PartialFileDataSource]. */
actual val videoStreamingSupported: Boolean = true

actual val videoLiveScrubSupported: Boolean = true

/** ExoPlayer fragmentované MP4 přehraje i rozestavěné (délku má z `mehd`). */
actual val videoFragmentedStreamingSupported: Boolean = true

/** ExoPlayer čte fragmentované MP4 sám, HLS seznam nepotřebuje. */
actual val videoFragmentedStreamingNeedsHls: Boolean = false

/** Dekodér podle `MediaCodecList` ([mediaCodecVideoDecoder] v `core`, sdílí ho televize). */
actual fun videoDecoder(codec: String, width: Int, height: Int): VideoDecoder = mediaCodecVideoDecoder(codec, width, height)
