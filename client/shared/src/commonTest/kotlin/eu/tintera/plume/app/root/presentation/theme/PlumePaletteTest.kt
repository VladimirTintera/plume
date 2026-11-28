package eu.tintera.plume.app.root.presentation.theme

import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import eu.tintera.plume.ui.tokens.ThemeColor
import eu.tintera.plume.ui.tokens.seed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Paleta Plume se od fáze 2 sdíleného UI počítá v `:client:ui-tokens` (`plumeDynamicScheme`,
 * `SchemeVibrant` z material-color-utilities) místo `dynamicColorScheme(style = Vibrant)`
 * z materialkoloru. Přesun nesměl změnit jedinou barvu telefonu: test porovná všechny role pro
 * každou barvu motivu ve světlém i tmavém režimu.
 */
class PlumePaletteTest {

    @Test
    fun paletaJeStejnáJakoDřívVMaterialkoloru() {
        ThemeColor.entries.forEach { color ->
            listOf(false, true).forEach { isDark ->
                val before = dynamicColorScheme(seedColor = color.seed, isDark = isDark, style = PaletteStyle.Vibrant).toString()
                val now = plumeColorScheme(isDark = isDark, seed = color.seed).toString()
                // `ColorScheme.toString` vypisuje všechny role; kdyby to přestalo platit, test by
                // porovnával nic.
                assertTrue("primary=" in now, "ColorScheme.toString už role nevypisuje")
                assertEquals(before, now, "$color, tmavý = $isDark")
            }
        }
    }
}
