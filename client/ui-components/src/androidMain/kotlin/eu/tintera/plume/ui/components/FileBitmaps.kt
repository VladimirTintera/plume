package eu.tintera.plume.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Obrázek souboru TDLib zmenšený na [targetPx] (kratší strana); `null`, dokud se nestáhne.
 * Odběr [FileRepository.file] stažení spustí sám, dekóduje se mimo hlavní vlákno.
 *
 * **Při změně souboru vrátí hned `null`**: klíče `produceState` restartují jen producenta,
 * hodnota by zůstala z minulého souboru — náhled chatu na televizi ukazoval obrázek prvního
 * zaostřeného chatu u všech dalších a karta hodinek po přeskládání seznamu fotku jiného chatu
 * (obojí ověřeno na emulátoru). Proto `key`, který zahodí i hodnotu.
 */
@Composable
fun rememberFileBitmap(files: FileRepository, fileId: Int?, targetPx: Int): ImageBitmap? =
    key(files, fileId, targetPx) {
        produceState<ImageBitmap?>(initialValue = null) {
            if (fileId == null) return@produceState
            val ready = files.file(fileId).first { it is FileState.Ready } as FileState.Ready
            value = withContext(Dispatchers.IO) { decodeSampledBitmap(ready.path, targetPx)?.asImageBitmap() }
        }.value
    }

/**
 * Dekóduje obrázek zmenšený rovnou při čtení (`inSampleSize`, mocnina dvou) tak, aby kratší
 * strana byla aspoň [minSidePx]. Plnou velikost netřeba — fotka chatu má přes 600 px, avatar
 * na hodinkách 40. `null`, když soubor obrázek není (nebo není celý).
 */
fun decodeSampledBitmap(path: String, minSidePx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= minSidePx) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/**
 * [FileImageLoader] přes [rememberFileBitmap] — pro televizi a hodinky, které Coil nemají.
 * [files] se volá v kompozici (Koin podle účtu: `BitmapFileImageLoader { koinInject() }`).
 */
class BitmapFileImageLoader(private val files: @Composable () -> FileRepository) : FileImageLoader {
    @Composable
    override fun rememberPainter(fileId: Int, sizePx: Int): Painter? {
        val bitmap = rememberFileBitmap(files(), fileId, sizePx) ?: return null
        return remember(bitmap) { BitmapPainter(bitmap) }
    }
}
