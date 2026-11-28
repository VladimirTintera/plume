package eu.tintera.plume.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import eu.tintera.plume.ui.tokens.PlumeMotion

/**
 * Číslo, které se při změně PŘETOČÍ jako počítadlo — telefon, televize i hodinky (odznak
 * nepřečtených, počty v menu). Přetočí se jen číslice, které se změnily, a když číslo roste,
 * přijíždějí zdola, když klesá, shora (CLAUDE.md, „Material 3 / vzhled"). Skoková výměna čísla
 * v odznaku se skoro nedala postřehnout.
 *
 * Číslice se párují podle pozice ODZADU, takže při přechodu 9 → 10 jednotky přetočí a desítky
 * jen naskočí, místo aby se celé číslo posunulo o místo. [format] dovoluje oddělovače tisíců
 * nebo strop („99+", `unreadBadgeText`); znaky, které se neposunou, stojí.
 *
 * Číslice se ořezávají na svůj řádek ([clipToBounds]), jinak by při přetáčení vylézaly z odznaku.
 * Čtečce obrazovky se podává celé číslo, ne jednotlivé znaky. Pohyb je z [PlumeMotion] (na
 * telefonu totéž co `MaterialTheme.motionScheme`), barva z [style], když [color] není zadaná.
 */
@Composable
fun RollingNumber(
    value: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    format: (Int) -> String = Int::toString,
    slideSpec: FiniteAnimationSpec<IntOffset> = PlumeMotion.fastSpatial(),
    fadeSpec: FiniteAnimationSpec<Float> = PlumeMotion.fastEffects(),
) {
    // Směr se bere z celého čísla, ne z číslice: 19 → 20 je růst, i když jednotky klesly.
    // Obyčejné pole, ne stav: čte se až v přechodu a zápis do stavu by jen vynutil další kompozici.
    val last = remember { intArrayOf(value, 1) }
    if (value != last[0]) {
        last[1] = if (value > last[0]) 1 else -1
        last[0] = value
    }
    val text = format(value)
    val shownStyle = if (color == Color.Unspecified) style else style.copy(color = color)
    Row(
        modifier
            .clipToBounds()
            .clearAndSetSemantics { this.text = AnnotatedString(text) },
    ) {
        text.forEachIndexed { index, char ->
            key(text.length - 1 - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        val direction = last[1]
                        (slideInVertically(slideSpec) { it * direction } + fadeIn(fadeSpec))
                            .togetherWith(slideOutVertically(slideSpec) { -it * direction } + fadeOut(fadeSpec))
                    },
                    label = "rolling-digit",
                ) { shown ->
                    BasicText(shown.toString(), style = shownStyle)
                }
            }
        }
    }
}
