package eu.tintera.plume.app.root.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import androidx.compose.runtime.remember
import com.materialkolor.toColorScheme
import eu.tintera.plume.ui.tokens.plumeDynamicScheme

/**
 * Schéma generované ze seed barvy, kterou si uživatel vybral v Nastavení → Vzhled.
 *
 * Tohle je náhrada Material You na platformách, kde systém tapetovou paletu nedává (iOS, Android
 * do 11), a volba pro toho, kdo barvy z tapety vypnul. Plnohodnotné M3 schéma se dopočítá
 * z jediné barvy, takže iOS build není „Android bez barev", ale má vlastní konzistentní paletu.
 *
 * Instance je zapamatovaná: `ColorScheme` nemá `equals` a prolínání motivu ji porovnává
 * referencí (CLAUDE.md, „Material 3 / vzhled").
 */
@Composable
fun expressiveColorScheme(isDark: Boolean, seed: Color): ColorScheme =
    remember(isDark, seed) { plumeColorScheme(isDark, seed) }

/**
 * Schéma M3 z palety Plume (`plumeDynamicScheme` v `:client:ui-tokens` — tam se volí styl,
 * Vibrant, a z téže palety jsou barvy televize a hodinek).
 */
fun plumeColorScheme(isDark: Boolean, seed: Color): ColorScheme = plumeDynamicScheme(seed, isDark).toColorScheme()

/**
 * Schéma konverzace v barvě, kterou jí dal uživatel (`ChatColorTheme`).
 *
 * **TonalSpot, ne Vibrant jako aplikace.** Vibrant dává sytost, jakou odstín unese, a v tmavém
 * motivu je primární tón 80 u zelené a tyrkysové skoro neonový — odchozí bublina pak svítila víc
 * než cokoli jiného v aplikaci (ověřeno na emulátoru). Barva chatu má chat odlišit, ne přebít;
 * TonalSpot (výchozí styl Material You) drží odstín seedu s umírněnou sytostí, takže chat
 * v barvě vypadá jako aplikace s jinou tapetou.
 */
@Composable
fun chatColorScheme(isDark: Boolean, seed: Color): ColorScheme = rememberDynamicColorScheme(
    seedColor = seed,
    isDark = isDark,
    style = PaletteStyle.TonalSpot,
)
