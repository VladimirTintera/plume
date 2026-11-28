package eu.tintera.plume.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eu.tintera.plume.app.root.presentation.theme.appTypography
import eu.tintera.plume.app.root.presentation.theme.expressiveColorScheme
import eu.tintera.plume.core.ui.PlumeMaterialTheme
import eu.tintera.plume.ui.tokens.ThemeColor
import eu.tintera.plume.ui.tokens.seed
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.fail

/**
 * Snímkové testy: obsah se vykreslí v headless scéně Compose (skiko, bez okna), zachytí se do PNG
 * a porovná s referenčním snímkem v `src/jvmTest/screenshots/<jméno>.png`.
 *
 * **Referenční snímky jsou z Linuxu** (CI, `ubuntu-latest`). Skia kreslí text na macOS a Windows
 * jinak (vyhlazování, hinting), takže snímek z Macu by na CI neprošel a naopak. Proto:
 * - **Na Linuxu se porovnává** — rozdíl nebo chybějící reference test shodí a do
 *   `build/screenshots/` zapíše skutečný snímek a mapu rozdílů (CI je nahraje jako artefakt).
 * - **Jinde se jen kreslí** do `build/screenshots/` (kontrola, že obsah jde vykreslit, a obrázek
 *   k prohlédnutí); porovnání vynutí `-Pscreenshots.verify`.
 * - **Zápis referencí** `-Pscreenshots.record` jen na Linuxu; z Macu se reference berou
 *   z artefaktu CI (`.github/scripts/screenshots-from-ci.sh`), viz `docs/poznatky/sdilene-ui.md`,
 *   „Snímkové testy".
 *
 * Cesty jsou relativní k pracovnímu adresáři testu, tedy k modulu `:client:shared`.
 */
internal object Screenshots {
    private val goldens = File("src/jvmTest/screenshots")
    private val out = File("build/screenshots")
    private val linux = System.getProperty("os.name").orEmpty().startsWith("Linux")
    private val record = System.getProperty("screenshots.record") == "true"
    private val verify = linux || System.getProperty("screenshots.verify") == "true"

    fun check(name: String, png: ByteArray) {
        val golden = File(goldens, "$name.png")
        if (record) {
            if (!linux) fail("Referenční snímky se zapisují jen na Linuxu (text kreslí Skia jinde jinak) — vezmi je z artefaktu CI.")
            golden.parentFile.mkdirs()
            golden.writeBytes(png)
            return
        }
        val actual = ImageIO.read(png.inputStream())
        if (!verify) {
            write(name, png)
            return
        }
        if (!golden.exists()) {
            write(name, png)
            fail("Chybí referenční snímek ${golden.path}; skutečný je v build/screenshots/$name.png.")
        }
        val expected = ImageIO.read(golden)
        val difference = compare(expected, actual) ?: return
        write(name, png)
        difference.map?.let { ImageIO.write(it, "png", File(out, "$name.diff.png")) }
        fail("Snímek $name se liší od reference: ${difference.description}. Skutečný a mapa rozdílů jsou v build/screenshots/.")
    }

    private fun write(name: String, png: ByteArray) {
        out.mkdirs()
        File(out, "$name.png").writeBytes(png)
    }

    private class Difference(val description: String, val map: BufferedImage?)

    /**
     * Pixel se počítá za odlišný, když se v některém kanálu liší o víc než [CHANNEL_TOLERANCE];
     * snímek, když takových je víc než [PIXEL_TOLERANCE]. Drobná tolerance kryje vyhlazování
     * hran, které se mezi stroji téhož systému může lišit o jednotky; posunutý nebo přebarvený
     * prvek ji překročí o řády.
     */
    private fun compare(expected: BufferedImage, actual: BufferedImage): Difference? {
        if (expected.width != actual.width || expected.height != actual.height) {
            return Difference("rozměr ${actual.width}×${actual.height} místo ${expected.width}×${expected.height}", null)
        }
        val map = BufferedImage(actual.width, actual.height, BufferedImage.TYPE_INT_ARGB)
        var differing = 0
        for (y in 0 until actual.height) {
            for (x in 0 until actual.width) {
                val a = actual.getRGB(x, y)
                val e = expected.getRGB(x, y)
                val channelDiff = (0 until 32 step 8).maxOf { shift -> abs((a ushr shift and 0xFF) - (e ushr shift and 0xFF)) }
                if (channelDiff > CHANNEL_TOLERANCE) {
                    differing++
                    map.setRGB(x, y, 0xFFFF0000.toInt())
                } else {
                    // Shodný pixel zesvětlený, ať je rozdíl vidět v kontextu.
                    map.setRGB(x, y, (a and 0x00FFFFFF) or 0x40000000)
                }
            }
        }
        val share = differing.toDouble() / (actual.width * actual.height)
        return if (share > PIXEL_TOLERANCE) Difference("$differing px (${"%.2f".format(Locale.ROOT, share * 100)} %)", map) else null
    }

    private const val CHANNEL_TOLERANCE = 8
    private const val PIXEL_TOLERANCE = 0.001
}

private const val SCREENSHOT_TAG = "screenshot"

/** Strana scény v pixelech (při hustotě 2 tedy 1024 dp). */
private const val SCENE_SIZE = 2048

/**
 * Vykreslí [content] a porovná ho s referenčním snímkem [name] ([Screenshots]).
 *
 * Hustota 2 (ostré hrany, čitelné písmo v náhledu PR), angličtina (Compose Resources na JVM berou
 * jazyk z `Locale.getDefault()`). Snímá se jen obsah, ne celé okno scény.
 */
@OptIn(ExperimentalTestApi::class)
internal fun assertScreenshot(name: String, content: @Composable () -> Unit) {
    val previousLocale = Locale.getDefault()
    Locale.setDefault(Locale.ENGLISH)
    try {
        // Scéna větší než výchozí 1024 px: obsah, který se nevejde, by se smáčkl, ne ořízl.
        runDesktopComposeUiTest(width = SCENE_SIZE, height = SCENE_SIZE) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f)) {
                    Box(Modifier.wrapContentSize(Alignment.TopStart).testTag(SCREENSHOT_TAG)) { content() }
                }
            }
            waitForIdle()
            val bitmap = onNodeWithTag(SCREENSHOT_TAG).captureToImage().asSkiaBitmap()
            val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)?.bytes
                ?: fail("Snímek $name se nepodařilo zakódovat do PNG.")
            Screenshots.check(name, png)
        }
    } finally {
        Locale.setDefault(previousLocale)
    }
}

/**
 * Obsah ve světlém a tmavém motivu vedle sebe, na ploše `surface`, v paletě a písmu aplikace
 * (výchozí modrá, `appTypography`). Jeden snímek tak hlídá oba motivy.
 */
@Composable
internal fun BothThemes(content: @Composable () -> Unit) {
    Row {
        for (dark in listOf(false, true)) {
            PlumeMaterialTheme(expressiveColorScheme(isDark = dark, seed = ThemeColor.BLUE.seed), typography = appTypography()) {
                Box(Modifier.background(MaterialTheme.colorScheme.surface).padding(12.dp)) { content() }
            }
        }
    }
}
