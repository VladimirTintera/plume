package eu.tintera.plume.features.calls

import eu.tintera.plume.core.ui.ShapeMorphs
import eu.tintera.plume.core.ui.MorphShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.LinearEasing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import eu.tintera.plume.core.telegram.ActiveCall
import eu.tintera.plume.core.telegram.CallPhase
import eu.tintera.plume.core.ui.Avatar

/**
 * Fotka protějšku. **Dokud hovor čeká** (zvoní, vytáčí se, spojuje), dýchá v tvaru
 * [ShapeMorphs.Live] — kruh ↔ SoftBurst, tentýž „živý signál" jako tlačítko při nahrávání.
 * Tvar je ořez fotky, ne plocha za ní: fotka se nedeformuje, mění se jen to, kudy vede její
 * okraj. Po spojení fotka dosedne zpátky do kruhu — hovor už nečeká, a co se hýbe pořád,
 * přestane cokoli znamenat.
 *
 * Dech je mělký ([CALL_BREATH_DEPTH], jen půl cesty k SoftBurstu — celý byl na fotce zubatý)
 * a střídá směr: jeden nádech se tvar pootočí doprava, další doleva, takže se fotka netočí
 * pořád jedním směrem. Obojí jede po sinusoidě z jednoho cyklu o dvou nádeších, a tak sedí
 * v kroku: vrchol otočení připadne na vrchol nádechu a v kruhu je úhel nulový.
 *
 * Průběh se čte až při kreslení (`graphicsLayer`), takže se fotka ani iniciály každý snímek
 * nesestavují znovu.
 */
@Composable
internal fun CallAvatar(call: ActiveCall, name: String, avatarFileId: Int?, size: Dp) {
    val waiting = call.phase == CallPhase.Ringing || call.phase == CallPhase.Calling || call.phase == CallPhase.Connecting
    // Násobí dýchání: po spojení tvar plynule dojede do kruhu, místo aby skočil z půlky morfu.
    val strength = animateFloatAsState(
        targetValue = if (waiting) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "call-breath-strength",
    )
    val breathes by remember { derivedStateOf { strength.value > 0f } }
    // Fáze cyklu dvou nádechů, 0..1.
    val cycle = if (breathes) {
        rememberInfiniteTransition(label = "call-breath").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(CALL_BREATH_MS * 4, easing = LinearEasing)),
            label = "call-breath-cycle",
        )
    } else {
        null
    }
    Avatar(
        chatId = call.userId,
        title = name,
        avatarFileId = avatarFileId,
        size = size,
        // Ořez dělá vrstva; kruh z avataru by tvar seřízl na kruh.
        shape = RectangleShape,
        modifier = Modifier.graphicsLayer {
            val phase = 2f * PI.toFloat() * (cycle?.value ?: 0f)
            val inhale = (1f - cos(2f * phase)) / 2f
            shape = MorphShape(
                ShapeMorphs.Live,
                progress = strength.value * CALL_BREATH_DEPTH * inhale,
                angle = strength.value * CALL_BREATH_ROTATION * sin(phase),
            )
            clip = true
        },
    )
}

/** Půlperioda dýchání — pomalejší než nahrávání (900 ms): čekání na hovor není spěch. */
private const val CALL_BREATH_MS = 1400

/** Nejvyšší průběh morfu: polovina cesty ke SoftBurstu, vlny tak zůstanou mělké. */
private const val CALL_BREATH_DEPTH = 0.5f

/** Úhel ve vrcholu nádechu, střídavě na obě strany. */
private const val CALL_BREATH_ROTATION = 20f
