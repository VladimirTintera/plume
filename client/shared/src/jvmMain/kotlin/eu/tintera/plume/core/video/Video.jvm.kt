package eu.tintera.plume.core.video

import eu.tintera.plume.video.VideoDecoder
import eu.tintera.plume.video.VideoEngine
import eu.tintera.plume.video.EnginePhase
import eu.tintera.plume.video.EngineSource
import eu.tintera.plume.video.LoadOptions
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.min
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect

/**
 * Přehrávač videa na desktopu: obal nad [FfmpegVideoEngine] (krok 6 návrhu
 * `docs/navrh-video-prehravac.md`). Dekódování, časování a co povely znamenají jsou v enginu;
 * prohlížeč médií jede přes [videoEngine] a `VideoSession` (krok 7). Tady zůstává API pro ostatní
 * přehrávání (GIFy, kolečka, příběhy) a obraz v obraze ([DesktopPip]), který přehrávač drží déle
 * než stránka, jež ho založila.
 */
actual class VideoPlayer internal constructor() {

    internal val engine = FfmpegVideoEngine()

    /** Snímek na ploše ([VideoSurface]). */
    internal val image: Image? get() = engine.image

    /** Otočení snímku při kreslení ([FfmpegVideoDecoder.rotation]). */
    internal val imageRotation: Int get() = engine.imageRotation

    /** Hraje v okénku obrazu v obraze ([DesktopPip]); jen hlavní vlákno. */
    internal var heldByPip = false

    /** Stránka, která přehrávač založila, odešla z kompozice; uvolní ho okénko. */
    internal var orphaned = false

    actual fun load(path: String, loop: Boolean, muted: Boolean) =
        engine.load(EngineSource.File(path), LoadOptions(loop = loop, silent = muted))

    /** Rozestavěný soubor čte FFmpeg přes vlastní vstup s čekáním na data ([StreamingIo]). */
    actual fun loadStreaming(source: StreamingSource, loop: Boolean, muted: Boolean) =
        engine.load(EngineSource.Stream(source), LoadOptions(loop = loop, silent = muted))

    actual fun play() = engine.play()

    actual fun pause() {
        // V okénku obrazu v obraze pauzu dává jen okénko; stránka prohlížeče, která se zrovna
        // zavírá, video pozastaví (přestane být vybraná), a to by okénko zastavilo.
        if (heldByPip) return
        engine.pause()
    }

    /** Pauza bez ohledu na okénko — z okénka obrazu v obraze a při jeho zavření. */
    internal fun pauseFromPip() = engine.pause()

    actual fun setScrubbing(enabled: Boolean) = engine.setScrubbing(enabled)

    actual fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    actual fun setSpeed(rate: Float) = engine.setSpeed(rate)

    actual fun setMuted(muted: Boolean) = engine.setMuted(muted)

    actual val positionMs: Long get() = engine.position()

    actual val durationMs: Long get() = engine.state.value.durationMs

    /** Běží obraz ([EnginePhase.Playing]); dřív už po `play()`, před prvním snímkem. */
    actual val isPlaying: Boolean get() = engine.state.value.playing

    actual val isEnded: Boolean get() = engine.state.value.phase == EnginePhase.Ended

    actual val isFailed: Boolean get() = engine.state.value.phase == EnginePhase.Failed

    actual val aspectRatio: Float? get() = engine.state.value.aspectRatio

    actual val videoEngine: VideoEngine get() = engine

    /** Hraje i zvuk (pro testy): načtené se zvukem, stopa v souboru a výstup v systému. */
    internal val playsSound: Boolean get() = engine.playsSound

    /** Odchod z kompozice: zastaví dekodér a vrátí snímek. */
    internal fun release() = engine.release()
}

@Composable
actual fun rememberVideoPlayer(audioFocus: Boolean): VideoPlayer {
    val player = remember { VideoPlayer() }
    // Přehrávač v okénku obrazu v obraze uvolní až okénko (DesktopPip).
    DisposableEffect(player) { onDispose { if (player.heldByPip) player.orphaned = true else player.release() } }
    return player
}

@Composable
actual fun VideoSurface(player: VideoPlayer, modifier: Modifier) {
    Spacer(
        modifier
            .onSizeChanged { player.engine.surfaceSize = it }
            .drawBehind {
                val image = player.image ?: return@drawBehind
                val rotation = player.imageRotation
                // Otočený o čtvrt otáčky zabírá na ploše prohozené rozměry.
                val quarterTurned = rotation % 180 != 0
                val shownWidth = if (quarterTurned) image.height else image.width
                val shownHeight = if (quarterTurned) image.width else image.height
                val scale = min(size.width / shownWidth, size.height / shownHeight)
                val width = image.width * scale
                val height = image.height * scale
                // Kreslí se neotočený obrázek kolem středu plochy a otočí se celé plátno.
                val target = Rect.makeXYWH((size.width - width) / 2, (size.height - height) / 2, width, height)
                rotate(rotation.toFloat()) {
                    drawIntoCanvas { canvas ->
                        canvas.skiaCanvas.drawImageRect(
                            image,
                            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                            target,
                            FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE),
                            null,
                            false,
                        )
                    }
                }
            },
    )
}

/** Rozestavěný soubor čte FFmpeg přes vlastní `AVIOContext` ([StreamingIo]). */
actual val videoStreamingSupported: Boolean = true

actual val videoLiveScrubSupported: Boolean = false

/** Fragmentované MP4 (přepočítané kvality) FFmpeg přečte i rozestavěné, HLS nepotřebuje. */
actual val videoFragmentedStreamingSupported: Boolean = true

actual val videoFragmentedStreamingNeedsHls: Boolean = false

/**
 * Přepočítané kvality od serveru jsou h264 a AV1; FFmpeg z JavaCPP dekóduje h264 vždycky, AV1
 * jen s `libdav1d`, o kterém se tu bez nahrání nativních knihoven nedá nic říct (volá se
 * z kompozice). Nabízí se tedy h264 (a h265, kdyby přišel) a původní soubor.
 */
actual fun videoDecoder(codec: String, width: Int, height: Int): VideoDecoder =
    when (codec) {
        "h264", "avc", "h265", "hevc" -> VideoDecoder.Software
        else -> VideoDecoder.None
    }
