package eu.tintera.plume.ui.tokens

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.bricolage_grotesque_bold
import eu.tintera.plume.resources.bricolage_grotesque_semibold
import eu.tintera.plume.resources.figtree_bold
import eu.tintera.plume.resources.figtree_medium
import eu.tintera.plume.resources.figtree_regular
import eu.tintera.plume.resources.figtree_semibold
import org.jetbrains.compose.resources.Font

/*
 * Dvě rodiny Plume, každá se svou rolí (CLAUDE.md, „Typografie"):
 *
 * - Figtree nese všechno čtené: zprávy, seznam, nabídky, popisky.
 * - Bricolage Grotesque jen display a headline — velké nadpisy a iniciály v avataru. Kde je jí
 *   víc, přestává být výrazná.
 *
 * Škálu rolí si skládá každá platforma po svém (telefon `appTypography`, televize
 * `tvTypography`); rodiny jsou jen tady, takže výměna dvojice je tenhle soubor a `font/`.
 */

/** Figtree: všechno čtené. */
@Composable
fun plumeReadingFamily(): FontFamily = FontFamily(
    Font(Res.font.figtree_regular, FontWeight.Normal),
    Font(Res.font.figtree_medium, FontWeight.Medium),
    Font(Res.font.figtree_semibold, FontWeight.SemiBold),
    Font(Res.font.figtree_bold, FontWeight.Bold),
)

/** Bricolage Grotesque: display, headline a iniciály v avataru. */
@Composable
fun plumeDisplayFamily(): FontFamily = FontFamily(
    Font(Res.font.bricolage_grotesque_semibold, FontWeight.SemiBold),
    Font(Res.font.bricolage_grotesque_bold, FontWeight.Bold),
)
