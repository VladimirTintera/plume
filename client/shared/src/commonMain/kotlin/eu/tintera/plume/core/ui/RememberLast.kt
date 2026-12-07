package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Poslední nenulová hodnota [value]. Pro obsah, který po zmizení hodnoty ze stavu ještě
 * odchází animací (`AnimatedVisibility`, `AnimatedContent`): bez ní by se v posledních snímcích
 * kreslil prázdný, nebo by spadl na `!!`.
 *
 * Pole, ne stav: zapisuje se v kompozici a čte hned potom, další kompozici vynucovat nemá.
 */
@Composable
fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}
