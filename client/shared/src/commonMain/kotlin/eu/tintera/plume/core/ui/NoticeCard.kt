package eu.tintera.plume.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.close_24dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Tónová role oznamovací karty nad seznamem chatů. Plocha je `…Container`, akcent (kruh s ikonou,
 * hlavní tlačítko) základní role — ověřený proti ploše ([accentOn]), protože v paletě se
 * zvýšeným kontrastem s ní splývá. `Tertiary` je oslava (narozeniny), `Secondary` rada,
 * `Error` problém s účtem, `Primary` vše ostatní.
 */
enum class NoticeTone { Primary, Secondary, Tertiary, Error }

/** Barvy karty: plocha, popředí, akcent a barva na něm. */
@Immutable
class NoticeColors(val container: Color, val content: Color, val accent: Color, val onAccent: Color)

@Composable
fun noticeColors(tone: NoticeTone): NoticeColors {
    val c = MaterialTheme.colorScheme
    val container: Color
    val content: Color
    val base: Color
    val onBase: Color
    when (tone) {
        NoticeTone.Primary -> { container = c.primaryContainer; content = c.onPrimaryContainer; base = c.primary; onBase = c.onPrimary }
        NoticeTone.Secondary -> { container = c.secondaryContainer; content = c.onSecondaryContainer; base = c.secondary; onBase = c.onSecondary }
        NoticeTone.Tertiary -> { container = c.tertiaryContainer; content = c.onTertiaryContainer; base = c.tertiary; onBase = c.onTertiary }
        NoticeTone.Error -> { container = c.errorContainer; content = c.onErrorContainer; base = c.error; onBase = c.onError }
    }
    val accent = accentOn(container, base, content)
    // Ustoupil-li akcent popředí plochy, kreslí se na něm barvou plochy.
    return NoticeColors(container, content, accent, if (accent == base) onBase else container)
}

/**
 * **Oznamovací karta nad seznamem chatů** (aktualizace, rada od Telegramu, zmrazený účet, nové
 * chaty ve složce, narozeniny, čeká na odpověď): plocha v tónové roli [tone], hlavička s ikonou
 * v kruhu akcentu, názvem a případně [text] pod ním, a pod hlavičkou [content] (tlačítka,
 * dlaždice [NoticeCardRow]). Šest karet si ji dřív skládalo samo, i s výpočtem akcentu.
 *
 * S [onHide] má hlavička vpravo křížek ([hideLabel] pro čtečku) a karta jde k pravému okraji
 * blíž (tlačítko má odsazení samo); bez něj karta nese akce dole a má dole méně místa, protože
 * tlačítka mají vlastní okraj.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NoticeCard(
    tone: NoticeTone,
    icon: DrawableResource,
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    onHide: (() -> Unit)? = null,
    hideLabel: String? = null,
    content: @Composable ColumnScope.(NoticeColors) -> Unit = {},
) {
    val colors = noticeColors(tone)
    Surface(
        shape = RoundedCornerShape(GROUP_CORNER),
        color = colors.container,
        contentColor = colors.content,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(if (onHide != null) HIDEABLE_PADDING else ACTIONS_PADDING),
            verticalArrangement = Arrangement.spacedBy(if (onHide != null) 8.dp else 12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(colors.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null, tint = colors.onAccent)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    text?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.content.copy(alpha = 0.8f))
                    }
                }
                onHide?.let { hide ->
                    IconButton(onClick = hide, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.close_24dp), contentDescription = hideLabel)
                    }
                }
            }
            content(colors)
        }
    }
}

/**
 * Dlaždice člověka nebo chatu na [NoticeCard]: avatar, název a řádek pod ním. Stojí na vlastní
 * ploše `groupRow`, ne přímo na kartě — barvy avatarů jsou container role, takže avatar v barvě
 * karty na ní zmizel (ověřeno na emulátoru: z „PS" zůstala jen písmena). Tvar dává
 * [noticeTileShape].
 */
@Composable
fun NoticeCardRow(
    avatarId: Long,
    title: String,
    avatarFileId: Int?,
    subtitle: String?,
    shape: Shape,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.groupRow)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(chatId = avatarId, title = title, avatarFileId = avatarFileId, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Krajní dlaždice na kartě zaoblené víc, vnitřní míň — jako skupiny řádků v seznamu chatů. */
fun noticeTileShape(index: Int, count: Int): Shape = RoundedCornerShape(
    topStart = if (index == 0) TILE_OUTER_CORNER else INNER_CORNER,
    topEnd = if (index == 0) TILE_OUTER_CORNER else INNER_CORNER,
    bottomStart = if (index == count - 1) TILE_OUTER_CORNER else INNER_CORNER,
    bottomEnd = if (index == count - 1) TILE_OUTER_CORNER else INNER_CORNER,
)

private val TILE_OUTER_CORNER = 16.dp
private val ACTIONS_PADDING = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
private val HIDEABLE_PADDING = PaddingValues(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 12.dp)
