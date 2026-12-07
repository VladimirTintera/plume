package eu.tintera.plume.features.conversation.items

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/**
 * Pružný příchod nové zprávy: naskočí z menšího měřítka od strany odesílatele, s jemným
 * přeskokem (spatial spec), a **dojede na své místo spolu se sousedy**. Jen u zpráv, které
 * přišly, když byla konverzace otevřená, a jen jednou — položka se při scrollu skládá znovu
 * a pružit by nemělo co. Zpráva s letem ze vstupního pole má vlastní animaci, ta se nepřebíjí.
 *
 * **Dojezd se sousedy.** Nová zpráva stojí v seznamu hned na svém místě, kdežto starší zprávy
 * nad ní se posouvají nahoru o její výšku pružinou `animateItem`. Dokud stála a jen se prolínala,
 * projížděla přes ni starší zpráva (a předěl dne) a přes průhlednou novou zprávu prosvítala —
 * u vysoké karty s náhledem odkazu jako dvojexpozice. Teď vyjede zpod pole o tutéž vzdálenost
 * ([MESSAGE_SPACING] navíc) toutéž pružinou ([NeighbourPlacement]), takže se se sousedem nepotká.
 * Pružina NENÍ z `MotionScheme`: musí přesně kopírovat výchozí `placementSpec` `animateItem`.
 */
@Composable
internal fun Modifier.arrival(frame: MessageFrameData, scope: ConversationItemScope): Modifier {
    val start = remember(frame.key) {
        if (frame.flight == null && scope.motion.claimArrival(frame.key, frame.message.timestamp)) ARRIVAL_SCALE else 1f
    }
    val raised = raisedOnArrival(frame.key, arriving = frame.flight != null || start != 1f)
    if (start == 1f) return raised
    val scale = remember(frame.key) { Animatable(start) }
    // Kolik z výšky zprávy (s mezerou) ještě zbývá dojet: 1 = celá pod svým místem.
    val rise = remember(frame.key) { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(frame.key) {
        launch { rise.animateTo(0f, NeighbourPlacement) }
        scale.animateTo(1f, spec)
    }
    val outgoing = frame.message.isOutgoing
    return raised.graphicsLayer {
        translationY = (size.height + MESSAGE_SPACING.toPx()) * rise.value
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 1f)
    }
}

/**
 * Výchozí `placementSpec` `animateItem` (stiffness MediumLow, bez přeskoku) — po něm se
 * posouvají sousedé nové zprávy. Práh viditelnosti malý: jde o podíl výšky, ne o pixely.
 */
private val NeighbourPlacement = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)

/** Z jakého měřítka nová zpráva naskočí. */
private const val ARRIVAL_SCALE = 0.85f

/**
 * Nově příchozí zpráva se kreslí NAD sousedy, dokud k ní nedojedou. Týká se hlavně cíle letu
 * odeslané zprávy: ten stojí po přistání na svém místě (posunout ho nejde, pohnul by cílem
 * sdíleného prvku), kdežto starší zprávy nad ním dojíždějí nahoru pružinou `animateItem` —
 * a seznam kreslí starší položky přes novější, takže dojíždějící zpráva na chvíli překryla
 * horní okraj nové (u vysoké karty s náhledem odkazu celý text nad obrázkem). Nad nimi starší
 * zpráva vyjede zpod nové, jako ze štosu. Příchozí zpráva dojíždí se sousedy ([arrival]),
 * vrstva je u ní jen pojistka.
 *
 * [arriving] se čte jen při prvním složení (přílet je jednou); po [ARRIVAL_RAISE_MS] se pořadí
 * vrátí — to už se nic nepřekrývá a výměna pořadí není vidět. Čeká se animací, ne `delay`,
 * takže ji zpomalí i zpomalené animace systému, stejně jako pružinu sousedů.
 */
@Composable
private fun Modifier.raisedOnArrival(key: Any, arriving: Boolean): Modifier {
    var raised by remember(key) { mutableStateOf(arriving) }
    if (raised) {
        LaunchedEffect(key) {
            animate(0f, 1f, animationSpec = tween(ARRIVAL_RAISE_MS, easing = LinearEasing)) { _, _ -> }
            raised = false
        }
    }
    return if (raised) zIndex(1f) else this
}

/** Jak dlouho je nová zpráva nad sousedy — s rezervou déle, než dojede pružina `animateItem`. */
private const val ARRIVAL_RAISE_MS = 1000

