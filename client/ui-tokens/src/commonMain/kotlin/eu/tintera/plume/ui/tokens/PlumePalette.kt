package eu.tintera.plume.ui.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeVibrant

/**
 * Barva, ze které se dopočítá paleta Plume, když neplatí barvy z tapety nebo ciferníku (iOS,
 * Android do 11, vypnutá tapeta, televize, hodinky bez barev z ciferníku). Telefon ji dává
 * vybrat v Nastavení → Vzhled, televize a hodinky berou výchozí [BLUE] — nastavení telefonu
 * nevidí.
 *
 * Ukládá se NÁZVEM (`AppSettings`): nová barva uprostřed výčtu by jinak tiše změnila význam
 * uložených hodnot. Odstín ([seed]) se smí doladit bez migrace.
 */
enum class ThemeColor { BLUE, TEAL, GREEN, YELLOW, ORANGE, RED, PINK, PURPLE }

/**
 * Odstín, ze kterého se paleta dopočítá. Vzorky v Nastavení se kreslí z TÉHOŽ schématu jako
 * aplikace, takže na seedu záleží jen jako na výchozím bodu — co uživatel uvidí, je primární
 * barva palety. Barvy chatů a štítků berou tytéž odstíny.
 */
val ThemeColor.seed: Color
    get() = when (this) {
        ThemeColor.BLUE -> Color(0xFF2AABEE)
        ThemeColor.TEAL -> Color(0xFF00A3A3)
        ThemeColor.GREEN -> Color(0xFF43A047)
        ThemeColor.YELLOW -> Color(0xFFE8B400)
        ThemeColor.ORANGE -> Color(0xFFF57C00)
        ThemeColor.RED -> Color(0xFFE53935)
        ThemeColor.PINK -> Color(0xFFD81B60)
        ThemeColor.PURPLE -> Color(0xFF7E57C2)
    }

/**
 * Paleta Plume ze [seed] — jediné místo, kde se volí její styl, pro telefon, desktop, iOS,
 * televizi i hodinky. Každá platforma si z ní poskládá schéma své Material knihovny (telefon
 * a televize přes `toColorScheme` z materialkoloru, hodinky a dlaždice role po jedné).
 *
 * **Vibrant, ne Expressive.** Expressive (ve specifikaci 2021, výchozí v materialkoloru) posouvá
 * odstín primární barvy o 240° od seedu (`ColorSpec2021`), takže by vzorek „Červená" nebyl
 * červený. Vibrant drží odstín seedu u primární barvy a sytost dává nejvyšší, jakou odstín
 * unese — výrazný vzhled zůstane, jen barva odpovídá tomu, co si uživatel vybral.
 *
 * Jen `material-color-utilities` (bez Compose material3): hodinky material3 nemají.
 */
fun plumeDynamicScheme(seed: Color, isDark: Boolean): DynamicScheme =
    SchemeVibrant(sourceColorHct = Hct.fromInt(seed.toArgb()), isDark = isDark, contrastLevel = 0.0)
