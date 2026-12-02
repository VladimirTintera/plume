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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.core.ui.tick
import eu.tintera.plume.core.video.VideoPlayer
import eu.tintera.plume.ui.model.formatDuration

/**
 * Tah po posuvníku videa: místo pod prstem ([fraction]) a režim přetáčení přehrávače
 * ([VideoPlayer.setScrubbing]), ve kterém obraz jde za prstem.
 *
 * Stav stránky, ne posuvníku: kdyby posuvník zmizel uprostřed tahu, puštění se neohlásí a režim
 * by zůstal zapnutý — přehrávání potlačené, ikona na pauze a obraz stojí (viděno na emulátoru).
 * Proto ho drží [VideoPage] a posuvník ho při odchodu z kompozice jen ukončí ([cancel]).
 */
@Stable
internal class VideoSeekState(private val player: VideoPlayer) {
    /** Během tažení posuvníku se ukazuje místo pod prstem, ne kde přehrávač zrovna je. */
    var fraction by mutableStateOf<Float?>(null)
        private set

    // Čte se jen v obsluze tahu, ne v kompozici — stav Compose netřeba.
    private var scrubbing = false

    // Tahem se tiká po dílcích, ne po pixelech — jako po sloupcích waveformu hlasovky.
    private var tickedStep = -1

    /**
     * Prst se posunul na [value]. S [liveFrame] skočí přehrávač za prstem (živý snímek pod
     * prstem). Vrací, jestli tah přešel hranici dílku a má tiknout haptika.
     */
    fun drag(value: Float, durationMs: Long, liveFrame: Boolean): Boolean {
        fraction = value
        val step = (value * VIDEO_SEEK_STEPS).toInt().coerceIn(0, VIDEO_SEEK_STEPS - 1)
        val crossed = step != tickedStep && tickedStep >= 0
        tickedStep = step
        if (liveFrame) {
            if (!scrubbing) {
                player.setScrubbing(true)
                scrubbing = true
            }
            player.seekTo((value * durationMs).toLong())
        }
        return crossed
    }

    /** Prst se zvedl: přehrávač skočí na místo pod ním a vrátí se z přetáčení. */
    fun finish(durationMs: Long) {
        fraction?.let { player.seekTo((it * durationMs).toLong()) }
        endScrubbing()
        fraction = null
        tickedStep = -1
    }

    /** Tah skončil bez puštění (posuvník zmizel): přehrávač se musí z přetáčení vrátit. */
    fun cancel() {
        endScrubbing()
        fraction = null
    }

    private fun endScrubbing() {
        if (scrubbing) {
            player.setScrubbing(false)
            scrubbing = false
        }
    }
}

/**
 * Posuvník videa s časy po stranách: tah tiká po dílcích, s [liveScrub] (bez storyboardu,
 * přehrávač to umí) ukazuje snímek pod prstem samo video.
 *
 * [onDrag] dostane každý posun prstem (drží ovládání na očích), [onFinished] puštění.
 */
@Composable
internal fun RowScope.VideoSeekBar(
    seek: VideoSeekState,
    positionMs: Long,
    durationMs: Long,
    buffered: ClosedFloatingPointRange<Float>?,
    liveScrub: Boolean,
    playing: Boolean,
    onDrag: () -> Unit,
    onFinished: () -> Unit,
) {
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
            /*
             * Bez storyboardu ukazuje snímek pod prstem samo video: přehrávač
             * skáče za prstem. Jen ve staženém úseku — mimo něj by si zdroj
             * přesunul stahování na místo, přes které prst jen přejíždí,
             * a obraz by stejně čekal na data. Tam zůstane poslední snímek.
             */
            val liveFrame = liveScrub && buffered != null && it in buffered
            if (seek.drag(it, durationMs, liveFrame)) haptics.tick()
        },
        onValueChangeFinished = {
            seek.finish(durationMs)
            onFinished()
        },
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
                buffered = buffered,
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
