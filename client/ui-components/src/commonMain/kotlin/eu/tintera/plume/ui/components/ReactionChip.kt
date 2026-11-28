package eu.tintera.plume.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.tintera.plume.ui.tokens.LocalPlumeColors
import eu.tintera.plume.ui.tokens.PlumeMotion

/**
 * Rozměry čipu reakce. Výchozí jsou telefonu; televize je má větší (čte se ze tří metrů) —
 * oprávněný rozdíl jako parametr, ne druhá kopie kresby.
 */
@Immutable
data class ReactionChipMetrics(
    /** Průměr kolečka s emoji. */
    val chip: Dp = 30.dp,
    /** Kolik místa si čip nechá nahoře a vpravo na odznak s počtem. */
    val badgeRoom: Dp = 7.dp,
    /** Lem v barvě plochy — odděluje čip od bubliny, na které leží (telefon). */
    val ring: Dp = 2.dp,
    /** Kroužek, kterým se odliší vlastní reakce. */
    val selectedRing: Dp = 1.5.dp,
    /**
     * Drobný stín. Lem v barvě `surface` odděluje čip od bubliny, ale mimo ni leží na pozadí
     * konverzace a zmizí — bílý čip na skoro bílé ploše splýval.
     */
    val elevation: Dp = 1.dp,
    val badgeHorizontalPadding: Dp = 4.dp,
    val badgeVerticalPadding: Dp = 1.dp,
    /** Písmo obyčejného emoji — menší než kolečko o dost, aby kolem kresby zůstal vzduch. */
    val emojiSize: TextUnit = 14.sp,
    /**
     * Vlastní emoji (obrázek). Větší než [emojiSize]: písmo je bez rezervy řádku ([emojiStyle]),
     * kdežto obrázek vlastního emoji má kolem kresby vlastní okraj.
     */
    val customEmojiSize: Dp = 18.dp,
) {
    /**
     * Emoji v čipu: výška řádku rovná písmu, na střed, bez rezervy nad kresbou. Záměrně mimo
     * typografickou škálu — role jako `labelLarge` míří na výšku písmen, ale u emoji je nosná
     * celá kresba, takže ve stejné velikosti působí menší. Jinak nese text nad kresbou rezervu
     * řádku a emoji sedí v kolečku o kus níž.
     */
    val emojiStyle: TextStyle
        get() = TextStyle(
            fontSize = emojiSize,
            lineHeight = emojiSize,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        )

    /** Výška čipu i s místem na odznak počtu. */
    val height: Dp get() = chip + badgeRoom
}

/**
 * Čip reakce: kolečko s emoji a počtem jako malým odznakem v pravém horním rohu (telefon,
 * televize). Kresba je stavěná pro plochu MIMO bublinu nebo přes její nároží.
 *
 * - **Kolečko, ne kapsle s číslem vedle emoji**: musí být co nejmenší a kulatý tvar na to sedí
 *   líp než pilulka. Počet je proto odznak přes roh, ne další prvek v řádku (Google Messages).
 * - **Počet až od dvou.** U jediné reakce je „1" šum; že tam někdo je, říká samotný čip.
 * - **Výplň je NEUTRÁLNÍ i u vlastní reakce** (`surfaceContainerLowest`). Emoji od Telegramu jsou
 *   kreslená se stíny a přechody a na tónované ploše splývala — žlutý palec na světle modré nebyl
 *   skoro k poznání. Vlastní reakci nese kroužek a odznak počtu v `primary`, ne podbarvení,
 *   a lehké zvětšení. Barva jede bez bounce (effects) — overshoot u barvy se ořízne a působí
 *   jako bliknutí.
 * - **Lem v barvě plochy (`surface`)**: na bublině čip vypadá jako z ní vykrojený; mimo ni lem
 *   zmizí, proto drobný stín.
 * - **Místo pro odznak si vyhradí obálka**, odznak z čipu nečouhá: posouvatelný řádek (telefon)
 *   by ho uřízl.
 *
 * [emoji] je slot, protože vlastní emoji kreslí každá platforma jinak (telefon animované,
 * televize statické); obyčejné emoji ať bere [ReactionChipMetrics.emojiStyle]. [decoration]
 * se kreslí uvnitř kolečka za emoji a pod kroužkem (telefon: výbuch při vlastní reakci).
 * Animace řádku, povyskočení a zvýraznění nových reakcí si dává platforma kolem čipu
 * ([modifier] je na obálce i s odznakem).
 */
@Composable
fun ReactionChip(
    count: Int,
    chosen: Boolean,
    /** `null` = čip na ťuknutí nereaguje a nemá ani vlnku (televize, detail nedostupný). */
    onClick: (() -> Unit)?,
    /** Písmo odznaku počtu (role platformy s tabulkovými číslicemi); barvu dává čip. */
    countStyle: TextStyle,
    modifier: Modifier = Modifier,
    metrics: ReactionChipMetrics = ReactionChipMetrics(),
    decoration: Modifier = Modifier,
    /**
     * Text odznaku počtu. Telefon celé číslo; televize a hodinky zkrácený zápis („4,7 tis.",
     * `compactCountText`) — u kanálu se čtyř- a pětimístné počty nevešly a odznak přerostl čip.
     */
    countText: String = count.toString(),
    emoji: @Composable () -> Unit,
) {
    val colors = LocalPlumeColors.current
    val scale by animateFloatAsState(
        targetValue = if (chosen) CHOSEN_SCALE else 1f,
        animationSpec = PlumeMotion.defaultSpatial(),
        label = "reaction-scale",
    )
    val container = colors.surfaceContainerLowest
    val selection by animateColorAsState(
        targetValue = if (chosen) colors.primary else Color.Transparent,
        animationSpec = PlumeMotion.defaultEffects(),
        label = "reaction-selection",
    )
    val badgeContainer by animateColorAsState(
        targetValue = if (chosen) colors.primary else container,
        animationSpec = PlumeMotion.defaultEffects(),
        label = "reaction-badge-container",
    )
    val badgeContent = if (chosen) colors.onPrimary else colors.onSurface

    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
        Box(
            Modifier
                .padding(top = metrics.badgeRoom, end = metrics.badgeRoom)
                .size(metrics.chip)
                .chipSurface(container, colors.surface, metrics),
            // Obsah vyplní kolečko (jako `Surface`), ať klikání a kroužek jdou po celém tvaru.
            propagateMinConstraints = true,
        ) {
            Box(
                // Klikání uvnitř ořezu, jinak by vlnka přetekla přes kulaté nároží.
                Modifier
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    // Kroužek vlastní reakce UVNITŘ lemu v barvě pozadí: na odchozí `primary`
                    // bublině by jinak splynul s ní, takhle ho od ní lem odděluje.
                    .padding(metrics.ring)
                    .border(metrics.selectedRing, selection, CircleShape)
                    .then(decoration),
                contentAlignment = Alignment.Center,
            ) { emoji() }
        }

        if (count > 1) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .chipSurface(badgeContainer, colors.surface, metrics),
                propagateMinConstraints = true,
            ) {
                BasicText(
                    text = countText,
                    style = countStyle.copy(color = badgeContent),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = metrics.badgeHorizontalPadding, vertical = metrics.badgeVerticalPadding),
                )
            }
        }
    }
}

/**
 * Kulatá plocha se stínem a lemem — totéž, co by dal `Surface` z Material knihovny, kterou
 * komponenty nevidí. I s pohlcením dotyků: odznak přes roh kolečka ťuknutí k čipu nepustí.
 */
private fun Modifier.chipSurface(color: Color, ringColor: Color, metrics: ReactionChipMetrics): Modifier =
    shadow(metrics.elevation, CircleShape, clip = false)
        .border(metrics.ring, ringColor, CircleShape)
        .background(color, CircleShape)
        .clip(CircleShape)
        .pointerInput(Unit) {}

/** Zvětšení vlastní reakce. */
private const val CHOSEN_SCALE = 1.06f
