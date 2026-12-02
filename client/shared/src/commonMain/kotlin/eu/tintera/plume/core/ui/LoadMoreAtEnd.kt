package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Dotáhne další stránku, jakmile se složí jedna z posledních [threshold] položek lazy seznamu
 * nebo mřížky; volá se z obsahu položky s jejím [index] a počtem [count].
 *
 * Skládá se, teprve když je položka blízko viewportu, takže „doroloval se ke konci" pozná sama
 * kompozice. **Přes `layoutInfo` to nefungovalo**: u mřížky se porovnání indexu viditelné položky
 * s počtem minulo a další stránka nedorazila nikdy (u seznamu s jedinou položkou naopak prošlo
 * hned, takže vada byla vidět jen na mřížce). Klíč [count] pustí efekt jednou za stránku. Viz
 * „Sdílená média v profilu" v `docs/poznatky/profil-chatu.md`.
 */
@Composable
fun LoadMoreAtEnd(index: Int, count: Int, onLoadMore: () -> Unit, threshold: Int = 6) {
    if (index < count - threshold) return
    val current by rememberUpdatedState(onLoadMore)
    LaunchedEffect(count) { current() }
}
