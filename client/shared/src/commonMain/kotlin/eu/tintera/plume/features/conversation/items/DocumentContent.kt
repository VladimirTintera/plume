package eu.tintera.plume.features.conversation.items

import androidx.compose.material3.ShapeDefaults
import eu.tintera.plume.core.ui.LocalAutoDownload
import eu.tintera.plume.features.conversation.loadsOriginalPreview
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.ui.model.DocumentKind
import eu.tintera.plume.ui.model.documentKind
import eu.tintera.plume.core.files.formatFileSize
import eu.tintera.plume.core.files.opensInViewer
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.label
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.features.conversation.photoFrame
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.ui.fileSizeText
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.image_24dp
import eu.tintera.plume.resources.document_open
import eu.tintera.plume.resources.play_arrow_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription

/**
 * Soubor v bublině: ikona (nebo náhled), název a velikost. Ťuknutí ho stáhne a otevře systémem.
 *
 * Během stahování je nad ikonou vlnitý kruh s průběhem — u velkého souboru je to jediná
 * informace, která se mění, a bez ní by ťuknutí vypadalo, že nic neudělalo. Odesílaný soubor
 * ukazuje průběh nahrávání a otevřít se nedá; ještě není kde.
 *
 * Ťuknutí i dlouhý stisk má řádek vlastní, takže nad souborem jde otevřít nabídka — stejná past
 * jako u fotky.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DocumentContent(
    document: MessageMedia.Document,
    messageId: Long,
    progress: Float?,
    uploading: Boolean,
    onCancelUpload: () -> Unit,
    onOpen: () -> Unit,
    onRequestMenu: () -> Unit,
    accent: Color,
) {
    val size = remember(document.sizeBytes) { formatFileSize(document.sizeBytes) }
    val kind = remember(document.fileName, document.mimeType) {
        documentKind(document.fileName, document.mimeType)
    }

    Row(
        Modifier
            .clip(ShapeDefaults.Medium)
            .contextClickable(
                enabled = !uploading,
                onClick = onOpen,
                onLongClick = onRequestMenu,
                onClickLabel = stringResource(Res.string.document_open),
            )
            .mediaDragOut(messageId, document.fileId, originalName = document.fileName, enabled = !uploading)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            val thumbnailFileId = document.thumbnailFileId
            when {
                uploading -> UploadIndicator(fileId = document.fileId, onCancel = onCancelUpload)
                // Citlivý náhled je rozostřený, bez štítku (na 48 dp se nevejde); ťuknutí na něj
                // ho odkryje, ťuknutí na název soubor otevře.
                thumbnailFileId != null -> SensitiveBox(
                    messageId = messageId,
                    hidden = document.isSensitive,
                    label = false,
                    onLongClick = onRequestMenu,
                ) { blur ->
                    DocumentThumbnail(
                        thumbnailFileId = thumbnailFileId,
                        kind = kind,
                        progress = progress,
                        modifier = blur,
                    )
                }
                else -> DocumentIcon(kind = kind, progress = progress, accent = accent)
            }
        }

        Column {
            Text(
                text = document.fileName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            val queued = if (uploading) rememberQueuedUpload(document.fileId) else null
            val sizeText = (if (uploading) rememberUploadSizeText(document.fileId) else null) ?: fileSizeText(size)
            Text(
                text = queued?.let { joinedQueueText(uploadQueuePosition(it), sizeText) } ?: sizeText,
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
            )
            // Na co soubor čeká, pod velikostí — v řádku vedle kolečka je místo jen na krátký text.
            queued?.let { uploadQueueWaiting(it) }?.let { waiting ->
                Text(
                    text = waiting,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Obrázek nebo video poslané jako soubor, VELKÉ — jako fotka, rámečkem podle poměru stran náhledu
 * ([photoFrame]). Název a velikost jsou pod snímkem v popisku (`MediaMessageItem`).
 *
 * Kreslí se originál, když se smí stáhnout sám ([loadsOriginalPreview]), jinak náhled od serveru;
 * ten je malý, ale rozmazaný snímek je pořád víc než ikona v řádku. U videa je uprostřed symbol
 * přehrání, jako u videa poslaného jako video. Ťuknutí otevře prohlížeč, a co ten neumí, systém —
 * pak se nad snímkem točí průběh stahování, bíle na závoji jako u nahrávání.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LargeDocumentPreview(
    document: MessageMedia.Document,
    messageId: Long,
    progress: Float?,
    uploading: Boolean,
    onCancelUpload: () -> Unit,
    onOpen: () -> Unit,
    onRequestMenu: () -> Unit,
    shape: Shape,
    fillWidth: Boolean,
) {
    val thumbnail = document.thumbnailFileId ?: return
    val kind = remember(document.fileName, document.mimeType) { documentKind(document.fileName, document.mimeType) }
    val inViewer = remember(document.fileName, document.mimeType) { opensInViewer(document.fileName, document.mimeType) }
    BoxWithConstraints {
        val frame = photoFrame(maxWidth, document.thumbnailWidth.toFloat() / document.thumbnailHeight.toFloat(), fillWidth)
        Box(
            Modifier
                .size(frame)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                // Z náhledu vyroste prohlížeč, stejně jako z fotky; co jde systému, neletí nikam.
                .then(if (inViewer) Modifier.sharedNavElement(photoKey(messageId), shape = shape, besidePanes = true) else Modifier)
                .contextClickable(
                    enabled = !uploading,
                    onClick = onOpen,
                    onLongClick = onRequestMenu,
                    onClickLabel = stringResource(Res.string.document_open),
                )
                .mediaDragOut(messageId, document.fileId, originalName = document.fileName, enabled = !uploading),
            contentAlignment = Alignment.Center,
        ) {
            val original = document.loadsOriginalPreview(LocalAutoDownload.current.maxFileBytes)
            RemoteImage(
                fileId = if (original) document.fileId else thumbnail,
                thumbnailFileId = thumbnail.takeIf { original },
                contentDescription = document.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            when {
                uploading -> UploadIndicator(fileId = document.fileId, onCancel = onCancelUpload, caption = UploadCaption.Full)
                progress != null -> Box(
                    Modifier.size(UPLOAD_INDICATOR_SIZE).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    DownloadProgress(progress = progress, color = Color.White)
                }
                kind == DocumentKind.Video -> Box(
                    Modifier.size(UPLOAD_INDICATOR_SIZE).clip(CircleShape)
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
        }
    }
}

/** Název a velikost souboru pod velkým náhledem ([LargeDocumentPreview]), v barvě [color]. */
@Composable
internal fun DocumentCaption(document: MessageMedia.Document, color: Color) {
    val size = remember(document.sizeBytes) { formatFileSize(document.sizeBytes) }
    Column {
        Text(
            text = document.fileName,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        Text(text = fileSizeText(size), style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.8f))
    }
}

/**
 * Náhled souboru místo ikony: čtvereček s malým zaoblením, u videa se symbolem přehrání.
 *
 * Náhled posílá server (u obrázku) nebo odesílatel, takže bývá jen u obrázků a videí — tedy
 * přesně tam, kde ikona obecného souboru o obsahu nic neřekne. Průběh stahování jde přes
 * náhled stejně jako u nahrávání: bílá na závoji, protože akcent bubliny by na fotce zanikl.
 */
@Composable
private fun DocumentThumbnail(thumbnailFileId: Int, kind: DocumentKind, progress: Float?, modifier: Modifier = Modifier) {
    Box(
        modifier.size(UPLOAD_INDICATOR_SIZE).clip(RoundedCornerShape(DOCUMENT_THUMBNAIL_CORNER)),
        contentAlignment = Alignment.Center,
    ) {
        RemoteImage(
            fileId = thumbnailFileId,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
        )
        when {
            progress != null -> {
                Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)))
                DownloadProgress(progress = progress, color = Color.White)
            }
            kind == DocumentKind.Video -> Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(Res.drawable.play_arrow_24dp),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Ikona souboru bez náhledu — podle druhu, ať je aspoň poznat, že jde o fotku nebo video. */
@Composable
private fun DocumentIcon(kind: DocumentKind, progress: Float?, accent: Color) {
    Box(
        Modifier
            .size(UPLOAD_INDICATOR_SIZE)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(
                when (kind) {
                    DocumentKind.Image -> Res.drawable.image_24dp
                    DocumentKind.Video -> Res.drawable.play_arrow_24dp
                    DocumentKind.Other -> Res.drawable.description_24dp
                },
            ),
            contentDescription = null,
            tint = accent,
        )
    }
    if (progress != null) DownloadProgress(progress = progress, color = accent)
}

/** Dokud TDLib nehlásí podíl, točí se neurčitě — stejně jako u nahrávání. */
@Composable
private fun DownloadProgress(progress: Float, color: Color) {
    if (progress <= 0f) {
        CircularWavyProgressIndicator(color = color, modifier = Modifier.size(UPLOAD_INDICATOR_SIZE))
    } else {
        CircularWavyProgressIndicator(
            progress = { progress },
            color = color,
            modifier = Modifier.size(UPLOAD_INDICATOR_SIZE),
        )
    }
}

/** Náhled souboru je řádek, ne snímek — zaoblení bubliny by z něj udělalo kolečko. */
private val DOCUMENT_THUMBNAIL_CORNER = 12.dp
