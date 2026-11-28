package eu.tintera.plume.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import eu.tintera.plume.ui.tokens.LocalPlumeColors
import eu.tintera.plume.ui.tokens.PlumeColors

/**
 * `MaterialExpressiveTheme` a s ním barvy pro sdílené komponenty (`LocalPlumeColors`,
 * `:client:ui-components`).
 *
 * **Jediné místo, kde se na telefonu zakládá Material téma** (hlídá `verifyThemeTokens`).
 * Témata jsou vnořená — barva chatu, stránka s bloky řádků, hlavička panelu, nabídka — a sdílený
 * avatar čte barvy z [LocalPlumeColors], ne z `MaterialTheme`. Kdyby se poskytly jen v kořeni,
 * avatar v barevné konverzaci by zůstal v barvách aplikace.
 *
 * Parametry jako `MaterialExpressiveTheme`: co se nepředá (`null`), zůstává z nadřazeného
 * tématu.
 */
@Composable
fun PlumeMaterialTheme(
    colorScheme: ColorScheme,
    motionScheme: MotionScheme? = null,
    typography: Typography? = null,
    content: @Composable () -> Unit,
) {
    // `ColorScheme` nemá `equals` (CLAUDE.md), klíčem je instance; při prolínání motivu je nová
    // v každém snímku a nové jsou i barvy, takže se nic nepočítá zbytečně.
    val colors = remember(colorScheme) { colorScheme.toPlumeColors() }
    MaterialExpressiveTheme(colorScheme = colorScheme, motionScheme = motionScheme, typography = typography) {
        CompositionLocalProvider(LocalPlumeColors provides colors, content = content)
    }
}

/** Role M3 schématu, které čtou sdílené komponenty. */
fun ColorScheme.toPlumeColors(): PlumeColors = PlumeColors(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    errorContainer = errorContainer,
    onErrorContainer = onErrorContainer,
    surface = surface,
    onSurface = onSurface,
    surfaceContainerLowest = surfaceContainerLowest,
)
