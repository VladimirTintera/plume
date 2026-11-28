package eu.tintera.plume.app.root.presentation.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.MotionScheme
import eu.tintera.plume.ui.tokens.PlumeMotion

/**
 * Vlastní [MotionScheme] telefonu z pružin Plume ([PlumeMotion] v `:client:ui-tokens`, kde jsou
 * hodnoty a jejich zdůvodnění) — tytéž bere televize a hodinky přes sdílené komponenty.
 */
val AppMotion = object : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = PlumeMotion.defaultSpatial()

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = PlumeMotion.fastSpatial()

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = PlumeMotion.slowSpatial()

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = PlumeMotion.defaultEffects()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = PlumeMotion.fastEffects()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = PlumeMotion.slowEffects()
}
