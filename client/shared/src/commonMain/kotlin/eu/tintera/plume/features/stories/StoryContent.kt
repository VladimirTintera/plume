package eu.tintera.plume.features.stories

import eu.tintera.plume.core.ui.rememberRestoringScrollState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import eu.tintera.plume.core.ui.rememberScreenReaderEnabled
import eu.tintera.plume.resources.story_caption_collapse
import eu.tintera.plume.resources.story_caption_expand
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.video.VideoSurface
import eu.tintera.plume.core.video.rememberVideoPlayer
import eu.tintera.plume.features.media.ON_SCRIM
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.story_live_unsupported
import eu.tintera.plume.resources.story_unavailable
import org.jetbrains.compose.resources.stringResource

/**
 * Popisek příběhu dole přes obraz. Dlouhý se usekne na [CAPTION_LINES] řádků a **ťuknutím se
 * rozbalí** (příběh mezitím stojí) — do poloviny výšky, dál se posouvá; další ťuknutí ho sbalí.
 * Krátký popisek ťuknutí nebere, to dál přepíná příběhy.
 */
@Composable
internal fun StoryCaption(caption: String, expanded: Boolean, onExpandedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var overflows by remember(caption) { mutableStateOf(false) }
    val expandLabel = stringResource(Res.string.story_caption_expand)
    val collapseLabel = stringResource(Res.string.story_caption_collapse)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxHeight = maxHeight
        Text(
            caption,
            color = ON_SCRIM,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = if (expanded) Int.MAX_VALUE else CAPTION_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    if (expanded) {
                        // Nahoře z průhledné: ostrá hrana podkladu přes obraz vypadala jako cizí panel.
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            EXPANDED_SHADE_FADE to Color.Black.copy(alpha = EXPANDED_SHADE_ALPHA),
                            1f to Color.Black.copy(alpha = EXPANDED_SHADE_ALPHA),
                        )
                    } else {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = SHADE_ALPHA)))
                    },
                )
                .then(if (expanded) Modifier.heightIn(max = maxHeight * EXPANDED_CAPTION_HEIGHT).verticalScroll(rememberRestoringScrollState()) else Modifier)
                .then(
                    if (overflows || expanded) {
                        Modifier.clickable(onClickLabel = if (expanded) collapseLabel else expandLabel) { onExpandedChange(!expanded) }
                    } else {
                        Modifier
                    },
                )
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
                .padding(horizontal = 16.dp, vertical = 20.dp),
        )
    }
}

/**
 * Obsah příběhu a jeho průběh. Fotka běží [PHOTO_DURATION_MS] od chvíle, kdy je stažená; video
 * tak dlouho, jak hraje. Kde video přehrát nejde (desktop), stojí náhled po délku videa.
 */
@Composable
internal fun BoxScope.StoryContent(
    story: MessageMedia.Story?,
    live: LiveStoryState?,
    liveSupported: Boolean,
    active: Boolean,
    paused: Boolean,
    restart: Int,
    muted: Boolean,
    onProgress: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    val currentPaused by rememberUpdatedState(paused)
    /*
     * Se čtečkou obrazovky příběh sám neodjíždí: fotka stojí, video po dohrání zůstane. Šest
     * vteřin čtečka nestihne — uživatel se k obsahu prstem teprve hledá. Dál se jde akcí
     * „Další" (`customActions`) nebo ťuknutím.
     */
    val screenReader by rememberUpdatedState(rememberScreenReaderEnabled())
    val currentMuted by rememberUpdatedState(muted)
    val finish by rememberUpdatedState(onFinished)
    val media = story?.content
    when {
        story == null -> LoadingIndicator(color = ON_SCRIM, modifier = Modifier.align(Alignment.Center))

        story.live != null && liveSupported -> LiveStoryContent(live, active, paused, onProgress, onFinished)

        media is MessageMedia.Video -> {
            val file = if (active) rememberFileState(media.fileId) else FileState.Pending
            val path = (file as? FileState.Ready)?.path
            val player = if (active) rememberVideoPlayer() else null
            var playing by remember(media.fileId) { mutableStateOf(false) }
            if (!playing) {
                RemoteImage(
                    fileId = media.thumbnailFileId ?: media.fileId,
                    placeholder = media.minithumbnail,
                    contentScale = ContentScale.Crop,
                    background = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (player != null && path != null) {
                VideoSurface(player, Modifier.fillMaxSize())
                // Hudba hraje s videem a bez vlastního audio focusu (viz `StoryMusic`).
                story.music?.let { music ->
                    StoryMusic(music, restart, muted, audioFocus = false, shouldPlay = { player.isPlaying })
                }
                LaunchedEffect(player, muted) { player.setMuted(muted) }
                LaunchedEffect(player, path, restart) {
                    player.load(path, muted = currentMuted)
                    player.play()
                    var fallbackMs = 0L
                    var last = withFrameMillis { it }
                    while (true) {
                        val now = withFrameMillis { it }
                        val delta = now - last
                        last = now
                        if (player.isFailed) {
                            // Desktop přehrávač nemá: náhled stojí po délku videa.
                            if (!currentPaused) fallbackMs += delta
                            val total = media.durationSeconds.coerceAtLeast(1) * 1000L
                            onProgress((fallbackMs.toFloat() / total).coerceIn(0f, 1f))
                            if (fallbackMs >= total) break
                            continue
                        }
                        if (currentPaused && player.isPlaying) player.pause()
                        if (!currentPaused && !player.isPlaying && !player.isEnded) player.play()
                        if (player.isPlaying) playing = true
                        val duration = player.durationMs
                        if (duration > 0) onProgress((player.positionMs.toFloat() / duration).coerceIn(0f, 1f))
                        if (player.isEnded) break
                    }
                    if (!screenReader) finish()
                }
            }
        }

        else -> {
            val photo = media as? MessageMedia.Photo
            when {
                photo != null -> RemoteImage(
                    fileId = photo.fullFileId,
                    thumbnailFileId = photo.fileId,
                    placeholder = photo.minithumbnail,
                    contentScale = ContentScale.Crop,
                    background = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                )

                else -> Text(
                    stringResource(if (story.isLive) Res.string.story_live_unsupported else Res.string.story_unavailable),
                    color = ON_SCRIM,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
            if (active) {
                // Fotka se počítá od chvíle, kdy je vidět; text bez obsahu hned.
                val ready = photo == null || rememberFileState(photo.fullFileId) is FileState.Ready
                val music = story.music?.takeIf { photo != null }
                // Hudba, která nehraje (desktop, soubor nejde stáhnout), vrátí fotce šest vteřin.
                var musicUnavailable by remember(story.storyId, restart) { mutableStateOf(false) }
                if (music != null && !musicUnavailable) {
                    // Fotka s hudbou stojí, dokud hudba hraje; průběh i konec dává hudba.
                    StoryMusic(
                        music = music,
                        restart = restart,
                        muted = muted,
                        audioFocus = true,
                        shouldPlay = { ready && !currentPaused },
                        onProgress = onProgress,
                        onFinished = { if (!screenReader) finish() },
                        onUnavailable = { musicUnavailable = true },
                    )
                } else {
                    LaunchedEffect(story.storyId, ready, restart) {
                        if (!ready) return@LaunchedEffect
                        var elapsed = 0L
                        var last = withFrameMillis { it }
                        while (elapsed < PHOTO_DURATION_MS) {
                            val now = withFrameMillis { it }
                            if (!currentPaused && !screenReader) elapsed += now - last
                            last = now
                            onProgress(elapsed.toFloat() / PHOTO_DURATION_MS)
                        }
                        finish()
                    }
                }
            }
        }
    }
}

/** Jak dlouho stojí fotka, než se jde dál. */
private const val PHOTO_DURATION_MS = 6_000L

/** Rozbalený popisek: kolik výšky příběhu smí zabrat, než se začne posouvat. */
private const val EXPANDED_CAPTION_HEIGHT = 0.5f

/** Rozbalený popisek leží na tmavším podkladu — přes celou výšku textu, ne jen dole. */
private const val EXPANDED_SHADE_ALPHA = 0.75f

/** Kde (v podílu výšky rozbaleného popisku) podklad dosáhne plné tmy. */
private const val EXPANDED_SHADE_FADE = 0.15f

internal const val SHADE_ALPHA = 0.5f
private const val CAPTION_LINES = 6
