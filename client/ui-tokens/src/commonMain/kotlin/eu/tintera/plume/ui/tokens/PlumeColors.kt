package eu.tintera.plume.ui.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Barevné role, které čtou sdílené komponenty (`:client:ui-components`), bez vazby na Material
 * knihovnu konkrétní platformy.
 *
 * Jména rolí jsou z M3 a mají je všechny tři knihovny (material3, tv-material,
 * wear-compose-material3), takže je každá aplikace naplní ze svého schématu jedním řádkem na
 * roli. Role přibývají s komponentami — jen ty, které nějaká sdílená komponenta opravdu čte.
 *
 * **Poskytuje se všude, kde se zakládá Material téma**, ne jednou v kořeni: telefon má vnořená
 * témata (barva chatu, karta panelu, nabídka) a avatar uvnitř barevné konverzace bere barvy
 * chatu. Na telefonu to dělá `PlumeMaterialTheme`, kontrola `verifyThemeTokens` hlídá, že
 * holé `MaterialExpressiveTheme` nikde jinde není.
 */
@Immutable
data class PlumeColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    /** Plocha konverzace — lem čipu reakce v její barvě (čip „vykrojený" z bubliny). */
    val surface: Color,
    val onSurface: Color,
    /**
     * Nejsvětlejší (v tmavém motivu nejtmavší) plocha — výplň čipu reakce, na které jsou
     * barevná emoji nejčitelnější. Hodinky ji nemají a dávají `background`.
     */
    val surfaceContainerLowest: Color,
)

/**
 * Barvy pro sdílené komponenty. Bez výchozí hodnoty: zapomenuté poskytnutí má spadnout hned
 * při prvním avataru, ne tiše kreslit v barvách, které s tématem nesouvisí.
 */
val LocalPlumeColors = staticCompositionLocalOf<PlumeColors> {
    error("PlumeColors nejsou poskytnuté — téma platformy je musí dodat (PlumeMaterialTheme, kořen TV a hodinek).")
}
