package eu.tintera.plume.features.conversation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Insety sheetu výběru: nahoře stavová lišta, dole JEN klávesnice (hledání).
 *
 * Výchozí `modalWindowInsets` dává obsahu jako odsazení i navigační lištu, takže mřížka končila
 * ostrou hranou nad lištou a pod ní zůstal prázdný pruh sheetu. Lištu si proto berou seznamy
 * v `contentPadding` ([sheetListPadding]) a jedou pod ni — tentýž vzor jako seznam chatů,
 * konverzace a výsledky hledání. Klávesnici nechat seznamům nejde: mřížka má pevnou výšku
 * a skoro celá by zmizela pod ní.
 */
@Composable
internal fun expressionSheetInsets(): WindowInsets =
    WindowInsets.safeDrawing.only(WindowInsetsSides.Top).union(WindowInsets.ime)

/**
 * Kus navigační lišty, který sheet obsahu nechává (viz [expressionSheetInsets]). S otevřenou
 * klávesnicí nula — lištu překrývá klávesnice a její místo drží sheet. O tolik jsou plochy
 * s pevnou výškou vyšší, aby viditelná část zůstala stejná jako dřív.
 */
@Composable
internal fun sheetBottomInset(): Dp =
    WindowInsets.navigationBars.exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

/** Odsazení seznamu v sheetu výběru: poslední řádek se doroluje nad navigační lištu. */
@Composable
internal fun sheetListPadding(horizontal: Dp, vertical: Dp): PaddingValues =
    PaddingValues(start = horizontal, top = vertical, end = horizontal, bottom = vertical + sheetBottomInset())

/** Řádek záložek. Při hledání ho výsledky zastoupí, takže jeho výška je pevná. */
internal val STICKER_TAB_ROW_HEIGHT = 48.dp

/** Výška mřížky. Kolem tří řádků — dost na výběr, konverzace nad sheetem zůstává vidět. */
internal val STICKER_PICKER_HEIGHT = 320.dp
