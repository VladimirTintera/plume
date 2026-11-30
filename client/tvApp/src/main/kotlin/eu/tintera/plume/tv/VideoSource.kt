package eu.tintera.plume.tv

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.PartialFileDataSource
import eu.tintera.plume.core.video.StreamingSource
import eu.tintera.plume.core.video.streamOriginalVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.core.qualifier.named
import java.io.File

private val logger = Logger.withTag("TvVideo")

/**
 * Načte video [item] do přehrávače: vybere kvalitu, sleduje její soubor a nastaví zdroj. Hraje
 * už během stahování: nad rozestavěným souborem TDLib čte [PartialFileDataSource] z `:client:core`
 * (tentýž, který používá telefon) a když přehrávač chce data mimo stažený úsek (`moov` na konci
 * souboru, skok), přesune tam stahování.
 *
 * - **První kvalita začíná od pamatované pozice**, další (ruční volba, změna sítě) tam, kde
 *   předchozí zrovna byla; hrálo-li video, hraje dál (`playWhenReady` se nemění).
 * - **Selže-li stream dřív, než video poprvé hrálo** ([VideoProgressTracker] nastaví
 *   `streamFailedFor`), čeká se na celý soubor a hraje se od místa, kde stream skončil.
 * - **Opuštěná kvalita i zavřené video se přestanou stahovat**: odběr `files.file` stahování
 *   spustil a sám ho nezruší. Televize mívají kolem 8 GB a náhled pár vteřin dlouhého videa
 *   z kanálu by jinak stáhl celé.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSourceLoader(playback: TvVideoPlayback, item: VideoItemState) {
    val player = playback.player ?: return
    val files = koinInject<FileRepository>()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val scope = rememberCoroutineScope()
    val video = item.video
    val quality = rememberPlayedQuality(video, playback.qualityChoice)
    SideEffect { item.quality = quality }
    val chosen = quality?.playing
    val chosenId = chosen?.fileId

    // V aplikačním scope: scope kompozice je při zavření už zrušený.
    DisposableEffect(item, chosenId) {
        onDispose {
            val id = chosenId ?: return@onDispose
            appScope.launch {
                if (files.observe(id).first() is FileState.Downloading) files.cancelDownload(id)
            }
        }
    }
    // Stav souboru TÉHLE kvality: pro každou nový, se sdíleným by zdroj na okamžik viděl cestu
    // a velikost starého souboru.
    val fileState = remember(item, chosenId) { MutableStateFlow<FileState>(FileState.Pending) }
    SideEffect { item.fileState = fileState }
    LaunchedEffect(fileState) {
        val id = chosenId ?: return@LaunchedEffect
        files.file(id).collect { fileState.value = it }
    }
    LaunchedEffect(item, chosenId, item.streamFailedFor) {
        val playedQuality = chosen ?: return@LaunchedEffect
        val fileId = playedQuality.fileId
        val waitForFile = item.streamFailedFor == fileId
        logger.i {
            "Video ${video.fileId}: hraje ${playedQuality.lines}p ${playedQuality.codec ?: "původní"} (soubor $fileId, " +
                "kvalit ${quality?.options?.size}, volba ${quality?.choice})"
        }
        val resumeAt = when {
            waitForFile -> item.streamFailedAtMs ?: item.startMs
            item.loaded -> player.currentPosition
            else -> item.startMs
        }
        if (item.loaded) item.switching = true
        // Přepočítaná kvalita je fragmentované MP4, to ExoPlayer streamuje vždycky.
        val canStream = !waitForFile && (!playedQuality.isOriginal || streamOriginalVideo(video.supportsStreaming, video.mimeType))
        val first = fileState.first { state ->
            state is FileState.Ready || state is FileState.Failed ||
                (canStream && state is FileState.Downloading && state.path != null && state.totalSize > 0)
        }
        val mediaItem = { uri: Uri -> MediaItem.Builder().setUri(uri).setMediaId(item.mediaId).build() }
        when (first) {
            is FileState.Ready -> player.setMediaItem(mediaItem(Uri.fromFile(File(first.path))))
            is FileState.Downloading -> {
                val source = StreamingSource(
                    // Hotový soubor TDLib přesune z `temp/`; zdroj si cestu čte při každém otevření.
                    path = { fileState.value.currentPath() ?: first.path.orEmpty() },
                    totalSize = first.totalSize,
                    downloaded = {
                        when (val state = fileState.value) {
                            is FileState.Downloading -> state.downloaded
                            is FileState.Ready -> 0L until Long.MAX_VALUE
                            else -> LongRange.EMPTY
                        }
                    },
                    requestFrom = { offset -> scope.launch { files.downloadFrom(fileId, offset) } },
                )
                val factory = DataSource.Factory { PartialFileDataSource(source) }
                player.setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(mediaItem(Uri.parse("tdlib://${first.path}"))))
            }
            else -> {
                item.failed = true
                return@LaunchedEffect
            }
        }
        item.streamingLoaded = first is FileState.Downloading
        if (resumeAt > 0) player.seekTo(resumeAt)
        player.prepare()
        item.loaded = true
    }
}

/** Cesta k souboru, stažený je, nebo se stahuje (zdroj streamu videa i skladby). */
internal fun FileState.currentPath(): String? = when (this) {
    is FileState.Ready -> path
    is FileState.Downloading -> path
    else -> null
}
