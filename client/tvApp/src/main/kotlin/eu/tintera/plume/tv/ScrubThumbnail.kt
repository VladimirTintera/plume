package eu.tintera.plume.tv

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import eu.tintera.plume.core.video.StreamingSource
import eu.tintera.plume.video.VideoSink
import eu.tintera.plume.video.setVideoFile
import eu.tintera.plume.video.setVideoStream

/** Co hlavní přehrávač hraje: hotový soubor, nebo rozestavěný (stream). Náhled přetáčení čte totéž. */
sealed interface LoadedVideo {
    data class File(val path: String) : LoadedVideo
    class Stream(val source: StreamingSource) : LoadedVideo
}

/** Obal přehrávače pro `VideoLoadController`, který si poznamená, co se do přehrávače načetlo. */
class RecordingVideoSink(private val sink: VideoSink, private val onLoad: (LoadedVideo) -> Unit) : VideoSink by sink {
    override fun loadFile(path: String) {
        onLoad(LoadedVideo.File(path))
        sink.loadFile(path)
    }

    override fun loadStream(source: StreamingSource) {
        onLoad(LoadedVideo.Stream(source))
        sink.loadStream(source)
    }
}

/**
 * Náhled snímku v cíli přetáčení u videa, ke kterému server storyboard nevyrobil (krátká videa):
 * druhý, NĚMÝ ExoPlayer nad týmž souborem v režimu přetáčení (`setScrubbingModeEnabled`, dekóduje
 * jen potřebné snímky a přeskočené skoky zahazuje), kreslený do okénka nad průběhem. Hlavní
 * video mezitím hraje dál, skočí se až na OK.
 *
 * Rozestavěný soubor čte BEZ přesouvání stahování (`requestFrom` nedělá nic): náhled se ptá jen
 * na místa ve staženém úseku ([showAt] volá volající jen tam) a kdyby jeho přehrávač přesunul
 * stahování, hlavnímu videu by uteklo místo, odkud hraje.
 */
@Stable
@OptIn(UnstableApi::class)
class ScrubThumbnailPlayer(context: Context, media: LoadedVideo) {

    /** Už se ukázal aspoň jeden snímek (do té doby je okénko neviditelné). */
    var hasFrame by mutableStateOf(false)
        private set

    val player: ExoPlayer = ExoPlayer.Builder(context)
        // Náhled potřebuje jeden snímek, ne desítky vteřin dopředu (výchozí vyrovnávací paměť).
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, MIN_BUFFER_MS, MIN_BUFFER_MS)
                .build(),
        )
        .build()
        .apply {
            // Bez zvuku: zvukovou stopu ani nedekóduje a fokus zvuku si nebere (výchozí ExoPlayer).
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            volume = 0f
            playWhenReady = false
            setScrubbingModeEnabled(true)
            addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    hasFrame = true
                }
            })
            when (media) {
                is LoadedVideo.File -> setVideoFile(media.path)
                is LoadedVideo.Stream -> setVideoStream(media.source.readOnly())
            }
            prepare()
        }

    fun showAt(positionMs: Long) = player.seekTo(positionMs)

    fun release() = player.release()
}

/** Týž rozestavěný soubor, ale čtení mimo stažený úsek stahování nepřesune (jen počká). */
private fun StreamingSource.readOnly() = StreamingSource(
    path = path,
    totalSize = totalSize,
    downloaded = downloaded,
    requestFrom = {},
    hlsPlaylist = hlsPlaylist,
)

/**
 * Přehrávač náhledu pro právě přetáčené video; `null`, když náhled nebude (video má storyboard,
 * ještě se nenačetlo, nehraje). Volá se jen během přetáčení: vznikne s prvním stiskem šipky
 * a s koncem přetáčení se uvolní, takže druhý dekodér neběží zbytečně.
 */
@Composable
fun rememberScrubThumbnail(item: VideoItemState): ScrubThumbnailPlayer? {
    val swapping = item.loader.state.collectAsState().value.swapping
    if (item.video.storyboard != null || item.failed || swapping) return null
    val media = item.loadedMedia ?: return null
    val context = LocalContext.current
    val thumbnail = remember(media) { ScrubThumbnailPlayer(context.applicationContext, media) }
    DisposableEffect(thumbnail) { onDispose { thumbnail.release() } }
    return thumbnail
}

/**
 * Cíl [targetMs] leží ve staženém úseku hraného souboru: náhled do něj skočí. Mimo úsek zůstane
 * okénko schované (`false`) — starý snímek by tvrdil, že je to obraz v cíli.
 */
@Composable
fun ScrubThumbnailPlayer.followTarget(item: VideoItemState, targetMs: Long): Boolean {
    val file by item.fileState.collectAsState()
    val span = downloadedSpan(file)
    // Délka se během přetáčení nemění; ze sbíraného toku by se náhled překresloval s každým tiknutím.
    val duration = item.recorder.progress.value.durationMs
    val inSpan = duration > 0 && span != null && targetMs.toFloat() / duration in span
    LaunchedEffect(this, targetMs, inSpan) {
        // Ne až na samý konec: tam by náhled dohrál a snímek by nebyl.
        if (inSpan) showAt(targetMs.coerceAtMost((duration - END_MARGIN_MS).coerceAtLeast(0)))
    }
    return inSpan && hasFrame
}

/** Plocha, do které náhledový přehrávač kreslí (TextureView: na rozdíl od SurfaceView jde ořezat). */
@Composable
fun ScrubThumbnailSurface(thumbnail: ScrubThumbnailPlayer, modifier: Modifier) {
    AndroidView(
        factory = { ctx -> TextureView(ctx).also(thumbnail.player::setVideoTextureView) },
        onRelease = { thumbnail.player.clearVideoTextureView(it) },
        modifier = modifier,
    )
}

/** Vyrovnávací paměť náhledu (ms): stačí na snímek v cíli. */
private const val MIN_BUFFER_MS = 500
private const val MAX_BUFFER_MS = 1_000

/** Jak daleko od konce se náhled zastaví. */
private const val END_MARGIN_MS = 500L
