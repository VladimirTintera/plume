package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.features.conversation.aspectRatio
import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.features.conversation.MAX_PHOTO_HEIGHT
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.ui.model.formatDuration
import eu.tintera.plume.features.conversation.photoFrame
import eu.tintera.plume.resources.Res
import eu.tintera.plume.core.ui.BlurredThumbnail
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.core.ui.grouped
import eu.tintera.plume.resources.star_filled_24dp
import eu.tintera.plume.resources.paid_media_items
import eu.tintera.plume.resources.paid_media_price
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Nezaplacené placené médium: rozmazaný náhled od serveru, uprostřed cena v hvězdách, v rohu
 * délka videa. Jedna položka má rámeček podle poměru stran jako fotka ([photoFrame]); víc
 * položek je mřížka jako album ([albumRowSizes]), s JEDNOU cenou přes celou mřížku — kupuje se
 * všechno naráz, cena u každé dlaždice by tvrdila, že jde koupit kus.
 *
 * **Rozmazání je jediné, co server dá** — soubor se vydá až po zaplacení, takže tu není co
 * stahovat ani co odkrývat. Ťuknutí vysvětlí, že odemknout to Plume zatím neumí.
 */
@Composable
internal fun PaidMediaPreview(
    media: MessageMedia.PaidMedia,
    shape: Shape,
    fillWidth: Boolean,
    modifier: Modifier = Modifier,
) {
    val description = pluralStringResource(
        Res.plurals.paid_media_price,
        media.starCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        media.starCount.toInt().grouped(),
    )
    val items = if (media.previews.size > 1) {
        pluralStringResource(Res.plurals.paid_media_items, media.previews.size, media.previews.size)
    } else {
        null
    }
    BoxWithConstraints {
        val single = media.previews.singleOrNull()
        val width = maxWidth
        val gridModifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics { contentDescription = listOfNotNull(items, description).joinToString(", ") }
        Box(
            if (single != null) {
                gridModifier.size(photoFrame(width, single.ratio(default = 1f), fillWidth))
            } else {
                gridModifier.width(width)
            },
            contentAlignment = Alignment.Center,
        ) {
            if (single != null) {
                PaidPreviewTile(single, Modifier.fillMaxSize())
            } else {
                PaidPreviewGrid(media.previews, width)
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
                contentColor = Color.White,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painterResource(Res.drawable.star_filled_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = media.starCount.toInt().grouped(),
                        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                    )
                }
            }
        }
    }
}

/** Mřížka náhledů placeného média; řádky a výšky jako u alba (viz `AlbumContent`). */
@Composable
private fun PaidPreviewGrid(previews: List<MessageMedia.PaidPreview>, width: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
        var start = 0
        albumRowSizes(previews.size).forEach { size ->
            val row = previews.subList(start, start + size)
            start += size
            val alone = row.singleOrNull()
            val height = if (alone != null) {
                (width / alone.ratio(default = 16f / 9f)).coerceAtMost(MAX_PHOTO_HEIGHT)
            } else {
                ((width - ALBUM_GAP * (size - 1)) / size).coerceAtMost(ALBUM_TILE_MAX_HEIGHT)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ALBUM_GAP)) {
                row.forEach { preview ->
                    PaidPreviewTile(preview, Modifier.weight(1f).height(height))
                }
            }
        }
    }
}

/** Jeden rozmazaný náhled; u videa délka v rohu. */
@Composable
private fun PaidPreviewTile(preview: MessageMedia.PaidPreview, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        preview.minithumbnail?.let { BlurredThumbnail(it, Modifier.fillMaxSize()) }
        if (preview.durationSeconds > 0) {
            Surface(
                shape = ShapeDefaults.Small,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            ) {
                Text(
                    text = formatDuration(preview.durationSeconds),
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** Poměr stran náhledu; bez rozměrů [default]. */
private fun MessageMedia.PaidPreview.ratio(default: Float): Float =
    aspectRatio(width, height, fallback = default)
