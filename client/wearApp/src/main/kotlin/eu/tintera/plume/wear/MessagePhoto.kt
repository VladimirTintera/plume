package eu.tintera.plume.wear

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CircleShape
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.ui.components.rememberFileBitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.telegram.Minithumbnail
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.Icon
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxScope
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.MessageMedia
import org.koin.compose.koinInject

/**
 * Fotka, kterou hodinky v bublině ukážou. Spoiler, citlivý obsah, tajný chat a mizející fotka
 * zůstávají slovem („Fotka"): odkrývání ani časovač hodinky nemají a ukázat je rovnou by
 * obešlo, co odesílatel (nebo server) chtěl.
 */
fun MessageMedia.shownPhoto(): MessageMedia.Photo? =
    (this as? MessageMedia.Photo)?.takeUnless { it.hasSpoiler || it.isSensitive || it.isSecret || it.selfDestructType != null }

/**
 * Fotka v bublině přes celou šířku bubliny, v poměru stran fotky. Hned se ukáže minináhled
 * (malý JPEG přímo ve zprávě, rozmazaný), po stažení varianta pro bublinu (`fileId`) —
 * dekódovaná rovnou zmenšená na šířku, hodinky mají málo paměti. Plnou variantu (`fullFileId`)
 * hodinky nestahují: displej má pár set pixelů a stahovala by se megabajty.
 *
 * Vysoká fotka se zastropuje na [MAX_HEIGHT_RATIO] šířky a zúží se s ní (ne ořízne) — viz
 * „Výšku obrázku nepočítej `aspectRatio`" v CLAUDE.md.
 */
@Composable
fun MessagePhoto(photo: MessageMedia.Photo, modifier: Modifier = Modifier, shape: Shape = PHOTO_SHAPE) {
    MessageImage(photo.fileId, photo.minithumbnail, photo.width, photo.height, onClick = null, modifier = modifier, opensViewer = true, shape = shape)
}

/**
 * Video jako náhled (`thumbnailFileId`, do 320 px) se značkou přehrát a délkou. Přehrávání na
 * hodinkách není — dekodér, zvuk do reproduktoru hodinek a stahování desítek megabajtů by
 * vydaly za samostatnou funkci; náhled aspoň řekne, co ve zprávě je. Ťuknutí patří bublině
 * (reakce), ne náhledu.
 */
@Composable
fun MessageVideo(video: MessageMedia.Video, modifier: Modifier = Modifier, shape: Shape = PHOTO_SHAPE) {
    MessageImage(video.thumbnailFileId, video.minithumbnail, video.width, video.height, onClick = null, modifier = modifier, shape = shape) {
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, modifier = Modifier.size(14.dp))
            Text(formatDuration(video.durationSeconds), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Obrázek v poměru stran přes šířku bubliny: minináhled hned, soubor [fileId] po stažení. */
@Composable
private fun MessageImage(
    fileId: Int?,
    minithumbnail: Minithumbnail?,
    sourceWidth: Int,
    sourceHeight: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    opensViewer: Boolean = false,
    /** Ořez snímku; v kartě zprávy `RectangleShape` — kraje ořezává celá karta. */
    shape: Shape = PHOTO_SHAPE,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val ratio = if (sourceWidth > 0 && sourceHeight > 0) sourceHeight.toFloat() / sourceWidth else 1f
        val width = if (ratio > MAX_HEIGHT_RATIO) maxWidth * (MAX_HEIGHT_RATIO / ratio) else maxWidth
        val height = width * ratio
        val widthPx = with(LocalDensity.current) { width.roundToPx() }
        val bitmap = fileId?.let { rememberPhotoBitmap(it, widthPx) }
        val preview = remember(minithumbnail) {
            minithumbnail?.let { BitmapFactory.decodeByteArray(it.jpeg, 0, it.jpeg.size)?.asImageBitmap() }
        }
        val image = bitmap ?: preview
        // Fotka se otevírá přes celý displej sdíleným prvkem (PhotoViewerHost); bez hostitele
        // (náhled videa, jiná obrazovka) je obrázek obyčejný.
        val transition = LocalPhotoTransition.current?.takeIf { opensViewer && fileId != null }
        val click = transition?.let { { it.open(OpenedPhoto(fileId!!, sourceWidth, sourceHeight, image)) } } ?: onClick
        Box(
            Modifier
                .size(width, height)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(if (click != null) Modifier.clickable(onClick = click) else Modifier),
        ) {
            image?.let {
                if (transition != null) {
                    SharedPhoto(transition, fileId!!, it, Modifier.size(width, height))
                } else {
                    Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(width, height))
                }
            }
            overlay()
        }
    }
}

/**
 * Dlaždice alba: snímek ořezaný na střed do tvaru, který dá [modifier] (čtverec, půlka), jinak
 * jako [MessagePhoto] — minináhled hned, zmenšená varianta po stažení, fotka se otevírá přes
 * celý displej. Video má značku přehrát. Skrytá fotka nebo video (spoiler, citlivé, mizející)
 * zůstane jen plochou: odkrývat hodinky neumí.
 */
@Composable
fun AlbumTile(media: MessageMedia?, modifier: Modifier = Modifier, overlay: @Composable BoxScope.() -> Unit = {}) {
    val photo = media?.shownPhoto()
    val video = media?.shownVideo()
    val fileId = photo?.fileId ?: video?.thumbnailFileId
    val minithumbnail = photo?.minithumbnail ?: video?.minithumbnail
    BoxWithConstraints(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        val bitmap = fileId?.let { rememberPhotoBitmap(it, constraints.maxWidth) }
        val preview = remember(minithumbnail) {
            minithumbnail?.let { BitmapFactory.decodeByteArray(it.jpeg, 0, it.jpeg.size)?.asImageBitmap() }
        }
        val image = bitmap ?: preview
        val transition = LocalPhotoTransition.current?.takeIf { photo != null }
        val click = transition?.let { { it.open(OpenedPhoto(photo!!.fileId, photo.width, photo.height, image)) } }
        Box(Modifier.fillMaxSize().then(if (click != null) Modifier.clickable(onClick = click) else Modifier)) {
            image?.let {
                if (transition != null) {
                    SharedPhoto(transition, photo!!.fileId, it, Modifier.fillMaxSize())
                } else {
                    Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            if (video != null) {
                Icon(
                    painterResource(Res.drawable.play_arrow_24dp),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f), CircleShape)
                        .padding(4.dp)
                        .size(16.dp),
                )
            }
            overlay()
        }
    }
}

/**
 * Samolepka bez bubliny: statická (`fileId`, WebP) rovnou, animovaná (TGS) a videosamolepka
 * (WebM) svým náhledem (`thumbnailFileId`) — přehrávání animací by na hodinkách stálo baterii
 * i výkon. Bez stažení emoji samolepky, ať místo prázdna něco je.
 */
@Composable
fun MessageSticker(sticker: MessageMedia.Sticker, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { STICKER_SIZE.roundToPx() }
    val bitmap = (sticker.fileId ?: sticker.thumbnailFileId)?.let { rememberPhotoBitmap(it, sizePx) }
    Box(modifier.size(STICKER_SIZE), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = sticker.emoji, contentScale = ContentScale.Fit, modifier = Modifier.size(STICKER_SIZE))
        } else {
            Text(sticker.emoji, style = MaterialTheme.typography.displayMedium)
        }
    }
}

/**
 * Video kolečko jako kulatý náhled ([VIDEO_NOTE_SIZE]) s délkou dole — bez bubliny, jako na
 * telefonu. Přehrávání na hodinkách není (stejně jako u videa); minináhled hned, náhled
 * (`thumbnailFileId`) po stažení.
 */
@Composable
fun MessageVideoNote(note: MessageMedia.VideoNote, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { VIDEO_NOTE_SIZE.roundToPx() }
    val bitmap = note.thumbnailFileId?.let { rememberPhotoBitmap(it, sizePx) }
    val preview = remember(note.minithumbnail) {
        note.minithumbnail?.let { BitmapFactory.decodeByteArray(it.jpeg, 0, it.jpeg.size)?.asImageBitmap() }
    }
    Box(
        modifier
            .size(VIDEO_NOTE_SIZE)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        (bitmap ?: preview)?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(VIDEO_NOTE_SIZE))
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, modifier = Modifier.size(14.dp))
            Text(formatDuration(note.durationSeconds), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Video, které hodinky ukážou náhledem; skryté (spoiler, citlivé, tajné, mizející) zůstává slovem. */
fun MessageMedia.shownVideo(): MessageMedia.Video? =
    (this as? MessageMedia.Video)?.takeUnless {
        it.hasSpoiler || it.isSensitive || it.isSecret || it.selfDestructType != null ||
            (it.thumbnailFileId == null && it.minithumbnail == null)
    }

/** Samolepka, kterou hodinky ukážou; citlivá zůstává slovem (odkrytí ťuknutím hodinky nemají). */
fun MessageMedia.shownSticker(): MessageMedia.Sticker? = (this as? MessageMedia.Sticker)?.takeUnless { it.isSensitive }

/**
 * Stáhne soubor a dekóduje ho zmenšený na [targetPx] (`rememberFileBitmap` z
 * `:client:ui-components`, totéž načítání jako televize; při změně souboru hned `null`).
 */
@Composable
fun rememberPhotoBitmap(fileId: Int, targetPx: Int): ImageBitmap? =
    rememberFileBitmap(koinInject<FileRepository>(), fileId, targetPx)

private const val MAX_HEIGHT_RATIO = 1.25f

private val STICKER_SIZE = 96.dp

private val VIDEO_NOTE_SIZE = 120.dp

/**
 * Obrázek v bublině jako jeden konec sdíleného prvku: dokud je fotka otevřená, bublina ho
 * nekreslí (kreslí ho prohlížeč) a při zavření se do ní vrátí. Místo v bublině drží rámeček
 * kolem, takže se konverzace pod prohlížečem nepohne.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedPhoto(transition: PhotoTransition, fileId: Int, image: ImageBitmap, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    with(transition.scope) {
        AnimatedVisibility(
            visible = transition.opened?.fileId != fileId,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // Během přechodu se kreslí ve vrstvě nad vším, mimo ořez bubliny — zaoblení zvlášť,
                // jinak měla fotka po dobu animace hranaté rohy.
                modifier = modifier.sharedElement(
                    rememberSharedContentState(photoElementKey(fileId)),
                    this@AnimatedVisibility,
                    clipInOverlayDuringTransition = OverlayClip(PHOTO_SHAPE),
                ),
            )
        }
    }
}

private val PHOTO_SHAPE = RoundedCornerShape(12.dp)
