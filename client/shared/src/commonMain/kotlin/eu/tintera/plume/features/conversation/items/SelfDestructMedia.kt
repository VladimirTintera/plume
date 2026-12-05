package eu.tintera.plume.features.conversation.items

import androidx.compose.material3.ShapeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.resources.Res
import androidx.compose.foundation.layout.Spacer
import eu.tintera.plume.core.telegram.SelfDestructType
import eu.tintera.plume.resources.content_expired_photo
import eu.tintera.plume.resources.content_expired_video
import eu.tintera.plume.resources.media_self_destruct_seconds
import eu.tintera.plume.resources.media_view_once
import eu.tintera.plume.resources.schedule_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription

/**
 * Odznak samozničujícího média (view-once nebo odpočet času).
 */
@Composable
internal fun SelfDestructBadge(
    selfDestructType: SelfDestructType?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.7f),
        contentColor = Color.White,
        modifier = modifier.padding(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.schedule_24dp),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            val text = when (selfDestructType) {
                is SelfDestructType.Timer -> stringResource(Res.string.media_self_destruct_seconds, selfDestructType.seconds)
                else -> stringResource(Res.string.media_view_once)
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/**
 * Řádek pro vypršelé samozničující médium.
 */
@Composable
internal fun ExpiredMediaRow(
    isVideo: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    Surface(
        shape = ShapeDefaults.Medium,
        color = background,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.schedule_24dp),
                contentDescription = null,
                // Akcent patří bublině: u odchozí zprávy je to `onPrimary`, který na vlastní
                // ploše řádku (`surfaceContainerHigh`) zmizí. Proto se ověřuje proti ní.
                tint = accentOn(
                    background = background,
                    accent = accent.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.primary,
                    fallback = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(if (isVideo) Res.string.content_expired_video else Res.string.content_expired_photo),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
