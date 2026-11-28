package eu.tintera.plume.core.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import eu.tintera.plume.ui.components.RollingNumber as SharedRollingNumber

/**
 * Přetáčené číslo (`RollingNumber` z `:client:ui-components`, sdílené s televizí a hodinkami)
 * s výchozím písmem a barvou z M3 jako `Text`: [LocalTextStyle] a [LocalContentColor], když
 * barvu neurčí ani [color], ani [style].
 */
@Composable
fun RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    format: (Int) -> String = Int::toString,
) {
    val shown = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    SharedRollingNumber(value, style = style, modifier = modifier, color = shown, format = format)
}
