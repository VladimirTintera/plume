package eu.tintera.plume.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.video.VideoScrub
import eu.tintera.plume.video.VideoSession
import eu.tintera.plume.video.VideoState
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.VideoStoryboard
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.tv_seek_delta_back
import eu.tintera.plume.resources.tv_seek_delta_forward
import eu.tintera.plume.resources.tv_time_chapter
import eu.tintera.plume.video.StoryboardFrame
import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.chapterAt
import eu.tintera.plume.video.frameAt
import eu.tintera.plume.video.parseStoryboardMap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Storyboard připravený ke kreslení: dlaždice z mapy a celý obrázek v původní velikosti. */
class TvStoryboard(val frames: List<StoryboardFrame>, val image: ImageBitmap, val tileWidth: Int, val tileHeight: Int)

/**
 * Stáhne a přečte storyboard videa (`MessageVideo.storyboards`, jen u delších videí): mapu
 * (`parseStoryboardMap` v `core`, sdílená s telefonem) a obrázek s dlaždicemi. Dokud nejsou oba,
 * je `null` a přetáčení je bez náhledu, jen s časem.
 *
 * Obrázek se dekóduje v PŮVODNÍ velikosti (`rememberImage` s nekonečným cílem nezmenšuje):
 * zmenšený by posunul souřadnice dlaždic z mapy. Je jeden pro celé video, takže přetáčení jen
 * posouvá výřez.
 */
@Composable
fun rememberTvStoryboard(storyboard: VideoStoryboard?): TvStoryboard? {
    val files = koinInject<FileRepository>()
    val frames by produceState<List<StoryboardFrame>?>(null, storyboard) {
        value = null
        if (storyboard == null) return@produceState
        val path = files.file(storyboard.mapFileId).filterIsInstance<FileState.Ready>().first().path
        value = withContext(Dispatchers.IO) {
            runCatching { parseStoryboardMap(File(path).readText()) }.getOrDefault(emptyList())
        }
    }
    val image = rememberImage(storyboard?.imageFileId, Int.MAX_VALUE)
    val loadedFrames = frames?.takeIf { it.isNotEmpty() } ?: return null
    if (image == null) return null
    return TvStoryboard(loadedFrames, image, storyboard!!.tileWidth, storyboard.tileHeight)
}

/**
 * Náhled přetáčení hrajícího videa: cíl s kapitolou, posun od místa, odkud se přetáčí, a snímek
 * ze storyboardu, nebo (bez něj) z náhledového přehrávače ([rememberScrubThumbnail]).
 */
@Composable
fun ScrubPreview(session: VideoSession, state: VideoState, storyboard: TvStoryboard?, chapters: List<VideoChapter>, scrub: VideoScrub, hint: String) {
    val targetMs = scrub.targetMs
    // V náhledu přetáčení i název kapitoly, kam se skočí.
    val title = chapters.chapterAt(targetMs)?.title?.takeIf { it.isNotBlank() }
    val label = title?.let { stringResource(Res.string.tv_time_chapter, targetMs.asClock(), it) } ?: targetMs.asClock()
    val thumbnail = if (storyboard == null) rememberScrubThumbnail(session, state) else null
    val shown = thumbnail?.followTarget(session, targetMs) ?: false
    val storyboardFrame = storyboard?.frames?.frameAt(targetMs)
    val frame: (@Composable () -> Unit)? = if (storyboard != null && storyboardFrame != null) {
        { StoryboardFrameImage(storyboard, storyboardFrame) }
    } else if (thumbnail != null) {
        { ThumbnailFrame(thumbnail, shown, session.video.width, session.video.height) }
    } else {
        null
    }
    SeekPreview(frame, label, delta = seekDelta(targetMs - scrub.fromMs), hint = hint)
}

/** Posun „−5:00" / „+0:30" od místa, odkud se přetáčí; nulový `null`. */
@Composable
private fun seekDelta(deltaMs: Long): String? {
    // Zaokrouhleno na vteřiny, jak je ukazuje čas: „−0:00" by nic neříkalo.
    val seconds = deltaMs / 1000
    if (seconds == 0L) return null
    val clock = (kotlin.math.abs(seconds) * 1000).asClock()
    return stringResource(if (seconds < 0) Res.string.tv_seek_delta_back else Res.string.tv_seek_delta_forward, clock)
}

/**
 * Náhled nad posuvníkem při přetáčení: snímek v cíli ([frame], je-li), pod ním čas, kam se skočí,
 * s posunem ([delta]), a nápověda. Do posuvníku ho klade [seekPreviewAbove]: stojí nad místem,
 * kam se míří, a nevyjede z jeho šířky.
 */
@Composable
fun SeekPreview(
    frame: (@Composable () -> Unit)?,
    label: String,
    /** O kolik se posune („−5:00"); `null` = nikam. */
    delta: String?,
    /** Nápověda pod časem (jak cíl potvrdit nebo zrušit); `null` = žádná. */
    hint: String? = null,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (frame != null) {
            frame()
            Spacer(Modifier.height(8.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = Color.Black)
            if (delta != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    delta,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = Color.Black.copy(alpha = 0.6f),
                )
            }
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                hint,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

/** Dlaždice storyboardu: výřez z jednoho velkého obrázku. */
@Composable
private fun StoryboardFrameImage(storyboard: TvStoryboard, frame: StoryboardFrame) {
    val height = SEEK_PREVIEW_WIDTH * storyboard.tileHeight / storyboard.tileWidth.coerceAtLeast(1)
    Canvas(Modifier.size(SEEK_PREVIEW_WIDTH, height).frameStyle()) {
        drawImage(
            image = storyboard.image,
            srcOffset = IntOffset(frame.left, frame.top),
            srcSize = IntSize(storyboard.tileWidth, storyboard.tileHeight),
            dstSize = size.roundToIntSize(),
        )
    }
}

/**
 * Snímek z náhledového přehrávače. Okénko je v rozvržení pořád (plocha musí existovat, aby do ní
 * přehrávač snímek nakreslil), jen průhledné, dokud snímek v cíli není ([shown]); čas pod ním
 * se tím neposouvá, náhled roste nahoru od průběhu.
 */
@Composable
private fun ThumbnailFrame(thumbnail: ScrubThumbnailPlayer, shown: Boolean, width: Int, height: Int) {
    val aspect = if (width > 0 && height > 0) width.toFloat() / height else 16f / 9f
    // Svislé video by bylo vysoké přes půl obrazovky: strop výšky, šířka podle něj.
    val frameHeight = minOf(SEEK_PREVIEW_WIDTH / aspect, SEEK_PREVIEW_MAX_HEIGHT)
    key(thumbnail) {
        ScrubThumbnailSurface(
            thumbnail,
            Modifier.size(frameHeight * aspect, frameHeight).alpha(if (shown) 1f else 0f).frameStyle(),
        )
    }
}

private fun Modifier.frameStyle(): Modifier {
    val shape = RoundedCornerShape(12.dp)
    return clip(shape).background(Color.Black).border(2.dp, Color.White, shape)
}

/**
 * Položí obsah NAD prvek (posuvník) do místa [fraction] jeho šířky, vystředěný a sevřený do
 * jeho okrajů, s mezerou [gap]. Obsah se měří bez omezení a místo v rozvržení nebere — posuvník
 * kvůli náhledu nezmění výšku a řádek s časy neposkočí.
 */
fun Modifier.seekPreviewAbove(fraction: Float, gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = constraints.maxWidth
    layout(0, 0) {
        val x = (fraction * width - placeable.width / 2f).toInt().coerceIn(0, (width - placeable.width).coerceAtLeast(0))
        placeable.place(x, -placeable.height - gap.roundToPx())
    }
}

/** Šířka snímku při přetáčení (na TV 540 dp výšky: snímek 16 : 9 kolem 135 dp). */
private val SEEK_PREVIEW_WIDTH = 240.dp

/** Nejvyšší snímek (svislé video), aby náhled nezakryl půl obrazu. */
private val SEEK_PREVIEW_MAX_HEIGHT = 180.dp
