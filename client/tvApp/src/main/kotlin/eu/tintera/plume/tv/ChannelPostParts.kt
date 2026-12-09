package eu.tintera.plume.tv

import eu.tintera.plume.ui.model.isSelfDestruct
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.attach_file_24dp
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.ui.model.describeText
import eu.tintera.plume.ui.model.origins
import org.jetbrains.compose.resources.painterResource
import eu.tintera.plume.ui.model.ChannelPost

// Díly příspěvku kanálu, které nese bublina konverzace: citace, značky původu a přílohy jiné
// než fotka a video. Karta i detail příspěvku je dřív nekreslily — přeposlaný příspěvek vypadal
// jako vlastní a hlasovka nebo soubor s popiskem zmizely beze stopy.

/** Zpráva příspěvku s obsahem, který karta neukáže obrazem: hlasovka, hudba, soubor, poloha, anketa… */
internal val ChannelPost.attachment: ChatMessage?
    get() = messages.firstOrNull { message ->
        val media = message.media
        message.poll != null || message.checklist != null || message.widget != null ||
            (media != null && media !is MessageMedia.Photo && media !is MessageMedia.Video)
    }

/** Popis [attachment] jedním řádkem („Hlasová zpráva", jméno souboru, „Anketa: …"). */
internal val ChannelPost.attachmentLabel: UiText?
    get() = attachment?.let { it.description ?: it.media.describeText() }

/** Pod kartou: „Přeposláno od …" a „přes @bot" (album nese původ na první zprávě). */
@Composable
internal fun PostOriginLine(post: ChannelPost) {
    val origins = post.messages.first().origins()
    if (origins.isNotEmpty()) OriginLabels(origins, LocalContentColor.current)
}

/** Pod kartou s textem v plošce: příloha, o které by karta jinak mlčela (hlasovka, soubor s popiskem). */
@Composable
internal fun PostAttachmentLine(post: ChannelPost) {
    val label = post.attachmentLabel?.resolve()?.takeIf { it.isNotBlank() } ?: return
    MutedLabel(Res.drawable.attach_file_24dp, label, LocalContentColor.current)
}

/** Nad obsahem detailu: citace (příspěvek jako odpověď) a značky původu, jako hlavička bubliny. */
@Composable
internal fun PostHeader(post: ChannelPost, quote: ChatMessage?, chatTitle: String) {
    val origins = post.messages.first().origins()
    if (quote == null && origins.isEmpty()) return
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        quote?.let { QuoteCard(it, chatTitle) }
        if (origins.isNotEmpty()) OriginLabels(origins, LocalContentColor.current)
    }
}

/**
 * Přílohy příspěvku pod médiem: hlasovka, skladba, řádek s ikonou, kolečko, nebo „… · ukáže jen
 * telefon" (každá zpráva alba zvlášť — album souborů nebo skladeb). OK na detailu je pustí
 * ([mediaOpenAction] bere první zprávu příspěvku). Vrací `true`, když něco nakreslily.
 */
@Composable
internal fun postAttachments(post: ChannelPost, content: Color, focused: Boolean): Boolean {
    val attached = post.messages.filter { it.media !is MessageMedia.Photo && it.media !is MessageMedia.Video }
    var drew = false
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        attached.forEach { message ->
            val media = message.media
            if (media is MessageMedia.VideoNote) {
                // Hlavičku i prstenec fokusu nese celý detail, kolečko je jen obsah.
                VideoNoteBubble(message, media, sender = null, focused = false, header = false)
                drew = true
            } else if (messageAttachment(message, content, focused)) {
                drew = true
            }
        }
    }
    if (drew) Spacer(Modifier.height(12.dp))
    return drew
}

/** Médium detailu: první fotka nebo video příspěvku, pod ním zbytek alba ([AlbumStrip]). */
@Composable
internal fun PostDetailMedia(post: ChannelPost) {
    post.mediaMessages.firstOrNull()?.let { message ->
        val media = message.media
        val cover = mediaCover(message.id, media, message.isSelfDestruct)
        when {
            media is MessageMedia.Video -> MessageVideo(media, cover = cover)
            media is MessageMedia.Photo && cover != null -> MediaCoverBox(
                cover,
                media.minithumbnail,
                isVideo = false,
                modifier = Modifier.fillMaxWidth().height(DETAIL_MEDIA_HEIGHT).clip(RoundedCornerShape(16.dp)),
            )
            media is MessageMedia.Photo -> {
                val targetPx = with(LocalDensity.current) { DETAIL_MEDIA_HEIGHT.roundToPx() }
                rememberImage(media.fileId, targetPx)?.let {
                    Image(
                        it,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(DETAIL_MEDIA_HEIGHT).clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
            else -> {}
        }
        if (post.mediaMessages.size > 1) {
            Spacer(Modifier.height(12.dp))
            AlbumStrip(post.mediaMessages)
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Zbytek alba pod hlavním médiem: řada malých náhledů; celé album se prochází v prohlížeči (OK). */
@Composable
private fun AlbumStrip(media: List<ChatMessage>) {
    val targetPx = with(LocalDensity.current) { STRIP_HEIGHT.roundToPx() }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        media.drop(1).take(STRIP_TILES).forEachIndexed { index, message ->
            val item = message.media
            val cover = mediaCover(message.id, item, message.isSelfDestruct)
            val fileId = when (item) {
                is MessageMedia.Photo -> item.fileId
                is MessageMedia.Video -> item.thumbnailFileId
                else -> null
            }?.takeIf { cover == null }
            Box(
                Modifier.height(STRIP_HEIGHT).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                rememberImage(fileId, targetPx)?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                if (cover != null) {
                    MediaCoverBox(cover, item.minithumbnail, isVideo = item is MessageMedia.Video, modifier = Modifier.fillMaxSize(), hint = false, iconSize = 24.dp)
                }
                if (item is MessageMedia.Video && cover == null) {
                    Icon(painterResource(Res.drawable.play_arrow_24dp), contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                val more = media.size - 1 - STRIP_TILES
                if (index == STRIP_TILES - 1 && more > 0) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                        Text("+$more", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    }
                }
            }
        }
    }
}
private val DETAIL_MEDIA_HEIGHT = 320.dp
private val STRIP_HEIGHT = 96.dp
private const val STRIP_TILES = 5
