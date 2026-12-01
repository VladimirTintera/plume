package eu.tintera.plume.core.ui

import androidx.compose.ui.unit.Dp

/**
 * Minimální plocha ovládacího prvku (`LocalMinimumInteractiveComponentSize`) pro platformu;
 * `null` = výchozí 48 dp z material3. Dává ji `AppTheme`.
 *
 * Na desktopu 40 dp: 48 dp je cíl pro PRST, myš trefí i menší prvek. Ikonové tlačítko M3 má
 * 40 dp, takže zmizí jen neviditelný okraj 4 dp kolem něj, o který byla vyšší každá lišta
 * s akcemi, řada čipů a tlačítek. Úplně vypnout ne: zaškrtávátko (20 dp) nebo úchyt mezi
 * panely (4 dp) by se pak musely trefovat přesně.
 */
expect val platformMinimumInteractiveSize: Dp?
