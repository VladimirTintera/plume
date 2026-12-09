package eu.tintera.plume.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import eu.tintera.plume.ui.components.RollingNumber
import eu.tintera.plume.ui.model.UNREAD_BADGE_MAX
import eu.tintera.plume.ui.model.UnreadMark
import eu.tintera.plume.ui.model.UnreadSignals
import eu.tintera.plume.ui.model.unreadBadgeText
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Odznaky vpravo v řádku chatu: značky (hlas v anketě, reakce, zmínka) a počet nepřečtených —
 * CO ukázat a co ztlumit, rozhoduje `unreadSignals` z ui-model, společné s telefonem. Dřív
 * televize ukazovala jen počet a zmínku ve skupině se stovkou nepřečtených nebylo poznat.
 *
 * Ručně označený jako nepřečtený bez počtu i značek ([UnreadSignals.markedOnly]) je tečka:
 * telefon ho nese tučným názvem, řádek na televizi tučné písmo nemá.
 */
@Composable
internal fun UnreadBadgeRow(signals: UnreadSignals, onInverse: Boolean) {
    if (signals.isEmpty && !signals.markedOnly) return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        signals.marks.forEach { UnreadMarkBadge(it, muted = signals.marksMuted, onInverse = onInverse) }
        if (signals.count > 0 || signals.markedOnly) UnreadBadge(signals.count, muted = signals.countMuted, onInverse = onInverse)
    }
}

/**
 * Odznak nepřečtených: vyplněná pilulka s počtem, jako na telefonu; s nulou tečka. Ztlumený má
 * odznak tlumený.
 *
 * **Na zaostřeném řádku ([onInverse]) `primaryContainer`, ne `primary`.** Zaostřený řádek má
 * plochu `inverseSurface` (světlou) a `primary` je v tmavém schématu taky světlý tón: odznak
 * s řádkem skoro splýval (kontrast kolem 1,4) a tečka bez počtu by zmizela. Tmavý
 * `primaryContainer` je táž barva jako avatar vedle.
 */
@Composable
private fun UnreadBadge(count: Int, muted: Boolean, onInverse: Boolean) {
    val (container, content) = badgeColors(muted, onInverse)
    Box(
        Modifier
            .heightIn(min = BADGE_SIZE)
            .widthIn(min = BADGE_SIZE)
            .background(container, CircleShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (count > 0) {
            // Přetáčí se jako na telefonu (RollingNumber z :client:ui-components), strop 999+.
            RollingNumber(
                count,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = content,
                format = { unreadBadgeText(it, maxCount = UNREAD_BADGE_MAX) },
            )
        }
    }
}

/** Kulatý odznak s ikonou značky, velký jako odznak s jednou číslicí; čtečce popis. */
@Composable
private fun UnreadMarkBadge(mark: UnreadMark, muted: Boolean, onInverse: Boolean) {
    val (container, content) = badgeColors(muted, onInverse)
    Box(Modifier.size(BADGE_SIZE).background(container, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(mark.icon), contentDescription = stringResource(mark.label), tint = content, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun badgeColors(muted: Boolean, onInverse: Boolean): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when {
        muted -> colors.surfaceVariant to colors.onSurfaceVariant
        onInverse -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.primary to colors.onPrimary
    }
}

private val BADGE_SIZE = 22.dp
