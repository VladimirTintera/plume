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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
    /** Stálé jméno řádku; podle něj se pamatuje, jestli nad ním byl předěl. */
    val key: String,
    val visible: Boolean,
    val content: @Composable () -> Unit,
)

/**
 * Pruhy nad konverzací jako JEDNA plovoucí plocha ze skla, pruhy v ní jako řádky.
 *
 * Dřív měl každý pruh vlastní pilulku se stínem, hranou skla a mezerou 12 dp; dva pruhy nad
 * sebou (připnuté a „Před rokem") zabraly víc než čtvrtinu výšky panelu a v mezeře mezi nimi
 * prosvítala ostrá zpráva. Jedna plocha má jeden stín, jedno odsazení a řádky odděluje tenký
 * předěl — jako blok řádků v Nastavení.
 *
 * - **[rows] jsou v pořadí priority** (to, co čeká na rozhodnutí nebo varuje, nahoře; to, co
 *   jen připomíná, dole). Vidět jsou nejvýš [COLLAPSED_ROWS]; zbytek schová řádek „Ještě N
 *   dalších", který stoh rozbalí ve stejné ploše. Nic důležitého tedy nevisí za ťuknutím:
 *   schovávají se jen pruhy s nejnižší prioritou, a jen když jich je víc.
 * - **Tvar `ExtraLarge` (28 dp)** je u jednoho řádku vysokého 56 dp přesně pilulka, takže
 *   v běžném chatu (jen připnuté) vypadá plocha jako dřív. S víc řádky z ní je karta.
 * - **Řádky si plochu nekreslí** ([LocalInBannerStack], [FloatingBarSurface]): stín, sklo i ořez
 *   dává stoh. Každý řádek si ale nechá svou akci (⋮, ✕, seznam připnutých) — společná nabídka
 *   pro celou plochu by nevěděla, čeho se týká.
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
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = shown.isNotEmpty(),
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier,
    ) {
        FloatingBarSurface(shape = BANNER_STACK_SHAPE, glass = glass) {
            Column {
                CompositionLocalProvider(LocalInBannerStack provides true) {
                    rows.forEach { row ->
                        val position = shown.indexOf(row)
                        // Při odjezdu se kreslí poslední stav i s předělem, ať řádek neposkočí.
                        val divided = remember(row.key) { booleanArrayOf(false) }
                        if (position >= 0) divided[0] = position > 0
                        AnimatedVisibility(
                            visible = position >= 0 && (expanded || position < COLLAPSED_ROWS),
                            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                        ) {
                            Column {
                                if (divided[0]) BannerDivider()
                                row.content()
                            }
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
                    Column {
                        BannerDivider()
                        BannerStackToggle(hidden = lastHidden[0], expanded = expanded, onExpandedChange = onExpandedChange)
                    }
                }
            }
        }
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

@Composable
private fun BannerDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = BANNER_DIVIDER_ALPHA),
    )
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

private val BANNER_STACK_SHAPE = ShapeDefaults.ExtraLarge
private val BANNER_TOGGLE_HEIGHT = 40.dp

/** Kde v řádku `BarPill` začíná nadpis: odsazení odznaku 8, odznak 40, mezera 12. */
private val BANNER_TOGGLE_TEXT_INSET = 60.dp
private const val BANNER_DIVIDER_ALPHA = 0.6f
