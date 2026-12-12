package eu.tintera.plume.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import eu.tintera.plume.resources.Res
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.tv.material3.Button
import eu.tintera.plume.resources.chat_24dp
import eu.tintera.plume.resources.description_24dp
import eu.tintera.plume.resources.format_list_bulleted_24dp
import eu.tintera.plume.resources.media_show_in_chat
import eu.tintera.plume.resources.picture_in_picture_alt_24dp
import eu.tintera.plume.resources.skip_next_24dp
import eu.tintera.plume.resources.skip_previous_24dp
import eu.tintera.plume.resources.tune_24dp
import eu.tintera.plume.resources.media_caption
import eu.tintera.plume.resources.media_chapters
import eu.tintera.plume.resources.tv_player_minimize
import eu.tintera.plume.resources.tv_player_next
import eu.tintera.plume.resources.tv_player_previous
import eu.tintera.plume.resources.tv_player_quality
import eu.tintera.plume.resources.tv_player_speed
import eu.tintera.plume.resources.tv_video_ad_open
import eu.tintera.plume.resources.sponsored_close
import eu.tintera.plume.resources.sponsored_info
import eu.tintera.plume.resources.open_in_new_24dp
import eu.tintera.plume.resources.close_24dp
import eu.tintera.plume.resources.info_24dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource

/**
 * Řada akcí pod průběhem (šipka dolů): reklama nad videem, když je vidět (otevřít, zavřít,
 * informace o sponzorovi), Předchozí, Další, Rychlost, Kvalita (jen má-li video víc
 * kvalit), Ukázat v chatu. Tlačítka jsou cíle fokusu, chodí se mezi nimi šipkami a OK je spustí;
 * šipka nahoru nebo Zpět řadu zavře (obsluhuje přehrávač).
 */
@Composable
fun PlayerActions(
    firstFocus: FocusRequester,
    /** Akce s reklamou nad videem, jsou první v řadě; `null` = žádná reklama. */
    ad: TvAdActions?,
    onPrevious: () -> Unit,
    /** `null` = ve frontě nic dalšího není (tlačítko zešedne). */
    onNext: (() -> Unit)?,
    speed: Float,
    onSpeed: () -> Unit,
    /** Hrající kvalita, `null` = video jinou nemá (tlačítko chybí). */
    quality: String?,
    onQuality: () -> Unit,
    /** `null` = video kapitoly nemá (tlačítko chybí). */
    onChapters: (() -> Unit)?,
    /** `null` = popisek se do lišty vešel celý (tlačítko chybí). */
    onCaption: (() -> Unit)?,
    onShowInChat: () -> Unit,
    onMinimize: () -> Unit,
) {
    // Osm tlačítek se na šířku televize nemusí vejít: řada roluje a zaostřené tlačítko si
    // do obrazu dosune sama (bring into view). Rolovací kontejner ale ořezává na své hranice
    // a zaostřené tlačítko z tv-material se zvětší (asi o 10 %) — krajní pak bylo useknuté
    // (Shield: levé zaostřené vlevo, pravé vpravo). Řada je proto o okraj širší, než kolik jí
    // dává rozvržení, a okraj vrací jako odsazení obsahu: tlačítka zůstanou zarovnaná
    // s průběhem nad nimi a zvětšené krajní se do okraje vejde.
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .layout { measurable, constraints ->
                val extra = ACTION_ROW_BLEED.roundToPx()
                val wider = constraints.copy(maxWidth = constraints.maxWidth + 2 * extra, minWidth = constraints.minWidth)
                val placeable = measurable.measure(wider)
                layout((placeable.width - 2 * extra).coerceAtLeast(0), placeable.height) { placeable.place(-extra, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ACTION_ROW_BLEED),
    ) {
        // Reklama napřed a s fokusem: řada se otevírá hlavně kvůli ní, když je vidět.
        if (ad != null) {
            PlayerActionButton(Res.drawable.open_in_new_24dp, stringResource(Res.string.tv_video_ad_open), ad.onOpen, Modifier.focusRequester(firstFocus))
            ad.onClose?.let { PlayerActionButton(Res.drawable.close_24dp, stringResource(Res.string.sponsored_close), it) }
            ad.onInfo?.let { PlayerActionButton(Res.drawable.info_24dp, stringResource(Res.string.sponsored_info), it) }
        }
        PlayerActionButton(
            Res.drawable.skip_previous_24dp,
            stringResource(Res.string.tv_player_previous),
            onPrevious,
            if (ad == null) Modifier.focusRequester(firstFocus) else Modifier,
        )
        PlayerActionButton(Res.drawable.skip_next_24dp, stringResource(Res.string.tv_player_next), onNext ?: {}, enabled = onNext != null)
        if (onChapters != null) PlayerActionButton(Res.drawable.format_list_bulleted_24dp, stringResource(Res.string.media_chapters), onChapters)
        val locale = LocalConfiguration.current.locales[0]
        PlayerActionButton(null, stringResource(Res.string.tv_player_speed, speedLabel(speed, locale)), onSpeed)
        if (quality != null) PlayerActionButton(Res.drawable.tune_24dp, stringResource(Res.string.tv_player_quality, quality), onQuality)
        if (onCaption != null) PlayerActionButton(Res.drawable.description_24dp, stringResource(Res.string.media_caption), onCaption)
        PlayerActionButton(Res.drawable.picture_in_picture_alt_24dp, stringResource(Res.string.tv_player_minimize), onMinimize)
        PlayerActionButton(Res.drawable.chat_24dp, stringResource(Res.string.media_show_in_chat), onShowInChat)
    }
}

@Composable
private fun PlayerActionButton(
    icon: DrawableResource?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Zaostřené tlačítko se do obrazu dosouvá i s okrajem: výchozí posun řady ho dorovná ke
    // kraji podle NEzvětšené velikosti a zvětšené pak přeteklo a uřízlo se (ověřeno na emulátoru
    // u posledního tlačítka; na Shieldu u krajních).
    val bring = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { ACTION_ROW_BLEED.toPx() }
    // Vypnuté tlačítko (Další bez fronty) tv-material nechává zaostřitelné: šipka na něm uvízla
    // a OK nic nedělalo (ověřeno na emulátoru). Fokus ho přeskočí.
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .bringIntoViewRequester(bring)
            .onSizeChanged { size = it }
            .onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch { bring.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat())) }
                }
            }
            .focusProperties { canFocus = enabled },
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge.tabularNums(), maxLines = 1)
    }
}

/** „1,25" česky, „1.25" anglicky — číslo podle jazyka aplikace, bez zbytečných nul. */
internal fun speedLabel(speed: Float, locale: java.util.Locale): String =
    java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 }.format(speed)

/** O kolik řada akcí přesahuje do stran, aby se do ní vešlo zvětšené zaostřené krajní tlačítko. */
private val ACTION_ROW_BLEED = 24.dp
