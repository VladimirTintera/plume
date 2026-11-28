package eu.tintera.plume.ui.tokens

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/**
 * Pohyb Plume – mírně hravý („expressive"), ale ne extrémní bounce. Hodnoty jsou vyladěné na
 * reálném provozu a platí na všech platformách: telefon z nich skládá `MotionScheme` (`AppMotion`),
 * sdílené komponenty (`RollingNumber`) je berou přímo, takže televize a hodinky (tv-material
 * `MotionScheme` nemá) se hýbou stejně.
 *
 * - **Spatial** (pohyb/velikost): jemný bounce, dampingRatio ~0.6–0.78. Sweet spot příjemného
 *   expressive feelu; pod ~0.6 už je to divoké a rozbíjí to collapse chování M3 search baru.
 * - **Effects** (alpha/barva atd.): BEZ bounce (dampingRatio 1.0). Overshoot u průhlednosti/barvy se
 *   jen ořízne do [0,1] a působí jako škubnutí/bliknutí, ne jako bounce.
 *
 * Ladění: bounciness = dampingRatio (níž = víc bounce), rychlost = stiffness.
 */
object PlumeMotion {
    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = SPATIAL_DAMPING_DEFAULT, stiffness = Spring.StiffnessMediumLow)

    fun <T> fastSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = SPATIAL_DAMPING_FAST, stiffness = Spring.StiffnessMedium)

    fun <T> slowSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = SPATIAL_DAMPING_SLOW, stiffness = Spring.StiffnessLow)

    fun <T> defaultEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

    fun <T> fastEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)

    fun <T> slowEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

    private const val SPATIAL_DAMPING_DEFAULT = 0.68f
    private const val SPATIAL_DAMPING_FAST = 0.78f
    private const val SPATIAL_DAMPING_SLOW = 0.6f
}
