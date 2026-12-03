package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.GROUP_ITEM_SPACING
import eu.tintera.plume.core.ui.INNER_CORNER
import eu.tintera.plume.core.ui.animatedGroupItemShape
import eu.tintera.plume.core.ui.groupPress
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_banners_less
import eu.tintera.plume.resources.conversation_banners_more
import eu.tintera.plume.resources.expand_more_24dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Jeden řádek [BannerStack]: pruh nad konverzací (spam, videochat, připnuté…).
 *
 * [content] se kreslí i při odjezdu, kdy už [visible] je `false` — musí tedy kreslit poslední
 * známý stav, ne nic (proto pruhy v `ConversationBars` drží „poslední hodnotu").
 */
internal class BannerRow(
    /** Stálé jméno řádku; podle něj se pamatuje jeho tvar při odjezdu. */
    val key: String,
    val visible: Boolean,
    val content: @Composable () -> Unit,
)

/**
 * Pruhy nad konverzací jako **plovoucí blok zaoblených řádků** — tentýž jazyk jako bloky
 * v Nastavení a seznamu chatů (`groupItemShape`), jen ze skla: každý pruh je řádek bloku se
 * spárou [GROUP_ITEM_SPACING], velké zaoblení nesou krajní řádky, uvnitř jsou malá nároží
 * ([INNER_CORNER]) a stisknutý řádek se z bloku vyčlení ([animatedGroupItemShape]).
 *
 * Dřív měl každý pruh vlastní pilulku s okrajem 6 dp nahoře i dole; dva pruhy nad sebou
 * (připnuté a „Před rokem") zabraly víc než čtvrtinu výšky panelu a v mezeře mezi nimi
 * prosvítala ostrá zpráva. Napoprvé z nich byla jedna plocha s předělem — ta ale vypadala jako
 * cizí prvek vedle bloků, které jinde v aplikaci dělají totéž (skupina souvisejících řádků).
 *
 * - **[rows] jsou v pořadí priority** (to, co čeká na rozhodnutí nebo varuje, nahoře; to, co
 *   jen připomíná, dole). Vidět jsou nejvýš [COLLAPSED_ROWS]; zbytek schová řádek „Ještě N
 *   dalších", který blok rozbalí na místě. Nic důležitého tedy nevisí za ťuknutím:
 *   schovávají se jen pruhy s nejnižší prioritou, a jen když jich je víc.
 * - **Krajní nároží 28 dp** ([BANNER_OUTER_CORNER], ne 20 dp bloků v Nastavení): jeden řádek
 *   vysoký 56 dp je tak přesně pilulka, takže chat jen s připnutými vypadá jako dřív a jako
 *   ostatní plovoucí lišty konverzace.
 * - **Plochu (stín, sklo, hranu) kreslí blok, ne pruh** ([LocalInBannerStack],
 *   [FloatingBarSurface]) — tvar řádku závisí na sousedech, které pruh nezná. Každý řádek si
 *   ale nechá svou akci (⋮, ✕, seznam připnutých).
 * - **Stín má každý řádek svůj** (3 dp jako dřív pilulka): blok plave nad projíždějícími
 *   zprávami, a jeden stín kolem celého bloku by spáry mezi řádky zalil.
 */
@Composable
internal fun BannerStack(
    rows: List<BannerRow>,
    /** Mléčné sklo nad seznamem: plocha je průhledná, barvu i rozostření nese sklo. */
    glass: Modifier,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = rows.filter { it.visible }
    val hidden = (shown.size - COLLAPSED_ROWS).coerceAtLeast(0)
    val displayed = if (expanded) shown.size else shown.size.coerceAtMost(COLLAPSED_ROWS)
    val motion = MaterialTheme.motionScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        CompositionLocalProvider(LocalInBannerStack provides true) {
            rows.forEach { row ->
                val position = shown.indexOf(row)
                // Při odjezdu se kreslí poslední tvar, ať řádek neposkočí.
                val edges = remember(row.key) { booleanArrayOf(true, true) }
                if (position >= 0) {
                    edges[0] = position == 0
                    edges[1] = position == displayed - 1 && hidden == 0
                }
                AnimatedVisibility(
                    visible = position >= 0 && position < displayed,
                    enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    BannerSegment(first = edges[0], last = edges[1], glass = glass) { row.content() }
                }
            }
        }
        val lastHidden = remember { intArrayOf(0) }
        if (hidden > 0) lastHidden[0] = hidden
        AnimatedVisibility(
            visible = hidden > 0,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            BannerSegment(first = false, last = true, glass = glass) {
                BannerStackToggle(hidden = lastHidden[0], expanded = expanded, onExpandedChange = onExpandedChange)
            }
        }
    }
}

/**
 * Řádek bloku ze skla: tvar podle pozice ([first], [last]) a stisku, spára nad ním (krom
 * prvního), stín 3 dp. Okraj 6 dp nad blokem a pod ním dávají krajní řádky — prázdný blok tak
 * nezabírá nic.
 */
@Composable
private fun BannerSegment(first: Boolean, last: Boolean, glass: Modifier, content: @Composable () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val shape = animatedGroupItemShape(first = first, last = last, selected = false, pressed = pressed, outer = BANNER_OUTER_CORNER)
    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (first) BANNER_EDGE else GROUP_ITEM_SPACING, bottom = if (last) BANNER_EDGE else 0.dp),
    ) {
        Box(Modifier.groupPress { pressed = it }.clip(shape).then(glass).glassRim(shape)) { content() }
    }
}

/** Řádek „Ještě N dalších" / „Sbalit" na konci stohu. */
@Composable
private fun BannerStackToggle(hidden: Int, expanded: Boolean, onExpandedChange: (Boolean) -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onExpandedChange(!expanded) }
            .heightIn(min = BANNER_TOGGLE_HEIGHT)
            // Text pod nadpisy řádků (za odznakem `BarPill`), šipka pod jejich tlačítky.
            .padding(start = BANNER_TOGGLE_TEXT_INSET, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (expanded) {
                stringResource(Res.string.conversation_banners_less)
            } else {
                pluralStringResource(Res.plurals.conversation_banners_more, hidden, hidden)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painterResource(Res.drawable.expand_more_24dp),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp).rotate(rotation),
        )
    }
}

/**
 * Plocha plovoucího pruhu nad konverzací: průhledná `Surface` se stínem 3 dp a odsazením od
 * okrajů, uvnitř sklo a jeho hrana v tvaru [shape].
 *
 * **Uvnitř [BannerStack] plochu nekreslí** — je řádkem plochy stohu a dá jen obsah. Pruhy tak
 * zůstávají samostatně použitelné (a jejich kód se nemění podle toho, kde stojí).
 */
@Composable
internal fun FloatingBarSurface(
    shape: Shape,
    glass: Modifier,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalInBannerStack.current) {
        Box(modifier.fillMaxWidth()) { content() }
        return
    }
    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(Modifier.clip(shape).then(glass).glassRim(shape)) { content() }
    }
}

/** `true` uvnitř [BannerStack]: pruh je řádkem společné plochy a vlastní nekreslí. */
internal val LocalInBannerStack = staticCompositionLocalOf { false }

/** Kolik řádků stohu je vidět, než se zbytek schová za „Ještě N dalších". */
internal const val COLLAPSED_ROWS = 2

/** Krajní nároží bloku pruhů: u řádku vysokého 56 dp pilulka. */
private val BANNER_OUTER_CORNER = 28.dp

/** Okraj nad blokem a pod ním (dřív okraj každé pilulky). */
private val BANNER_EDGE = 6.dp
private val BANNER_TOGGLE_HEIGHT = 40.dp

/** Kde v řádku `BarPill` začíná nadpis: odsazení odznaku 8, odznak 40, mezera 12. */
private val BANNER_TOGGLE_TEXT_INSET = 60.dp
