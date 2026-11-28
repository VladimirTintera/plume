package eu.tintera.plume.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.KnownImagePaths
import eu.tintera.plume.ui.components.FileImageLoader
import org.koin.compose.koinInject

/**
 * Fotky pro sdílené komponenty (`:client:ui-components`, avatar) přes Coil — telefon, desktop
 * a iOS. Poskytuje ho `AppTheme` (`LocalFileImageLoader`).
 *
 * - **Poslední známá cesta** ([KnownImagePaths]) jako u [RemoteImage]: avatar, který letí ze
 *   seznamu do hlavičky konverzace, má fotku hned v prvním snímku, ne až po odpovědi flow.
 * - **Velikost se zadává předem** (`size(sizePx)`): painter se kreslí až s hotovým obrázkem,
 *   takže by Coil na velikost z kreslení čekal napořád. Se známou velikostí navíc vezme obrázek
 *   z paměťové keše hned při kompozici a avatar se po návratu na obrazovku neprolíná znovu.
 */
object CoilFileImageLoader : FileImageLoader {
    @Composable
    override fun rememberPainter(fileId: Int, sizePx: Int): Painter? {
        val state = rememberFileState(fileId)
        val knownPaths = koinInject<KnownImagePaths>()
        val readyPath = (state as? FileState.Ready)?.path
        SideEffect { readyPath?.let { knownPaths[fileId] = it } }

        val path = readyPath ?: knownPaths[fileId]
        val context = LocalPlatformContext.current
        val request = remember(path, sizePx) {
            path?.let { ImageRequest.Builder(context).data(localImage(it)).size(sizePx).build() }
        }
        val painter = rememberAsyncImagePainter(model = request)
        val painterState by painter.state.collectAsState()
        return painter.takeIf { request != null && painterState is AsyncImagePainter.State.Success }
    }
}
