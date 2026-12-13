package eu.tintera.plume.core.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Komu seznamový panel hlásí, že z něj teď není co vybrat; dodává ho shell jen obrazovkám
 * v roli seznamu (`EmptyListPanes`), jinde `null`.
 */
val LocalNothingToPick = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

/**
 * Seznamový panel ohlásí, jestli z něj teď není co vybrat ([nothing]: NAČTENÝ a prázdný seznam).
 * Na široké ploše pak shell přejde na jeden panel a prázdný stav dostane celou plochu: vedle by
 * stál placeholder „vyber chat vlevo" a dva prázdné stavy vedle sebe radily něco, co udělat
 * nejde. Totéž pravidlo jako u prázdného archivu (`nothingToPick` v `app/shell`).
 *
 * - **Volá se vždycky, ne jen v prázdné větvi** — hodnota se přepíše s každou rekompozicí,
 *   takže přesun obsahu mezi scénami (dva panely ↔ jeden) nic nepřeklopí zpátky.
 * - **Načítání prázdné není**: rozvržení by se jinak přepínalo tam a zpátky, než seznam dorazí.
 * - Mimo seznamový panel (telefon, obrazovka přes celou plochu) nedělá nic.
 */
@Composable
fun ReportNothingToPick(nothing: Boolean) {
    val report = LocalNothingToPick.current ?: return
    SideEffect { report(nothing) }
}
