package eu.tintera.plume.features.conversation

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Odsazení obsahu seznamu měsíců (i ročního přehledu). Seznam sám jde až ke spodní hraně, pod
 * navigační lištu, a spodní inset (lišta, otevřená klávesnice u hledání) je až v odsazení obsahu:
 * poslední měsíc se nad lištu doroluje a nad ní je vidět, co pod ní projíždí. Dřív měl inset
 * seznam na modifikátoru (`navigationBarsPadding`) — seznam končil nad lištou a pod ním zůstal
 * prázdný pruh plochy, stránka byla o lištu useknutá. Stejně to dělá profil.
 */
@Composable
internal fun monthListPadding(bottom: Dp): PaddingValues {
    val inset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    return PaddingValues(top = 16.dp, bottom = bottom + inset)
}

/**
 * Osa měsíců kalendáře (souvislý úsek i druh zpráv od serveru). Měsíce přibývají, jak se počítá
 * (osa roste), a mění výšku (prázdný měsíc → mřížka, souhrn): nový se prolne, ostatní se
 * posunou plynule ([monthItem], [MonthMotion.resize]).
 */
@Composable
internal fun MonthAxis(listState: LazyListState, content: LazyListScope.(MonthMotion) -> Unit) {
    val motion = MonthMotion(
        fade = MaterialTheme.motionScheme.defaultEffectsSpec(),
        fadeOut = MaterialTheme.motionScheme.fastEffectsSpec(),
        placement = MaterialTheme.motionScheme.defaultSpatialSpec(),
        resize = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        contentPadding = monthListPadding(bottom = TODAY_BUTTON_CLEARANCE),
    ) { content(motion) }
}

/** Animace měsíce v [MonthAxis]. */
internal class MonthMotion(
    val fade: FiniteAnimationSpec<Float>,
    val fadeOut: FiniteAnimationSpec<Float>,
    val placement: FiniteAnimationSpec<IntOffset>,
    val resize: FiniteAnimationSpec<IntSize>,
)

/** Měsíc v [MonthAxis]: nový se prolne, ostatní se posunou. */
internal fun LazyItemScope.monthItem(motion: MonthMotion): Modifier =
    Modifier.animateItem(fadeInSpec = motion.fade, placementSpec = motion.placement, fadeOutSpec = motion.fadeOut)
