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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.compositionLocalOf
import eu.tintera.plume.core.telegram.ChatMessage
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Stable
import kotlinx.coroutines.launch

/**
 * Pružný příchod nové zprávy: naskočí z menšího měřítka od strany odesílatele, s jemným
 * přeskokem (spatial spec), a **dojede na své místo spolu se sousedy** ([followNeighbours]).
 * Naskočení jen u zpráv, které přišly, když byla konverzace otevřená, a jen jednou — položka se
 * při scrollu skládá znovu a pružit by nemělo co. Zpráva s letem ze vstupního pole má vlastní
 * animaci, ta se nepřebíjí.
 */
@Composable
internal fun Modifier.arrival(frame: MessageFrameData, scope: ConversationItemScope, follow: NeighbourFollow): Modifier {
    val start = remember(frame.key) {
        if (frame.flight == null && scope.motion.claimArrival(frame.key, frame.message.timestamp)) ARRIVAL_SCALE else 1f
    }
    remember(frame.key) { follow.fromZero = start != 1f }
    val followed = raisedOnArrival(frame.key, arriving = frame.flight != null || start != 1f)
        .followNeighbours(frame.key, frame.message, follow)
    if (start == 1f) return followed
    val scale = remember(frame.key) { Animatable(start) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(frame.key) { scale.animateTo(1f, spec) }
    val outgoing = frame.message.isOutgoing
    return followed.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 1f)
    }
}

/** Sledování sousedů zprávy [key] ([NeighbourFollow]); podává ho položka bublině přes [LocalNeighbourFollow]. */
@Composable
internal fun rememberNeighbourFollow(key: Any): NeighbourFollow {
    val coroutineScope = rememberCoroutineScope()
    return remember(key) { NeighbourFollow(coroutineScope) }
}

/**
 * [NeighbourFollow] položky pro její bublinu (`MessageBox`): narůstání bubliny se dojíždí uvnitř
 * jejího ořezu. `null` mimo seznam (kopie v nabídce nad zprávou).
 */
internal val LocalNeighbourFollow = compositionLocalOf<NeighbourFollow?> { null }

/**
 * Zpráva, která NAROSTLA nebo právě přišla, dojíždí na místo spolu se sousedy nad sebou.
 *
 * Seznam ji rozvrhne v nové výšce hned, kdežto starší zprávy nad ní se posouvají nahoru o přírůstek
 * pružinou `animateItem`. Dokud zpráva stála, projížděly jejím horním okrajem: příchozí zpráva
 * se prolínala a přes ni prosvítala předchozí (u karty s náhledem odkazu dvojexpozice přes celou
 * kartu), a zpráva, které náhled odkazu dorazil od serveru až dodatečně, skočila z bubliny na
 * kartu a dojíždějící předchozí zpráva přes ni na chvíli přejela — přes ještě průhlednou plochu
 * nenačteného obrázku i prosvítala.
 *
 * Teď se obsah při narůstání **jen při kreslení** odsune dolů o přírůstek, ořízne a pak jede
 * nahoru toutéž pružinou jako sousedé ([NeighbourPlacement]): horní okraj zprávy drží zákryt se
 * sousedem a nový kus se odkryje zespodu. Rozvržení se nemění — hlášení přečtení, sdílený prvek
 * letu ani dotyk o posunu neví.
 * - **Narůstání bubliny se dojíždí UVNITŘ jejího ořezu** ([NeighbourFollow.bubbleShift],
 *   [drawFollowingNeighbours] v `MessageBox`): posouvá se jen obsah bubliny, spodní hrana zůstává
 *   zaoblená a čip reakce přes ni na místě. Dokud se posouvala celá položka a ořezávala na své
 *   spodní hraně, zmizel u prodloužené upravené zprávy na dobu posunu i čip reakce (nahrávka).
 * - **Celá položka se posouvá** ([NeighbourFollow.itemShift]) při příchodu — narůstání z nuly
 *   ([NeighbourFollow.fromZero]; výška s [MESSAGE_SPACING], o tolik se posunou sousedé) — a při
 *   narůstání mimo bublinu (dodatečná tlačítka bota). Spodek se ořízne jen nad jinou položkou;
 *   nejnovější (index 0) vyjede zpod vstupního pole.
 *
 * **Sleduje se jen narůstání ze změny ZPRÁVY** ([message] jiná než při minulém složení, ve
 * stejném snímku — [NeighbourFollow.composed]): náhled nebo obsah od serveru, úprava. Narůstání z místního stavu obrazovky ne — „Číst dál" po
 * rozbalení samo dorolluje k místu ořezu (`LongText`, `bringIntoViewRequester`) a odsunutý
 * obsah se s tím rolováním sčítal: text nejdřív ujel dolů na začátek zprávy a pak se vracel
 * (nahrávka emulátoru). Widget od bota drží svůj horní okraj sám (`keepWidgetTop`).
 * Narůstání při jiné šířce (otočení, rozložení Foldu) se nesleduje: tam se mění všechno naráz.
 */
@Composable
private fun Modifier.followNeighbours(key: Any, message: ChatMessage, follow: NeighbourFollow): Modifier {
    SideEffect { follow.composed(message) }
    val spacing = with(LocalDensity.current) { MESSAGE_SPACING.roundToPx() }
    val list = LocalConversationList.current
    return onSizeChanged { follow.measured(it, spacing) }
        .onPlaced { follow.placed() }
        .drawWithContent {
            val shift = follow.itemShift
            if (shift <= 0f) {
                drawContent()
            } else {
                // Spodek se ořízne jen nad jinou položkou, ať obsah nepřejede přes ni; pod
                // nejnovější nic není a obsah vyjede zpod vstupního pole. Stav seznamu se čte
                // jen po dobu posunu.
                val bottom = if (list?.isNewest(key) == true) size.height + shift else size.height
                // Do stran se neořezává: čas odkrytý tahem leží vedle zprávy.
                clipRect(left = -size.width, top = shift, right = size.width * 2, bottom = bottom) {
                    translate(top = shift) { this@drawWithContent.drawContent() }
                }
            }
        }
}

/**
 * Posun obsahu bubliny uvnitř jejího ořezu při narůstání bubliny ([NeighbourFollow.bubbleShift]):
 * horní hrana bubliny jede se sousedem nad ní, spodní (zaoblená, ořez tvarem bubliny) i čip reakce
 * přes ni zůstávají na místě. Volá `MessageBox` v kreslení svého ořezaného obsahu.
 */
internal fun DrawScope.drawFollowingNeighbours(follow: NeighbourFollow?, draw: DrawScope.() -> Unit) {
    val shift = follow?.bubbleShift ?: 0f
    if (shift <= 0f) draw() else translate(top = shift) { draw() }
}

/**
 * Kolik pixelů ještě zbývá dojet: celé položce ([itemShift] — příchod a narůstání mimo bublinu,
 * třeba dodatečná tlačítka bota) a obsahu bubliny uvnitř jejího ořezu ([bubbleShift]). Píše
 * [placed] ve snímku, kdy zpráva narostla, z přírůstků zaznamenaných při měření ([bubbleMeasured],
 * [measured]).
 */
@Stable
internal class NeighbourFollow(private val scope: CoroutineScope) {
    /** Je to příchod — narůstání z nuly? Nastaví `arrival` při prvním složení. */
    var fromZero = false
    var itemShift by mutableFloatStateOf(0f)
        private set
    var bubbleShift by mutableFloatStateOf(0f)
        private set
    private var width = -1
    private var height = -1
    private var bubbleWidth = -1
    private var bubbleHeight = -1
    private var bubbleGrown = 0
    private var itemGrown = 0
    private var message: ChatMessage? = null
    private var itemJob: Job? = null
    private var bubbleJob: Job? = null

    /** Změnila se zpráva v právě skládaném snímku? Platí do dalšího snímku, pak se smaže. */
    private var dataChanged = false
    private var dataJob: Job? = null

    /** Po složení položky (`SideEffect`, ještě před rozvržením téhož snímku). */
    fun composed(current: ChatMessage) {
        val previous = message
        message = current
        if (previous == null || previous == current) return
        dataChanged = true
        dataJob?.cancel()
        dataJob = scope.launch {
            withFrameNanos { }
            dataChanged = false
        }
    }

    /** Bublina se změřila: přírůstek se jen zaznamená, rozdělí se v [placed]. */
    fun bubbleMeasured(size: IntSize) {
        // Šířka bubliny roste s obsahem (delší upravený text), takže se tu nehlídá; změnu okna
        // odfiltruje [dataChanged] — okno zprávu nemění.
        if (bubbleWidth >= 0 && dataChanged) bubbleGrown += size.height - bubbleHeight
        bubbleWidth = size.width
        bubbleHeight = size.height
    }

    /** Položka se změřila: přírůstek se jen zaznamená, rozdělí se v [placed]. */
    fun measured(size: IntSize, spacing: Int) {
        itemGrown += when {
            width < 0 -> if (fromZero) size.height + spacing else 0
            size.width == width && dataChanged -> size.height - height
            else -> 0
        }
        width = size.width
        height = size.height
    }

    /**
     * Po rozvržení snímku (`onPlaced` položky, ještě před kreslením): kolik z přírůstku položky
     * vzala bublina, to dojede uvnitř jejího ořezu, zbytek celá položka. Až tady, ne při měření:
     * pořadí `onSizeChanged` bubliny a položky v seznamu (lookahead sdílených prvků) zaručené není
     * — s posunem rozděleným při měření položky jela celá položka a čip reakce zase zmizel.
     */
    fun placed() {
        val bubble = bubbleGrown.coerceAtLeast(0)
        val outside = (itemGrown - bubble).coerceAtLeast(0)
        bubbleGrown = 0
        itemGrown = 0
        // Jako `animateItem` u sousedů: k rozjeté animaci se přírůstek přičte a jede se znovu
        // k nule. Přičítá se hned (ve stejném snímku, kdy sousedé dostanou nový posun), animace
        // naváže od dalšího.
        if (bubble > 0) {
            bubbleShift += bubble
            bubbleJob?.cancel()
            bubbleJob = scope.launch { animate(bubbleShift, 0f, animationSpec = NeighbourPlacement) { value, _ -> bubbleShift = value } }
        }
        if (outside > 0) {
            itemShift += outside
            itemJob?.cancel()
            itemJob = scope.launch { animate(itemShift, 0f, animationSpec = NeighbourPlacement) { value, _ -> itemShift = value } }
        }
    }
}

/**
 * Výchozí `placementSpec` `animateItem` (stiffness MediumLow, bez přeskoku) — po něm se
 * posouvají sousedé. NENÍ z `MotionScheme`: musí ho přesně kopírovat. Práh v pixelech.
 */
private val NeighbourPlacement = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f)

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

/** Je položka [key] v obráceném seznamu ta úplně dole (index 0), pod kterou už nic není? */
private fun LazyListState.isNewest(key: Any): Boolean =
    layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }?.key == key
