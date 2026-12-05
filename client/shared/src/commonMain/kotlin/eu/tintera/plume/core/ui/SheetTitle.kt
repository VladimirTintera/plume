package eu.tintera.plume.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * **Nadpis modálního sheetu.** Jedna role pro všechny: `titleLargeEmphasized`.
 *
 * Do října 2026 měl každý sheet nadpis po svém — 25 `titleLarge`, 24 `titleMedium` — takže dva
 * sheety otevřené po sobě vypadaly jako z různých aplikací a menší z nich se ztrácel v obsahu.
 * Zvýrazněný řez (M3 Expressive) nadpis odliší od řádků pod ním, i když mají stejnou velikost.
 *
 * Odsazení si určuje sheet (jeho sloupec má vlastní okraje), tady je jen písmo. Výjimka jsou
 * sheety, kde je velký text hlavním obsahem (náhled pozvánky, Můj QR kód, složka s ikonou) —
 * ty mají `headline*`, protože to není hlavička, ale to, kvůli čemu se sheet otevřel.
 */
@Composable
fun SheetTitle(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLargeEmphasized,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        // Čtečka obrazovky mezi nadpisy skáče — ve sheetu je to nejrychlejší cesta na jeho začátek.
        modifier = modifier.semantics { heading() },
    )
}

/**
 * Začátek sheetu s výběrem (účet pro odkaz, rychlá reakce, výjimky notifikací, alba příběhů):
 * [SheetTitle] a pod ním věta [text], co se vybírá. Odsazení od okrajů sheetu (24 dp) i mezera
 * k obsahu pod ní jsou tu, ať je mají všechny sheety stejně.
 */
@Composable
fun SheetIntro(title: String, text: String) {
    SheetTitle(title, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 16.dp),
    )
}
