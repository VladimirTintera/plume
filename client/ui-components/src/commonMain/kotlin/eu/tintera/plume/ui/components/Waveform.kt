package eu.tintera.plume.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/**
 * Sloupce vlny hlasovky — telefon, televize i hodinky. Přehraná část ([progress]) v [played],
 * zbytek v [unplayed]. Sloupec je 60 % svého dílu, nejnižší sloupec je stejně vysoký jako široký,
 * takže ticho je řada teček.
 *
 * [bars] jsou úrovně 0–1 už převzorkované (`resampleWaveform` z `core`, kolik sloupců se
 * vejde): bez dat (stará hlasovka) jsou nulové a z vlny je řada teček, ne prázdno. Dřív měl
 * každý klient vlastní kresbu — jiná šířka sloupců, jiná nejnižší výška, jiné ticho.
 */
@Composable
fun Waveform(
    bars: List<Float>,
    progress: Float,
    played: Color,
    unplayed: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (bars.isEmpty()) return@Canvas
        val step = size.width / bars.size
        val barWidth = (step * BAR_SHARE).coerceAtLeast(1f)
        val minHeight = barWidth
        bars.forEachIndexed { index, value ->
            val height = minHeight + (size.height - minHeight) * value.coerceIn(0f, 1f)
            drawRoundRect(
                color = if ((index + 0.5f) / bars.size <= progress) played else unplayed,
                topLeft = Offset(index * step, (size.height - height) / 2),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

/** Kolik ze svého dílu sloupec zabere; zbytek je mezera. */
private const val BAR_SHARE = 0.6f
