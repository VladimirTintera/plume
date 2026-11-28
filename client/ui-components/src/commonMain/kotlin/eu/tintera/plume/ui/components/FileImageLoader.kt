package eu.tintera.plume.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter

/**
 * Jak se na téhle platformě kreslí obrázek souboru TDLib (fotka chatu, později náhledy).
 *
 * Sdílené komponenty Coil ani `BitmapFactory` neznají: telefon, desktop a iOS dodají načítání
 * přes Coil (s pamětí cest a dekódováním mimo hlavní vlákno), televize a hodinky
 * [BitmapFileImageLoader] z `androidMain` — dekódování rovnou zmenšené, levné televize
 * a hodinky mají paměti málo a Coil by do jejich APK přibyl jen kvůli tomu.
 */
@Stable
interface FileImageLoader {
    /**
     * Obrázek souboru [fileId] zmenšený aspoň na [sizePx] (kratší strana), `null`, dokud není
     * stažený a dekódovaný. Stažení spustí sám. Při změně [fileId] vrátí hned `null`, ne
     * obrázek předchozího souboru (recyklované položky seznamu).
     */
    @Composable
    fun rememberPainter(fileId: Int, sizePx: Int): Painter?
}

/**
 * Načítání obrázků pro sdílené komponenty. Bez výchozí hodnoty: aplikace, která ho zapomene
 * poskytnout, má spadnout u prvního avataru, ne tiše kreslit jen iniciály.
 */
val LocalFileImageLoader = staticCompositionLocalOf<FileImageLoader> {
    error("FileImageLoader není poskytnutý — kořen aplikace ho musí dodat (LocalFileImageLoader).")
}
