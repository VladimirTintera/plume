package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.MediaCover
import eu.tintera.plume.ui.model.isSelfDestruct
import androidx.compose.foundation.Image
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.ui.model.origins
import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.ui.components.chatTitle
import eu.tintera.plume.ui.model.formatDuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.tv.material3.Icon
import eu.tintera.plume.resources.play_arrow_24dp
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.resources.Res

/**
 * Snímek bez popisku a citace: holý na ploše konverzace, bez bubliny — bublina kolem obrázku
 * nemá co ohraničovat a jen přidává rám (jako na telefonu a v Google Zprávách). Jméno odesílatele
 * nad snímkem je odsazené jako text v bublině. Fokus nese rámeček po tvaru snímku.
 *
 * **Čas na snímku NENÍ** (dřív pilulka v rohu): leží vedle snímku jako u každé jiné zprávy
 * ([MessageWithMeta]), jen u zaostřené. Pilulka zakrývala roh fotky trvale a byla jediná
 * výjimka z pravidla „metadata mimo obsah"; snímek je pevný obdélník, takže místo vedle něj
 * funguje stejně jako u bubliny.
 */
@Composable
internal fun BareMedia(album: List<ChatMessage>, sender: String?, focused: Boolean, selected: Int?, shapes: BubbleShapes) {
    val colors = MaterialTheme.colorScheme
    val message = album.first()
    Column(horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start) {
        if (sender != null) {
            Text(
                sender,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            )
        }
        Box(
            Modifier
                .focusRing(focused, shapes.ring)
                .clip(shapes.bubble),
        ) {
            VisualMedia(album, selected = selected)
        }
    }
}

/**
 * Snímek s popiskem, citací nebo značkou původu: JEDNA karta v barvě bubliny (anatomie karty,
 * `MessageCardParts` z :client:ui-model) — nahoře hlavička (citace v tónovém dílu, jméno, značky
 * původu), pod ní snímek od kraje ke kraji (bez vlastního zaoblení, ořezává karta) a pod ním
 * popisek. Čas a reakce jsou mimo kartu ([MessageWithMeta]).
 *
 * Hlavička a popisek mají přesně šířku snímku ([SectionedCard] se snímkem jako kotvou, jako
 * telefon a hodinky), jinak by se dlouhý popisek roztáhl vedle úzké fotky. Dřív to tu dělalo
 * `IntrinsicSize.Min`, které stálo na tom, že snímek má pevnou šířku.
 */
@Composable
internal fun MediaCard(
    album: List<ChatMessage>,
    caption: AnnotatedString,
    sender: String?,
    origins: List<MessageOrigin>,
    quote: ChatMessage?,
    chatTitle: String,
    container: Color,
    content: Color,
    focused: Boolean,
    selected: Int?,
    shapes: BubbleShapes,
) {
    val colors = MaterialTheme.colorScheme
    SectionedCard(shape = shapes.bubble, color = container, modifier = Modifier.focusRing(focused, shapes.ring)) {
        if (quote != null) {
            section(colors.tertiaryContainer) { ReplyQuoteHeader(sender, quote, chatTitle, album.firstNotNullOfOrNull { it.replyQuote }) }
        }
        section {
            Column(Modifier.fillMaxWidth()) {
                if (quote == null && sender != null) {
                    Text(
                        sender,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (origins.isNotEmpty()) 0.dp else 8.dp),
                    )
                }
                if (origins.isNotEmpty()) {
                    OriginLabels(origins, content, Modifier.padding(start = 16.dp, end = 16.dp, top = if (sender != null && quote == null) 4.dp else 12.dp, bottom = 8.dp))
                }
            }
        }
        section(Color.Transparent, anchor = true) { VisualMedia(album, selected = selected) }
        if (caption.isNotBlank()) {
            section {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = content,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
                )
            }
        }
    }
}

/**
 * Snímek zprávy bez vlastního rámu (tvar dává holý snímek nebo karta): album jako mřížka,
 * fotka, nebo video.
 */
@Composable
private fun VisualMedia(album: List<ChatMessage>, selected: Int? = null) {
    val message = album.first()
    when {
        album.size > 1 -> AlbumGrid(album, selected)
        message.media is MessageMedia.Photo -> MessagePhoto(
            message.media as MessageMedia.Photo,
            mediaCover(message.id, message.media, message.isSelfDestruct),
            RectangleShape,
        )
        message.media is MessageMedia.Video -> MessageVideo(
            message.media as MessageMedia.Video,
            RectangleShape,
            cover = mediaCover(message.id, message.media, message.isSelfDestruct),
        )
    }
}

/**
 * Album v bublině: až čtyři náhledy ve dvou řadách po dvou, u posledního „+N" za ostatní.
 * Celé album se prochází v prohlížeči (OK na bublině), mřížka jen ukazuje, co v něm je.
 */
@Composable
private fun AlbumGrid(album: List<ChatMessage>, selected: Int?) {
    val media = album.filter { it.media != null }
    val shown = media.take(ALBUM_TILES)
    // Vybraná položka za posledním náhledem („+N") zvýrazní poslední náhled; které to je, říká
    // počítadlo nahoře.
    val highlighted = selected?.coerceAtMost(shown.lastIndex)
    Box {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEachIndexed { column, item ->
                        val position = row * 2 + column
                        AlbumTile(
                            item.media!!,
                            mediaCover(item.id, item.media, item.isSelfDestruct),
                            more = if (position == shown.lastIndex) media.size - shown.size else 0,
                            selected = position == highlighted,
                        )
                    }
                }
            }
        }
        if (selected != null) {
            Text(
                "${selected + 1} / ${media.size}",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun AlbumTile(media: MessageMedia, cover: MediaCover?, more: Int, selected: Boolean) {
    // Zakryté médium se ani nestahuje: dekódovaný obrázek by čekal v paměti na odkrytí.
    val fileId = when (media) {
        is MessageMedia.Photo -> media.fileId
        is MessageMedia.Video -> media.thumbnailFileId
        else -> null
    }?.takeIf { cover == null }
    val targetPx = with(LocalDensity.current) { ALBUM_TILE_HEIGHT.roundToPx() }
    val image = rememberImage(fileId, targetPx)
    Box(
        Modifier
            .width(ALBUM_TILE_WIDTH)
            .height(ALBUM_TILE_HEIGHT)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (cover != null) {
            MediaCoverBox(cover, media.minithumbnail, isVideo = media is MessageMedia.Video, modifier = Modifier.fillMaxSize(), hint = false)
        }
        if (selected) {
            Box(Modifier.fillMaxSize().border(4.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)))
        }
        if (media is MessageMedia.Video && cover == null) {
            Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        if (more > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Text("+$more", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
        }
    }
}

/**
 * Fotka v bublině: varianta pro bublinu (ne největší), zmenšená na šířku bubliny. Zakrytá
 * ([cover]) se nestahuje a místo ní je zakrytí v poměru stran fotky.
 */
@Composable
private fun MessagePhoto(photo: MessageMedia.Photo, cover: MediaCover?, shape: Shape = RoundedCornerShape(12.dp)) {
    if (cover != null) {
        val ratio = if (photo.width > 0 && photo.height > 0) photo.width.toFloat() / photo.height else 1f
        MediaCoverBox(
            cover,
            photo.minithumbnail,
            isVideo = false,
            modifier = Modifier.height(PHOTO_HEIGHT).width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f)).clip(shape),
        )
        return
    }
    val targetPx = with(LocalDensity.current) { PHOTO_HEIGHT.roundToPx() }
    val image = rememberImage(photo.fileId, targetPx)
    Box(
        Modifier
            .height(PHOTO_HEIGHT)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        image?.let {
            val ratio = it.width.toFloat() / it.height.coerceAtLeast(1)
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.height(PHOTO_HEIGHT).width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f)),
            )
        } ?: Spacer(Modifier.size(PHOTO_HEIGHT))
    }
}

/** Náhled videa v bublině: první snímek, uprostřed tlačítko přehrát, v rohu délka. */
@Composable
internal fun MessageVideo(
    video: MessageMedia.Video,
    shape: Shape = RoundedCornerShape(12.dp),
    /** Spoiler, citlivé nebo mizející: místo náhledu zakrytí ([MediaCoverBox]), délka zůstává. */
    cover: MediaCover? = null,
) {
    val targetPx = with(LocalDensity.current) { PHOTO_HEIGHT.roundToPx() }
    val thumbnail = rememberImage(video.thumbnailFileId.takeIf { cover == null }, targetPx)
    val watched = rememberWatched(video)
    val ratio = if (video.width > 0 && video.height > 0) video.width.toFloat() / video.height else 16f / 9f
    Box(
        Modifier
            .height(PHOTO_HEIGHT)
            .width(PHOTO_HEIGHT * ratio.coerceIn(0.5f, 2f))
            .clip(shape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        thumbnail?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (cover != null) {
            MediaCoverBox(cover, video.minithumbnail, isVideo = true, modifier = Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }
        // Rozkoukané: kde se skončilo i číslem — u hodinového videa je proužek po minutě
        // sledování pár bodů (jako na telefonu).
        Text(
            watched?.progressLabel() ?: video.durationSeconds.asDuration(),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        watched?.let { WatchedBar(it, Modifier.align(Alignment.BottomCenter)) }
    }
}

internal fun Int.asDuration(): String = formatDuration(this)

private val PHOTO_HEIGHT = 240.dp
private val ALBUM_TILE_WIDTH = 220.dp
private val ALBUM_TILE_HEIGHT = 150.dp
private const val ALBUM_TILES = 4
