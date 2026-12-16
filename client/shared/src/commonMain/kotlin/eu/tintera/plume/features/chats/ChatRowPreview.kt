package eu.tintera.plume.features.chats

import androidx.compose.foundation.layout.fillMaxSize
import eu.tintera.plume.ui.model.previewDelivery as deliveryInPreview
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.em
import eu.tintera.plume.core.telegram.ChatKind
import eu.tintera.plume.core.telegram.ChatPreviewThumbnail
import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.ui.BlurredThumbnail
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.ui.components.isSavedMessages
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.sender_you
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.chatLastMessageSource

/**
 * Kdo poslední zprávu napsal, jak to náhled v seznamu uvádí před textem („Jana: …", „Vy: …"),
 * nebo `null`. Stejně jako nalezené zprávy v hledání a poslední zpráva tématu.
 *
 * - **Ve skupině jméno**, protože píše víc lidí; v soukromém chatu a kanálu odesílatele říká
 *   název chatu.
 * - **U vlastní zprávy „Vy" všude kromě kanálu** — kanál píše jménem kanálu, ne uživatele.
 *   A kromě Uložených zpráv: tam je vlastní každá zpráva a „Vy:" by stálo u všech.
 * - **Oznámení se jménem ve větě předponu nedostane** („Jana se přidala") — byla by tam dvakrát.
 */
@Composable
internal fun ChatSummary.previewSender(): String? = when {
    !lastMessageShowsSender -> null
    lastMessageOutgoing -> stringResource(Res.string.sender_you).takeIf { kind != ChatKind.Channel && !isSavedMessages(id) }
    else -> lastMessageSender
}

/**
 * Stav doručení vlastní poslední zprávy, jak ho kreslí pod bublinou konverzace, nebo `null`
 * (pravidlo `previewDelivery` v `:client:ui-model`: Uložené zprávy bez stavu, kanál bez „přečteno").
 */
@Composable
internal fun ChatSummary.previewDelivery(): Delivery? = deliveryInPreview(isSavedMessages = isSavedMessages(id))

/** Klíč inline obsahu s obrázkem v náhledu; v jednom řádku je nejvýš jeden. */
internal const val PREVIEW_THUMBNAIL_KEY = "chat-preview-thumbnail"

/**
 * Obrázek v náhledu jako inline obsah textu, ne prvek vedle něj: stojí ZA jménem odesílatele
 * („Jana: ▣ Na chalupě") a s textem se zkracuje, jak se řádek zúží. Prvek v `Row` by jméno
 * odtrhl od textu, nebo by se jméno muselo kreslit zvlášť a zkracovat samo.
 */
internal fun previewThumbnailInlineContent(thumbnail: ChatPreviewThumbnail?): Map<String, InlineTextContent> =
    if (thumbnail == null) {
        emptyMap()
    } else {
        mapOf(
            PREVIEW_THUMBNAIL_KEY to InlineTextContent(
                Placeholder(
                    width = PREVIEW_THUMBNAIL_SIZE.em,
                    height = PREVIEW_THUMBNAIL_SIZE.em,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                ),
            ) { PreviewThumbnailImage(thumbnail) },
        )
    }

/**
 * Skrytý obrázek (spoiler, citlivý obsah) jen rozmazaný a nic se nestahuje — seznam je vidět
 * bez otevření chatu. Stejné pravidlo jako citace v konverzaci (`QuoteThumbnailImage`).
 */
@Composable
private fun PreviewThumbnailImage(thumbnail: ChatPreviewThumbnail) {
    val clipped = Modifier.fillMaxSize().clip(if (thumbnail.round) CircleShape else MaterialTheme.shapes.extraSmall)
    val fileId = thumbnail.fileId
    when {
        thumbnail.hidden || fileId == null -> thumbnail.placeholder?.let { BlurredThumbnail(it, clipped) }
        else -> RemoteImage(
            fileId = fileId,
            modifier = clipped,
            contentScale = ContentScale.Crop,
            background = MaterialTheme.colorScheme.surfaceContainerHighest,
            placeholder = thumbnail.placeholder,
        )
    }
}

/** Obrázek je o kus větší než písmo, jako vlastní emoji, aby na něm bylo něco vidět. */
private const val PREVIEW_THUMBNAIL_SIZE = 1.3f

/**
 * Náhled pod jménem v řádku chatu: poslední zpráva, činnost, koncept, nebo odložení.
 *
 * [lastMessageId] je vyplněné, jen když náhled ukazuje poslední zprávu: z něj pak při otevření
 * chatu vyroste její bublina v konverzaci (`chatLastMessageSource`).
 */
@Composable
internal fun ChatRowPreview(
    text: AnnotatedString,
    inlineContent: Map<String, InlineTextContent>,
    color: Color,
    lines: Int,
    chatId: Long,
    lastMessageId: Long?,
    holdHeight: Boolean,
) {
    Text(
        text = text,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .chatLastMessageSource(chatId, lastMessageId)
            // Jeden řádek se vejde do výšky avataru, řádek chatu tedy nemění výšku vůbec.
            .then(if (lines > 1) Modifier.smoothPreviewHeight(chatId, holdHeight) else Modifier),
    )
}

/**
 * Víceřádkový náhled má výšku podle obsahu a mění ji plynule, řádky pod ním jedou s ním.
 *
 * Effects spec, ne spatial: překmit výšky by rozkýval celý seznam pod řádkem. Při [holdHeight]
 * („píše…") drží poslední výšku: činnost je krátká a dlouhý náhled by se kvůli ní pokaždé
 * smrskl a zase roztáhl.
 */
@Composable
private fun Modifier.smoothPreviewHeight(chatId: Long, holdHeight: Boolean): Modifier {
    var settledHeight by remember(chatId) { mutableIntStateOf(0) }
    val minHeight = if (holdHeight) with(LocalDensity.current) { settledHeight.toDp() } else 0.dp
    return fillMaxWidth()
        .animateContentSize(MaterialTheme.motionScheme.defaultEffectsSpec())
        .heightIn(min = minHeight)
        .onSizeChanged { if (!holdHeight) settledHeight = it.height }
}
