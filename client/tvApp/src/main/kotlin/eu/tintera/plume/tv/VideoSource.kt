package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.di.APP_SCOPE
import eu.tintera.plume.core.storage.AutoStorageCleaner
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.streamOriginalVideo
import eu.tintera.plume.video.VideoSourceInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

private val logger = Logger.withTag("TvVideo")

/**
 * Načte video [item] do přehrávače: vybere kvalitu, sleduje její soubor a předá ho společné
 * logice načítání (`VideoLoadController` z `:client:video`, táž jako na telefonu): hotový soubor,
 * nebo stream z rozestavěného souboru, výměna kvality na tomtéž místě, čekání na celý soubor po
 * streamu, který se nerozběhne.
 *
 * - **Opuštěná kvalita i zavřené video se přestanou stahovat**: odběr `files.file` stahování
 *   spustil a sám ho nezruší. Televize mívají kolem 8 GB a náhled pár vteřin dlouhého videa
 *   z kanálu by jinak stáhl celé.
 * - **Před stahováním se zkontroluje volné místo** ([AutoStorageCleaner.requestCheck]): videa
 *   puštěná po sobě stáhnou za hodinu i gigabajty a na plném úložišti TDLib shodí proces.
 */
@Composable
fun VideoSourceLoader(playback: TvVideoPlayback, item: VideoItemState) {
    if (playback.engine == null) return
    val files = koinInject<FileRepository>()
    val appScope = koinInject<CoroutineScope>(named(APP_SCOPE))
    val scope = rememberCoroutineScope()
    val video = item.video
    val quality = rememberPlayedQuality(video, playback.qualityChoice)
    SideEffect { item.quality = quality }
    val chosen = quality?.playing
    val chosenId = chosen?.fileId
    val cleaner = koinInject<AutoStorageCleaner>()
    LaunchedEffect(chosenId) { if (chosenId != null) cleaner.requestCheck() }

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
    // Co a jak načíst rozhoduje společná logika (`VideoLoadController` z `:client:video`); sem
    // patří jen to, co zná televize: zvolená kvalita, její soubor a jestli se smí streamovat.
    // Klíč `loaded`: po streamu, který se nerozběhl, se znovu přečte aktuální stav souboru (mohl
    // být už hotový). Sběr běží i po načtení — stream z něj čte stažený úsek (`track`).
    val loaded = item.loader.state.collectAsState().value.loaded
    LaunchedEffect(item, chosenId, loaded) {
        val playedQuality = chosen ?: return@LaunchedEffect
        val fileId = playedQuality.fileId
        if (!loaded) {
            logger.i {
                "Video ${video.fileId}: hraje ${playedQuality.lines}p ${playedQuality.codec ?: "původní"} (soubor $fileId, " +
                    "kvalit ${quality?.options?.size}, volba ${quality?.choice})"
            }
        }
        // Přepočítaná kvalita je fragmentované MP4, to ExoPlayer streamuje vždycky.
        val streamable = !playedQuality.isOriginal || streamOriginalVideo(video.supportsStreaming, video.mimeType)
        fileState.collect { file ->
            if (file is FileState.Failed) {
                // I uprostřed přehrávání: stahování zastavené kvůli místu (`DownloadSpaceGate`)
                // by jinak dohrálo jen to, co je na disku, a zaseklo se bez vysvětlení.
                item.failureMessage = file.message
                item.failed = true
                playback.engine?.pause()
                return@collect
            }
            item.loader.update(
                VideoSourceInput(
                    key = fileId,
                    file = file,
                    streamable = streamable,
                    requestFrom = { offset -> scope.launch { files.downloadFrom(fileId, offset) } },
                ),
            )
        }
    }
}

/** Cesta k souboru, stažený je, nebo se stahuje (zdroj streamu videa i skladby). */
internal fun FileState.currentPath(): String? = when (this) {
    is FileState.Ready -> path
    is FileState.Downloading -> path
    else -> null
}
