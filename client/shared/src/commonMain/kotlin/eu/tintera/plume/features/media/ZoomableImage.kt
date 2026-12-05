package eu.tintera.plume.features.media

import kotlinx.datetime.TimeZone
import eu.tintera.plume.core.files.savedFileName
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.ui.rememberFileState
import eu.tintera.plume.core.ui.fileDragSupported
import eu.tintera.plume.core.ui.DraggedFile
import kotlinx.coroutines.flow.Flow
import eu.tintera.plume.core.ui.aspectRatioOf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.ui.RemoteImage
import eu.tintera.plume.core.ui.zoomLoadsFullResolution
import eu.tintera.plume.features.conversation.items.SpoilerOverlay
import eu.tintera.plume.core.ui.photoKey
import eu.tintera.plume.core.ui.sharedNavElement
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.media_photo
import org.jetbrains.compose.resources.stringResource

/**
 * Fotka ze zprávy s přiblížením: mechaniku nese [ZoomableMediaPage] (sdílená se sdílením do
 * chatu), tady je jen to, co patří zprávě — ostrá verze s náhledem, sdílený prvek z bubliny
 * a spoiler, který odkryje první ťuknutí.
 */
@Composable
internal fun ZoomableImage(
    photo: MessageMedia.Photo,
    messageId: Long,
    /** Čas zprávy pro jméno taženého souboru; `null` = fotka se z okna ven netáhne. */
    dragSentAt: Int?,
    /** Rozpoznaný text na téhle fotce — zvýrazní se na ní a jde na ní vybírat; `null` = žádný. */
    photoText: PhotoText?,
    onToggleTextLine: (index: Int) -> Unit,
    caption: String,
    placement: MediaPagePlacement,
    dismissDrag: Animatable<Float, *>,
    gestures: MediaPageGestures,
    /** Spoiler přes fotku; `null` = nic nezakrývá. */
    spoiler: MediaSpoiler? = null,
    modifier: Modifier = Modifier,
    /** Přiblížení z klávesnice (+/−/0), viz [ZoomableMediaPage]. */
    zoomSteps: Flow<ZoomStep>? = null,
) {
    val hidden = spoiler.hidden
    // Táhne se ostrá verze, a jen stažená — stav se sleduje, stahuje ji `RemoteImage` níž.
    val full = rememberFileState(photo.fullFileId.takeIf { dragSentAt != null && fileDragSupported }, download = false)
    val dragOut = if (dragSentAt != null && !hidden) {
        {
            (full as? FileState.Ready)?.let { ready ->
                DraggedFile(ready.path, savedFileName(null, ready.path, dragSentAt, TimeZone.currentSystemDefault()))
            }
        }
    } else {
        null
    }
    ZoomableMediaPage(
        aspectRatio = aspectRatioOf(photo.width, photo.height),
        caption = caption,
        placement = placement,
        dismissDrag = dismissDrag,
        gestures = gestures.copy(onTap = { if (hidden) spoiler?.onReveal?.invoke() else gestures.onTap() }, dragOut = dragOut),
        zoomable = !hidden,
        zoomSteps = zoomSteps,
        modifier = modifier,
        cardModifier = Modifier.sharedNavElement(photoKey(messageId), besidePanes = true),
    ) {
        RemoteImage(
            // Ostrá verze; zmenšenina z bubliny slouží jako okamžitý náhled, než se dotáhne.
            // Ta je skoro vždycky už na disku, protože ji kreslila konverzace.
            fileId = photo.fullFileId,
            thumbnailFileId = photo.fileId,
            contentDescription = stringResource(Res.string.media_photo),
            // Karta má poměr stran fotky, takže `Crop` nic neukrojí — jen zakryje zaokrouhlení.
            // Soubor bez náhledu rozměry nemá a karta je čtverec; tam by `Crop` ukrojil kraje.
            contentScale = if (photo.width > 0 && photo.height > 0) ContentScale.Crop else ContentScale.Fit,
            background = Color.Transparent,
            // Přiblížení jde do 5×; z obrázku velkého jako karta by se jen roztahovalo.
            fullResolution = zoomLoadsFullResolution,
            modifier = Modifier
                .fillMaxSize()
                .spoilerBlur(spoiler),
        )

        if (spoiler != null) {
            SpoilerOverlay(
                visible = !spoiler.revealed,
                modifier = Modifier.fillMaxSize(),
                sensitive = photo.isSensitive,
            )
        }

        AnimatedVisibility(
            visible = photoText != null,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Poslední text se drží i během mizení, ať zvýraznění nezmizí skokem dřív než závoj.
            val shown = remember { mutableStateOf(photoText) }
            if (photoText != null) shown.value = photoText
            shown.value?.let { PhotoTextHighlights(it.text.lines, it.selected, onToggleTextLine) }
        }
    }
}
