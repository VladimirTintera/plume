package eu.tintera.plume.features.media

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.core.ui.tick
import eu.tintera.plume.video.ScrubEvent
import eu.tintera.plume.video.VideoAction
import eu.tintera.plume.video.VideoChapter
import eu.tintera.plume.video.VideoProgress
import eu.tintera.plume.video.marks
import eu.tintera.plume.ui.model.formatDuration

/**
 * Tah po posuvníku videa: místo pod prstem ([fraction]) a živé přetáčení session
 * ([ScrubEvent.MoveTo]); jestli přehrávač jde za prstem (bez storyboardu, ve staženém úseku),
 * rozhoduje session pro všechny platformy.
 *
 * Stav stránky, ne posuvníku: kdyby posuvník zmizel uprostřed tahu, puštění se neohlásí a režim
 * přetáčení by zůstal zapnutý — přehrávání potlačené, ikona na pauze a obraz stojí (viděno na
 * emulátoru). Proto ho drží [VideoPage] a posuvník ho při odchodu z kompozice jen zruší ([cancel]).
 */
@Stable
internal class VideoSeekState(private val dispatch: (VideoAction) -> Unit) {
    /** Během tažení posuvníku se ukazuje místo pod prstem, ne kde přehrávač zrovna je. */
    var fraction by mutableStateOf<Float?>(null)
        private set

    // Tahem se tiká po dílcích, ne po pixelech — jako po sloupcích waveformu hlasovky.
    private var tickedStep = -1

    /** Prst se posunul na [value]. Vrací, jestli tah přešel hranici dílku a má tiknout haptika. */
    fun drag(value: Float, durationMs: Long): Boolean {
        fraction = value
        val step = (value * VIDEO_SEEK_STEPS).toInt().coerceIn(0, VIDEO_SEEK_STEPS - 1)
        val crossed = step != tickedStep && tickedStep >= 0
        tickedStep = step
        if (durationMs > 0) dispatch(VideoAction.Scrub(ScrubEvent.MoveTo((value * durationMs).toLong())))
        return crossed
    }

    /** Prst se zvedl: video skočí na místo pod ním. */
    fun finish() = end(ScrubEvent.Commit)

    /** Tah skončil bez puštění (posuvník zmizel): přetáčení se zruší. */
    fun cancel() = end(ScrubEvent.Cancel)

    private fun end(event: ScrubEvent) {
        if (fraction != null) dispatch(VideoAction.Scrub(event))
        fraction = null
        tickedStep = -1
    }
}

/**
 * Posuvník videa s časy po stranách: tah tiká po dílcích a přetáčí živě ([VideoSeekState]);
 * kapitoly dělí dráhu mezerami jako na televizi.
 *
 * [onDrag] dostane každý posun prstem (drží ovládání na očích).
 */
@Composable
internal fun RowScope.VideoSeekBar(
    seek: VideoSeekState,
    progress: VideoProgress,
    chapters: List<VideoChapter>,
    playing: Boolean,
    onDrag: () -> Unit,
) {
    val positionMs = progress.positionMs
    val durationMs = progress.durationMs
    val fraction = seek.fraction
        ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val haptics = LocalHapticFeedback.current
    // Posuvník zmizel uprostřed tahu (lišta se schovala, stránka odjela):
    // tah skončil bez puštění, přehrávač se musí z přetáčení vrátit.
    DisposableEffect(Unit) {
        onDispose { seek.cancel() }
    }
    Text(
        text = formatDuration(((fraction * durationMs) / 1000).toInt()),
        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        color = Color.White,
    )
    // Vlastní dráhu bere jen varianta se stavem (od material3 1.13 už ne ta
    // s `value`); stav se srovná s polohou videu stejně, jako to ta s `value` dělá uvnitř.
    val sliderState = remember { SliderState(fraction) }
    sliderState.value = fraction
    Slider(
        state = sliderState,
        onValueChange = {
            onDrag()
            if (seek.drag(it, durationMs)) haptics.tick()
        },
        onValueChangeFinished = seek::finish,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
        ),
        /*
         * Dráha se vlní, dokud video hraje, a po pozastavení i během tahu se
         * narovná — tentýž význam jako vlnka hrající hlasovky („teď zní", viz
         * `docs/poznatky/prohlizec-medii.md`, „Video"). Přechod amplitudy animuje indikátor sám.
         */
        track = { sliderState ->
            VideoSeekTrack(
                progress = { sliderState.value },
                buffered = progress.buffered,
                chapterMarks = remember(chapters, durationMs) { chapters.marks(durationMs) },
                wavy = playing && seek.fraction == null,
            )
        },
        modifier = Modifier.weight(1f),
    )
    Text(
        text = formatDuration((durationMs / 1000).toInt()),
        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        color = Color.White,
    )
}

/** Na kolik dílků se posuvník videa dělí, když tiká haptika (po pětinách procenta by bzučel). */
private const val VIDEO_SEEK_STEPS = 20
