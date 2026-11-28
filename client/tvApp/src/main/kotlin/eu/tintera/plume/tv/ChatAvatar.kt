package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.ui.components.rememberFileBitmap
import org.koin.compose.koinInject

/*
 * Avatar chatu je sdílený (`ChatAvatar` a `avatarShape` z `:client:ui-components`, stejný jako na
 * telefonu a hodinkách); barvy mu dává `LocalPlumeColors`, fotky `LocalFileImageLoader` a id
 * Uložených zpráv `LocalSavedMessagesChatId` z kořene aplikace (`TvTheme`). Název chatu
 * (`chatTitle`) je odtamtud taky.
 */

/**
 * Obrázek souboru TDLib zmenšený na [targetPx] (kratší strana); `null`, dokud se nestáhne
 * (`rememberFileBitmap` z `:client:ui-components`: dekóduje rovnou zmenšené — levné televize
 * mají paměti málo — a při změně souboru hned vrátí `null`).
 */
@Composable
fun rememberImage(fileId: Int?, targetPx: Int): ImageBitmap? =
    rememberFileBitmap(koinInject<FileRepository>(), fileId, targetPx)
