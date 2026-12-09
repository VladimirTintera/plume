package eu.tintera.plume.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.telegram.MessageMedia

/**
 * Hod kostkou, šipkami, míčem nebo automatem: vrstvy animace `.tgs` přes sebe (automat jich má
 * pět) přes sdílený [TgsSticker]. Telefon i televize; platforma dodá cestu ke staženému souboru
 * vrstvy ([layerPath]), znak pod spodní vrstvou ([placeholder]) a oslavu výhry ([onWin]).
 *
 * - **Výsledek je v animaci NAKRESLENÝ**: poslední snímek ukazuje, co padlo, takže se navrch
 *   žádné číslo nekreslí.
 * - **Hraje jednou, ne ve smyčce**, a jen hod, který přišel před očima ([throwNow], pravidlo
 *   `DiceThrows` v `ui-model`); hod z historie se ukáže rovnou posledním snímkem. Ve smyčce by
 *   se házelo pořád dokola a výsledek by byl vidět jen na okamžik.
 * - **Dokud výsledek nedorazil** (vlastní hod čeká na server), točí se úvodní animace ve smyčce.
 * - **Hotovo je, až doběhnou VŠECHNY vrstvy** — válce automatu nekončí naráz.
 * - **Výhra** se hlásí na snímku od serveru ([MessageMedia.Dice.successFrame]: míč propadne
 *   košem, šipka zasáhne střed) a jen s [celebrate]; u automatu poslední vrstva (pravý válec
 *   dotočí poslední).
 */
@Composable
fun DiceLayers(
    dice: MessageMedia.Dice,
    throwNow: Boolean,
    layerPath: @Composable (fileId: Int) -> String?,
    modifier: Modifier = Modifier,
    maxFrameRate: Int = FULL_STICKER_FRAME_RATE,
    celebrate: Boolean = false,
    onWin: () -> Unit = {},
    placeholder: @Composable () -> Unit,
) {
    var thrown by remember { mutableStateOf(!throwNow) }
    val finishedLayers = remember(dice.layers) { mutableSetOf<Int>() }
    val playback = when {
        dice.rolling -> StickerPlayback.Loop
        thrown -> StickerPlayback.LastFrame
        else -> StickerPlayback.Once
    }
    val winFrame = dice.successFrame.takeIf { celebrate && it > 0 } ?: 0
    Box(modifier) {
        dice.layers.forEachIndexed { index, fileId ->
            key(fileId) {
                TgsSticker(
                    path = layerPath(fileId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    playback = playback,
                    maxFrameRate = maxFrameRate,
                    onFinished = {
                        finishedLayers += fileId
                        if (finishedLayers.size == dice.layers.size) thrown = true
                    },
                    markerFrame = if (index == dice.layers.lastIndex) winFrame else 0,
                    onMarker = onWin,
                    // Znak drží místo jen pod spodní vrstvou; nad ní by se zdvojil.
                    placeholder = { if (index == 0) placeholder() },
                )
            }
        }
    }
}
