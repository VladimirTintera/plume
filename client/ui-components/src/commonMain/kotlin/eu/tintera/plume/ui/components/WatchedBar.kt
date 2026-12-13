package eu.tintera.plume.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Proužek zhlédnutého přes spodek náhledu videa ([fraction] 0–1, kam až uživatel dokoukal), jako
 * na YouTube — na telefonu, desktopu, iOS i televizi (bublina, karta příspěvku, Rozkoukaná videa).
 *
 * - **Bílý na tmavé dráze**, jako posuvník přehrávače: leží na libovolném obrázku a barva z motivu
 *   by na něm nebyla čitelná. Proto nebere `LocalPlumeColors`.
 * - **Šířku dává volající** (`fillMaxWidth` uvnitř), umístění taky (`align(BottomCenter)`).
 *
 * Dřív tři kopie (bublina a řádek Rozkoukaných na telefonu, `WatchedBar` na televizi), každá
 * s jinou výškou i průhledností dráhy.
 */
@Composable
fun WatchedBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = WatchedBarHeight) {
    Box(modifier.fillMaxWidth().height(height).background(Color.Black.copy(alpha = TRACK_ALPHA))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Color.White))
    }
}

/** Výška proužku na telefonu; televize na dálku bere silnější ([WatchedBarHeightTv]). */
val WatchedBarHeight: Dp = 3.dp

/** Výška proužku na televizi — ze tří metrů je tenký proužek telefonu skoro neviditelný. */
val WatchedBarHeightTv: Dp = 4.dp

private const val TRACK_ALPHA = 0.45f
