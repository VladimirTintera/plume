package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.play_arrow_24dp
import eu.tintera.plume.ui.model.formatDuration
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Štítek v rohu dlaždice média (galerie, sdílená média v profilu, přílohy před odesláním):
 * ikona [icon], text [text], nebo obojí. Bílá na tmavé pilulce, ne barva z motivu — leží na
 * libovolném obrázku a jen tak je čitelný na světlém i tmavém snímku. Odstup od rohu dává
 * volající (`padding` v [modifier]). Čísla jsou tabulková, délka se při změně nehoupe.
 *
 * Dřív byl čtyřikrát, ve dvou podobách: lišta příloh měla zaoblený obdélník a jiné ztmavení.
 */
@Composable
fun MediaTileBadge(
    modifier: Modifier = Modifier,
    icon: DrawableResource? = null,
    text: String? = null,
    iconDescription: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = Color.Black.copy(alpha = MEDIA_BADGE_ALPHA),
        contentColor = Color.White,
        modifier = modifier,
    ) {
        // Ikona má v sobě vlastní okraj, text ne: vedle textu je odsazení do strany větší. Ikona
        // s textem je vyšší než každý zvlášť, svisle jí stačí míň.
        val vertical = if (icon != null && text != null) 1.dp else 2.dp
        Row(
            Modifier.padding(
                start = if (icon != null) 2.dp else 6.dp,
                end = if (text != null) 6.dp else 2.dp,
                top = vertical,
                bottom = vertical,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.let { Icon(painterResource(it), contentDescription = iconDescription, modifier = Modifier.size(16.dp)) }
            text?.let { Text(it, style = MaterialTheme.typography.labelSmall.tabularNumbers()) }
        }
    }
}

/** Video na dlaždici: ikona přehrání a délka („1:24"); bez známé délky jen ikona. */
@Composable
fun VideoDurationBadge(durationSeconds: Int, modifier: Modifier = Modifier, iconDescription: String? = null) {
    MediaTileBadge(
        modifier = modifier,
        icon = Res.drawable.play_arrow_24dp,
        text = durationSeconds.takeIf { it > 0 }?.let(::formatDuration),
        iconDescription = iconDescription,
    )
}

private const val MEDIA_BADGE_ALPHA = 0.55f
