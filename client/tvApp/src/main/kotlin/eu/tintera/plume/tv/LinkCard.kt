package eu.tintera.plume.tv

import eu.tintera.plume.ui.components.SectionedCard
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.core.telegram.LinkPreview
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.ui.model.MessageOrigin
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.tv_instant_view_read
import eu.tintera.plume.ui.model.LINK_PREVIEW_DESCRIPTION_LINES
import eu.tintera.plume.ui.model.LINK_PREVIEW_TITLE_LINES
import eu.tintera.plume.ui.model.LinkCardPart
import eu.tintera.plume.ui.model.linkCardParts
import eu.tintera.plume.ui.model.siteLabel
import org.jetbrains.compose.resources.stringResource

/**
 * Zpráva s náhledem odkazu jako **karta ze dvou částí**, jako na telefonu: text zprávy v barvě
 * bubliny ([container]), velký obrázek přes celou šířku a popis webu v ploše `tertiaryContainer`
 * — díly a jejich pořadí z `linkCardParts` (:client:ui-model, totéž co telefon a hodinky).
 *
 * Dřív televize kreslila popis webu jako tónovaný blok UVNITŘ bubliny (karta v kartě), jinak než
 * telefon i než vlastní karta odpovědi (citace v tónované ploše nad textem, `ReplyQuoteHeader`).
 * Tvar nese celá karta ([SectionedCard] s tvarem [shape]), prstenec fokusu [modifier]; díly
 * uvnitř jsou rovné, spoj dílů je společný všem kartám ([eu.tintera.plume.ui.components.LocalCardJoin]).
 *
 * **Velký obrázek se ukazuje se stropem výšky** ([LINK_PHOTO_MAX_HEIGHT]): dřív se vynechával,
 * protože bublina s ním byla vyšší než obrazovka. Karta s ním má pevnou šířku
 * ([LINK_CARD_PHOTO_WIDTH]) — šířka podle obsahu (`IntrinsicSize.Max`) by se řídila rozměrem
 * bitmapy, která dorazí až po stažení, a karta by poskočila.
 */
@Composable
internal fun LinkPreviewSplitCard(
    preview: LinkPreview,
    text: AnnotatedString,
    sender: String?,
    origins: List<MessageOrigin>,
    container: Color,
    content: Color,
    shape: Shape,
    modifier: Modifier,
) {
    val parts = linkCardParts(preview)
    val width = if (LinkCardPart.Photo in parts) Modifier.width(LINK_CARD_PHOTO_WIDTH) else Modifier.width(IntrinsicSize.Max)
    val infoColor = MaterialTheme.colorScheme.tertiaryContainer
    SectionedCard(shape = shape, color = container, modifier = modifier.then(width)) {
        parts.forEach { part ->
            when (part) {
                LinkCardPart.Message -> section { LinkMessagePart(text, sender, origins, content) }
                LinkCardPart.Photo -> preview.photo?.let { photo -> section(Color.Transparent) { LinkLargePhoto(photo) } }
                LinkCardPart.Info -> section(infoColor) { LinkInfoPart(preview, thumbnail = preview.photo.takeIf { LinkCardPart.Photo !in parts }) }
            }
        }
    }
}

/** Text zprávy v barvě bubliny, se jménem odesílatele a značkami původu; prázdný díl se vynechá. */
@Composable
private fun LinkMessagePart(text: AnnotatedString, sender: String?, origins: List<MessageOrigin>, content: Color) {
    if (text.isEmpty() && sender == null && origins.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        if (sender != null) {
            Text(sender, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
        }
        if (origins.isNotEmpty()) {
            OriginLabels(origins, content)
            Spacer(Modifier.height(6.dp))
        }
        if (text.isNotEmpty()) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = content, inlineContent = rememberCustomEmojiContent(text))
        }
    }
}

@Composable
private fun LinkLargePhoto(photo: MessageMedia.Photo) {
    val ratio = if (photo.width > 0 && photo.height > 0) photo.height.toFloat() / photo.width else 9f / 16f
    val height = (LINK_CARD_PHOTO_WIDTH * ratio).coerceAtMost(LINK_PHOTO_MAX_HEIGHT)
    val px = with(LocalDensity.current) { LINK_CARD_PHOTO_WIDTH.roundToPx() }
    val bitmap = rememberImage(photo.fileId, px)
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(height))
    } else {
        // Místo pro obrázek hned, ať karta po stažení neposkočí.
        Spacer(Modifier.fillMaxWidth().height(height).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

/**
 * Popis webu v ploše `tertiaryContainer` (kreslí ji karta): web (název, jinak doména — `siteLabel`), titulek,
 * popis a u článku výzva „OK: číst v aplikaci"; malý obrázek vpravo, když není velký.
 * Barvy jsou dvojice `onTertiaryContainer` na `tertiaryContainer`, kterou M3 garantuje
 * (`tertiary` na ní v paletě se zvýšeným kontrastem mizí, viz CLAUDE.md).
 */
@Composable
private fun LinkInfoPart(preview: LinkPreview, thumbnail: MessageMedia.Photo?) {
    val colors = MaterialTheme.colorScheme
    val onInfo = colors.onTertiaryContainer
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            preview.siteLabel()?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = onInfo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            preview.title?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = onInfo, maxLines = LINK_PREVIEW_TITLE_LINES, overflow = TextOverflow.Ellipsis)
            }
            preview.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = onInfo.copy(alpha = 0.85f), maxLines = LINK_PREVIEW_DESCRIPTION_LINES, overflow = TextOverflow.Ellipsis)
            }
            if (preview.instantView) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(Res.string.tv_instant_view_read), style = MaterialTheme.typography.labelMedium, color = onInfo)
            }
        }
        thumbnail?.let { photo ->
            val px = with(LocalDensity.current) { LINK_THUMBNAIL.roundToPx() }
            rememberImage(photo.fileId, px)?.let {
                Image(
                    it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(LINK_THUMBNAIL).clip(if (preview.roundPhoto) CircleShape else RoundedCornerShape(12.dp)).align(Alignment.Top),
                )
            }
        }
    }
}

/** Šířka karty s velkým obrázkem (užší než nejširší bublina, `BUBBLE_MAX_WIDTH`). */
private val LINK_CARD_PHOTO_WIDTH = 560.dp

/** Strop výšky velkého obrázku: karta se i s textem a popisem musí vejít mezi hlavičku konverzace a tlačítko psaní (na emulátoru 1080p se s 300 i 160 dp nevešel text zprávy nad obrázkem; s třířádkovým popisem je prostor jen kolem 340 dp). */
private val LINK_PHOTO_MAX_HEIGHT = 120.dp

/** Malý obrázek vedle popisu webu (telefon má 56 dp, z gauče je potřeba víc). */
private val LINK_THUMBNAIL = 72.dp
