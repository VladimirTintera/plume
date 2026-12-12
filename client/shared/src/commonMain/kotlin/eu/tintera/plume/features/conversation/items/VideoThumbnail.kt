package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.model.hasSpoilerCover
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoPositions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.koin.compose.koinInject
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.resources.check_circle_filled_24dp
import eu.tintera.plume.resources.media_video_downloaded
import eu.tintera.plume.resources.media_video_watched_of
import eu.tintera.plume.resources.media_video
import eu.tintera.plume.resources.play_arrow_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.video.positionKey

/**
 * Náhled videa v bublině nebo dlaždici alba: obrázek, uprostřed tlačítko přehrávání (u odesílaného
 * průběh nahrávání se zrušením) a vlevo dole délka. Přehrává se až v prohlížeči — v bublině by
 * se video pralo se scrollem a swipem na odpověď.
 *
 * V konverzaci ([LocalVideoDownload]) je vpravo nahoře stažení ([VideoDownloadButton]) a štítek
 * říká, jestli je video na disku: nestažené má za délkou velikost, stažené před ní fajfku. Stav
 * se jen sleduje (`observe`) — zjišťovat ho nesmí nic stahovat. Přehrát jde i nestažené (proud
 * v prohlížeči); stažené jde přehrát bez sítě a vytáhnout z okna ven.
 *
 * Náhled nese sdílený prvek `photoKey`, stejně jako fotka: v prohlížeči z něj video vyrůstá.
 */
@Composable
internal fun VideoThumbnail(
    video: MessageMedia.Video,
    messageId: Long,
    uploading: Boolean,
    onCancelUpload: () -> Unit,
    modifier: Modifier = Modifier,
    revealed: Boolean = true,
    isSelfDestruct: Boolean = false,
    /** Tvar, do kterého náhled ořezává volající — letí s ním do prohlížeče a zpátky. */
    shape: Shape? = null,
) {
    val spoilerStyle = rememberSpoilerBlurStyle()
    val shouldBlur = isSelfDestruct || (video.hasSpoilerCover && !revealed)
    // Mizející a zakryté video se nestahuje: tlačítko by obešlo, co skrytí chrání.
    val download = LocalVideoDownload.current?.takeIf { !uploading && !isSelfDestruct && revealed && !video.isSecret }
    val file = rememberFileState(video.fileId.takeIf { download != null }, download = false)
    val downloaded = download != null && file is FileState.Ready
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        video.thumbnailFileId?.let { thumbnail ->
            RemoteImage(
                fileId = thumbnail,
                placeholder = video.minithumbnail,
                contentDescription = stringResource(Res.string.media_video),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .sharedNavElement(photoKey(messageId), shape = shape, besidePanes = true)
                    .spoilerBlur(shouldBlur, revealed = false, spoilerStyle),
            )
        }
        if (uploading) {
            UploadIndicator(fileId = video.fileId, onCancel = onCancelUpload, modifier = Modifier.align(Alignment.Center), caption = true)
        } else if (isSelfDestruct) {
            SelfDestructBadge(
                selfDestructType = video.selfDestructType,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (revealed) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(UPLOAD_INDICATOR_SIZE)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(Res.drawable.play_arrow_24dp),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        if (!isSelfDestruct && video.hasSpoilerCover) {
            SpoilerOverlay(visible = !revealed, sensitive = video.isSensitive)
        }
        if (!isSelfDestruct && revealed && !video.isSecret) {
            WatchedBar(video, Modifier.align(Alignment.BottomStart))
        }
        if (download != null && !downloaded) {
            VideoDownloadButton(
                file = file,
                onDownload = { download.onDownload(messageId) },
                onCancel = { download.onCancel(messageId) },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        if (!isSelfDestruct && revealed) {
            val downloadedLabel = stringResource(Res.string.media_video_downloaded)
            Surface(
                shape = ShapeDefaults.Small,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    if (downloaded) {
                        Icon(
                            painterResource(Res.drawable.check_circle_filled_24dp),
                            contentDescription = downloadedLabel,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    // Nestažené: kolik dat stažení stojí, jako u souboru.
                    val size = if (download != null && !downloaded && video.sizeBytes > 0) fileSizeText(video.sizeBytes) else null
                    // Rozkoukané: kam až se dosledovalo, před délkou — číslem k proužku dole.
                    val watched = watchedPosition(video)?.let { position ->
                        stringResource(
                            Res.string.media_video_watched_of,
                            formatDuration((position.positionMs / 1000).toInt()),
                            formatDuration(video.durationSeconds),
                        )
                    }
                    Text(
                        text = listOfNotNull(watched ?: formatDuration(video.durationSeconds), size).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    )
                }
            }
        }
    }
}

/**
 * Kam až uživatel video dokoukal ([VideoPositions], klíč je soubor); `null` = nepamatuje se
 * (krátké, dokoukané, nestažené odeslané, mizející — [positionKey]). Čte proužek dole i odznak s časem.
 */
@Composable
private fun watchedPosition(video: MessageMedia.Video): VideoPosition? {
    val key = video.positionKey ?: return null
    val positions = koinInject<VideoPositions>()
    val all by positions.all.collectAsState()
    return remember(all, key) { all.firstOrNull { it.key == key } }
}

/**
 * Proužek přes spodek náhledu: kam až uživatel video dokoukal ([VideoPositions]), jako na
 * YouTube. Bílý na tmavé dráze jako posuvník v přehrávači — leží na libovolném obrázku a barva
 * z motivu by na něm nebyla čitelná. Jen u videí s pamatovanou pozicí, ostatní ho nemají vůbec.
 * Číslem totéž říká odznak s časem („12:34 / 1:02:08").
 */
@Composable
private fun WatchedBar(video: MessageMedia.Video, modifier: Modifier = Modifier) {
    val fraction = watchedPosition(video)?.fraction ?: return
    Box(
        modifier
            .fillMaxWidth()
            .height(WATCHED_BAR_HEIGHT)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Color.White))
    }
}

private val WATCHED_BAR_HEIGHT = 3.dp
