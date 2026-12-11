package eu.tintera.plume.features.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import eu.tintera.plume.video.UpNextCountdown

/**
 * Odpočet do dalšího videa na stránce prohlížeče. Pravidla (kdy začne, zrušení, pustit hned,
 * délka) jsou JEDNA pro všechny přehrávače, `UpNextCountdown` z `:client:video` — televize je
 * bere stejně. Tady je jen, co platí pro prohlížeč: kam se pokračuje ([VideoSkip.onAutoNext],
 * skok pageru) a kdy smí běžet ([allowed]: video dohrálo na vybrané stránce na celé obrazovce,
 * ne v okénku a ne se zamčeným ovládáním, kde by odpočet nebyl vidět).
 *
 * Klíčem je přehrávač: odpočet patří jednomu videu a s jinou stránkou vzniká nový. Časovač běží
 * ve scope stránky; s odchodem stránky nebo s novým odpočtem se ten starý zruší, jinak by
 * předchozí video přeskočilo i po odchodu.
 */
@Composable
internal fun rememberVideoUpNext(key: Any, skip: VideoSkip?, allowed: Boolean): UpNextCountdown<() -> Unit> {
    val scope = rememberCoroutineScope()
    val countdown = remember(key) { UpNextCountdown<() -> Unit>(scope, play = { it() }) }
    DisposableEffect(countdown) { onDispose { countdown.cancel() } }
    val next = skip?.onAutoNext?.takeIf { allowed }
    // Klíč je jen „je kam a smí se": nová instance skoku z každé rekompozice odpočet nerestartuje.
    LaunchedEffect(countdown, next != null) {
        if (next != null) countdown.onEnded(next) else countdown.cancel()
    }
    return countdown
}

/**
 * Prstenec odpočtu kolem tlačítka Další: oblouk dorůstá po směru hodinových ručiček. Kreslí se
 * vně tlačítka, takže tvar ani dotyková plocha tlačítka se nemění. Stav [ring] se čte až při
 * kreslení: tiknutí odpočtu jen překreslí prstenec.
 */
internal fun Modifier.upNextRing(ring: State<UpNextCountdown.State<*>>?): Modifier =
    if (ring == null) {
        this
    } else {
        drawWithContent {
            drawContent()
            val countdown = ring.value
            if (!countdown.running) return@drawWithContent
            val inset = RING_GAP.toPx() + RING_WIDTH.toPx() / 2
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = 360f * countdown.progress,
                useCenter = false,
                topLeft = Offset(-inset, -inset),
                size = Size(size.width + 2 * inset, size.height + 2 * inset),
                style = Stroke(width = RING_WIDTH.toPx(), cap = StrokeCap.Round),
            )
        }
    }

private val RING_GAP = 3.dp
private val RING_WIDTH = 3.dp
