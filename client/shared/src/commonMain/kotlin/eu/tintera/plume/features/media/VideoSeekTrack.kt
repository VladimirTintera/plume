package eu.tintera.plume.features.media

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.layout.fillMaxWidth
import kotlin.math.max
import kotlin.math.min

/**
 * Dráha posuvníku videa: přehraná část (vlní se, dokud video hraje) a pod ní **stažený úsek**
 * světlejší barvou, jako v přehrávačích na webu. Dřív byl stav stahování zvlášť, kroužek v rohu
 * karty, který se ťuknutím rozvinul do čáry — dvě čáry přes video říkaly skoro totéž.
 *
 * - **Úsek se kreslí PŘES dráhu indikátoru**, ne pod ní: bílá s průhledností přes průhlednou
 *   bílou dá světlejší odstín a přes plnou bílou přehrané části nic nezmění.
 * - **Kapitoly jsou mezery v dráze** (`chapterMarks`), vymazané do průhledna: přes video
 *   by tmavý pruh jako na televizi na tmavém záběru zmizel.
 * - **Začíná až za mezerou u přehrané části** (geometrie z `LinearWavyProgressModifiers`
 *   v material3: dráha začíná `hlava + mezera + 2 × poloměr zakončení`), jinak by mezeru zalil.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoSeekTrack(
    progress: () -> Float,
    buffered: ClosedFloatingPointRange<Float>?,
    chapterMarks: List<Float>,
    wavy: Boolean,
    modifier: Modifier = Modifier,
) {
    val trackStroke = WavyProgressIndicatorDefaults.linearTrackStroke
    val gap = WavyProgressIndicatorDefaults.LinearIndicatorTrackGapSize
    LinearWavyProgressIndicator(
        progress = progress,
        color = Color.White,
        trackColor = TRACK_COLOR,
        amplitude = { if (wavy) 1f else 0f },
        trackStroke = trackStroke,
        gapSize = gap,
        modifier = modifier
            .fillMaxWidth()
            // Mezery kapitol se z dráhy VYMAŽOU (průhledné jako na televizi tmavé), proto vlastní vrstva.
            .graphicsLayer { if (chapterMarks.isNotEmpty()) compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawBuffered(buffered, progress, trackStroke.width, gap.toPx())
                val markGap = CHAPTER_GAP.toPx()
                for (mark in chapterMarks) {
                    drawRect(
                        Color.Black,
                        topLeft = Offset(mark * size.width - markGap / 2f, 0f),
                        size = Size(markGap, size.height),
                        blendMode = BlendMode.Clear,
                    )
                }
            },
    )
}

/** Stažený úsek přes dráhu za přehranou částí. */
private fun DrawScope.drawBuffered(buffered: ClosedFloatingPointRange<Float>?, progress: () -> Float, strokeWidth: Float, gapPx: Float) {
    if (buffered == null) return
    val cap = strokeWidth / 2f
    val width = size.width
    val head = progress().coerceIn(0f, 1f) * width
    // Kde začíná dráha za přehranou částí — stejně jako v indikátoru.
    val trackStart = if (head < cap) cap else head.coerceIn(cap, width - cap) + min(head - cap, gapPx) + cap * 2
    val start = max(buffered.start * width, trackStart).coerceAtLeast(cap)
    val end = min(buffered.endInclusive * width, width - cap)
    if (end > start) {
        drawLine(
            color = BUFFERED_COLOR,
            start = Offset(start, size.height / 2f),
            end = Offset(end, size.height / 2f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

/** Nestažená část dráhy. */
internal val TRACK_COLOR = Color.White.copy(alpha = 0.25f)

/** Stažený úsek; přes [TRACK_COLOR] dá zhruba polovinu bílé. */
private val BUFFERED_COLOR = Color.White.copy(alpha = 0.35f)

/** Šířka mezery mezi kapitolami v dráze (jako na televizi). */
private val CHAPTER_GAP = 3.dp
