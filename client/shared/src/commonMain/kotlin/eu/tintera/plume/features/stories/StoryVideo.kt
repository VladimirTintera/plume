package eu.tintera.plume.features.stories

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.video.VideoSurface
import eu.tintera.plume.core.video.rememberClipSession
import eu.tintera.plume.core.video.rememberVideoPlayer
import eu.tintera.plume.video.EnginePhase

private val logger = Logger.withTag("StoryVideo")

/**
 * Video příběhu: hraje jednou, pauza příběhu ho zastaví, ztlumení ztlumí; průběh, konec i chybu
 * počítá [ClipSession][eu.tintera.plume.video.ClipSession] (`:client:video`). Náhled leží nad
 * plochou, dokud obraz poprvé nepoběží. Hudba příběhu hraje s videem a bez vlastního fokusu
 * zvuku (viz [StoryMusic]).
 *
 * **Kde video přehrát nejde** (přehrávač ohlásí chybu), stojí náhled po délku videa
 * ([StoryTimer]), jinak by příběh nikdy neskončil.
 *
 * [path] je `null`, dokud se soubor stahuje (nebo příběh není aktivní): pak jen náhled.
 */
@Composable
internal fun StoryVideo(
    video: MessageMedia.Video,
    path: String?,
    music: MessageMedia.Audio?,
    restart: Int,
    muted: Boolean,
    paused: Boolean,
    onProgress: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    var started by remember(video.fileId) { mutableStateOf(false) }
    if (!started) {
        RemoteImage(
            fileId = video.thumbnailFileId ?: video.fileId,
            placeholder = video.minithumbnail,
            contentScale = ContentScale.Crop,
            background = Color.Black,
            modifier = Modifier.fillMaxSize(),
        )
    }
    if (path == null) return
    val player = rememberVideoPlayer()
    val totalMs = video.durationSeconds.coerceAtLeast(1) * 1000L
    var failed by remember(path, restart) { mutableStateOf(false) }
    val finish by rememberUpdatedState(onFinished)
    val clip = rememberClipSession(player, knownDurationMs = totalMs) { state ->
        if (state.error == null) {
            finish()
        } else {
            logger.w(state.error) { "Video příběhu nejde přehrát, náhled stojí po délku videa." }
            failed = true
        }
    }
    val clipState by clip.state.collectAsState()
    if (clipState.started) started = true
    // Před `play`: první načtení už musí vědět, jestli hrát a jestli bez zvuku.
    LaunchedEffect(clip, paused) { clip.setPlaying(!paused) }
    LaunchedEffect(clip, muted) { clip.setMuted(muted) }
    LaunchedEffect(clip, path, restart) {
        clip.play(path)
        clip.state.collect { onProgress(it.progress) }
    }
    if (failed) {
        StoryTimer(key = path to restart, totalMs = totalMs, paused = paused, onProgress = onProgress, onFinished = onFinished)
    } else {
        VideoSurface(player, Modifier.fillMaxSize())
        music?.let { StoryMusic(it, restart, muted, audioFocus = false, playing = clipState.phase == EnginePhase.Playing) }
    }
}

/**
 * Čas příběhu bez přehrávače: fotka ([totalMs] = šest vteřin) a video, které přehrát nejde.
 * Pozastavený ([paused]) čas stojí; po [totalMs] se ozve [onFinished]. Nové [key] počítá znovu.
 */
@Composable
internal fun StoryTimer(key: Any, totalMs: Long, paused: Boolean, onProgress: (Float) -> Unit, onFinished: () -> Unit) {
    val currentPaused by rememberUpdatedState(paused)
    val progress by rememberUpdatedState(onProgress)
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(key) {
        var elapsed = 0L
        var last = withFrameMillis { it }
        while (elapsed < totalMs) {
            val now = withFrameMillis { it }
            if (!currentPaused) elapsed += now - last
            last = now
            progress((elapsed.toFloat() / totalMs).coerceIn(0f, 1f))
        }
        finish()
    }
}
