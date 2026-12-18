package eu.tintera.plume.core.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import eu.tintera.plume.core.accounts.LocalAccount
import kotlin.math.roundToInt

/*
 * Let poslední zprávy chatu při otevření ze seznamu: z náhledu v řádku vyroste její bublina
 * v konverzaci a při návratu se do něj zase smrští — container transform uvnitř container
 * transformu obrazovky chatu (`ChatContainerTransform`).
 *
 * **Text bubliny přistává NA textu náhledu**, ne v levém horním rohu jeho hranic. Náhled je
 * holý řádek menším písmem, bublina má odsazení (a nad textem třeba jméno, citaci nebo fotku):
 * bez toho text při návratu dosedl o odsazení vedle a ve větším písmu a pak, když konverzace
 * zmizela, „doskočil“ na místo náhledu. Obsah bubliny se proto za letu posouvá a zmenšuje tak,
 * aby na konci ležel začátek jejího textu přesně na začátku textu náhledu v jeho velikosti
 * ([chatLastMessageText]); náhled k tomu za jménem odesílatele vyznačuje, kde text začíná
 * ([chatLastMessageSource]). Na místě se pak jen prolnou.
 */

/**
 * Písmo náhledu poslední zprávy v řádku seznamu chatů. Na jeho velikost se za letu zmenšuje
 * text bubliny ([chatLastMessageText]), proto ho náhled nebere jinde.
 */
@Composable
fun chatPreviewTextStyle(): TextStyle = MaterialTheme.typography.bodyMedium

/**
 * Průhlednost plochy bubliny [newestInChat] za letu ze seznamu, čtená při kreslení; `null` =
 * bublina nikam neletí a plochu kreslí celou. Náhled v řádku žádnou plochu nemá — kdyby letěla
 * celá, vynořil by se z holého textu barevný obdélník a zpátky by do řádku vletěl a zmizel.
 */
@Composable
fun chatLastMessageSurfaceAlpha(newestInChat: Long?): (() -> Float)? {
    if (newestInChat == null) return null
    val flight = LocalChatContainerFlight.current ?: return null
    return remember(flight) { { flight.lastMessageSurfaceAlpha() } }
}

/**
 * Klíč páru náhled poslední zprávy v řádku ↔ její bublina v konverzaci. Nese id zprávy: kdyby
 * mezitím přišla nová, bublina staré zprávy se s náhledem nové nespáruje.
 */
@Composable
private fun chatLastMessageKey(chatId: Long, messageId: Long): String =
    "chat-last-message-${LocalAccount.current.slot.id}-$chatId-$messageId"

/**
 * Náhled poslední zprávy v řádku seznamu: odtud vyrůstá její bublina v konverzaci
 * ([chatLastMessageTarget]), jako avatar a název letí do hlavičky. Patří na prázdnou plochu
 * přes celý náhled; [textStart] je, kde v ní začíná text zprávy (za „Jana: “ a obrázkem), px
 * od levého okraje. Tam bublina přistane svým textem.
 *
 * Kreslí se NA MÍSTĚ, ne v překryvu (`renderInOverlayDuringTransition = false`), a nic nekreslí:
 * jen udává, odkud bublina letí. Text náhledu je součástí obsahu řádku, takže s ním na začátku
 * letu zmizí a při návratu se pod konverzací zase objeví ([rememberChatContainerSource]).
 */
@Composable
fun Modifier.chatLastMessageSource(chatId: Long, messageId: Long?, textStart: () -> Float): Modifier {
    if (messageId == null) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    if (LocalPanesSideBySide.current) return this
    val scope = LocalNavAnimatedContentScope.current
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatLastMessageKey(chatId, messageId))) }
    return with(shared) {
        this@chatLastMessageSource
            .layout { measurable, constraints ->
                // Čte se při měření: posun po rozvržení textu nic nerekomponuje.
                val inset = textStart().roundToInt().coerceIn(0, constraints.maxWidth)
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = (constraints.minWidth - inset).coerceAtLeast(0),
                        maxWidth = constraints.maxWidth - inset,
                    ),
                )
                layout(placeable.width + inset, placeable.height) { placeable.place(inset, 0) }
            }
            .sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = scope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = { _, _ -> flightSpec },
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                renderInOverlayDuringTransition = false,
            )
            .skipToLookaheadSize()
    }
}

/**
 * Bublina poslední zprávy chatu, která za letu ze seznamu vyrůstá z náhledu v řádku
 * ([chatLastMessageSource]) — container transform uvnitř container transformu, stejně jako let
 * odeslané zprávy z pole (`sendFlightTarget`).
 *
 * **Letí v překryvu** nad konverzací, jako avatar a název: na místě by se kreslila POD hlavičkou
 * konverzace, která na začátku letu leží přes řádek. Rozvrhne se jednou ve finální podobě
 * (`skipToLookaheadSize`) a odkrývá ji ořez tvarem [shape] v animovaných hranicích — a jen
 * v kontejneru pod jeho hlavičkou ([LastMessageClip]). Průhlednost si řídí sama, vrstva
 * kontejneru do překryvu nedosáhne: objeví se hned na startu místo mizejícího náhledu a zpátky
 * zmizí s konverzací, kdy už leží na náhledu. Plochu bubliny dobarvuje průběh otevření
 * ([chatLastMessageSurfaceAlpha]), obsah se posouvá a zmenšuje na text náhledu
 * ([chatLastMessageText]).
 */
@Composable
fun Modifier.chatLastMessageTarget(messageId: Long, shape: Shape): Modifier {
    val flight = LocalChatContainerFlight.current ?: return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val scope = LocalNavAnimatedContentScope.current
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatLastMessageKey(flight.chatId, messageId))) }
    SideEffect { flight.lastMessage = state }
    val clip = remember(flight, shape) { LastMessageClip(shape, flight) }
    // Obsah bubliny uvnitř posunu: poloha textu v něm je čisté rozvržení, posun ji nemění.
    val body = remember(flight) { arrayOfNulls<LayoutCoordinates>(1) }
    return with(shared) {
        this@chatLastMessageTarget
            .sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = scope,
                // Hned od startu, ne až s konverzací: náhled v řádku mizí v prvních 60 ms a bublina
                // ho vystřídá na témže místě. S objevením až s konverzací byla průhledná skoro
                // celou cestu a let nebyl vidět (série snímků na emulátoru). Zpátky mizí s konverzací:
                // pružina letu dosedne dřív (~200 ms), bublina pak leží textem na náhledu a ten se
                // pod mizející konverzací ukáže na témže místě.
                enter = fadeIn(tween(CONTENT_FADE_MS, easing = LinearEasing)),
                exit = fadeOut(tween(CONTENT_FADE_MS, delayMillis = EXIT_FADE_DELAY_MS, easing = LinearEasing)),
                boundsTransform = { _, _ -> flightSpec },
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                clipInOverlayDuringTransition = clip,
                zIndexInOverlay = LAST_MESSAGE_Z,
            )
            .skipToLookaheadSize()
            .graphicsLayer {
                // Čte se až ve vrstvě: průběh se mění každý snímek a nic se kvůli tomu nerekomponuje.
                if (!isTransitionActive || !state.isMatchFound) return@graphicsLayer
                val text = flight.lastMessageText?.takeIf { it.messageId == messageId } ?: return@graphicsLayer
                val at = text.coordinates?.takeIf { it.isAttached } ?: return@graphicsLayer
                val inside = body[0]?.takeIf { it.isAttached } ?: return@graphicsLayer
                val offset = inside.localPositionOf(at, Offset.Zero)
                val rest = 1f - flight.openProgress()
                val scale = lerp(1f, text.scale, rest)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = -offset.x * scale * rest
                translationY = -offset.y * scale * rest
            }
            .onPlaced { body[0] = it }
    }
}

/** Text v bublině poslední zprávy [messageId] ([chatLastMessageText]). */
internal class LastMessageText(val messageId: Long) {
    var coordinates: LayoutCoordinates? = null

    /** Písmo náhledu proti písmu bubliny: tolik se obsah bubliny u náhledu zmenší. */
    var scale = 1f
}

/**
 * Text bubliny poslední zprávy [newestInChat] písmem [style]: na něm přistává text náhledu
 * v řádku, když se chat otevírá ze seznamu nebo se do něj vrací ([chatLastMessageTarget]).
 * Bez něj (fotka bez popisku, hudba) letí bublina rohem na začátek textu náhledu.
 */
@Composable
fun Modifier.chatLastMessageText(newestInChat: Long?, style: TextStyle): Modifier {
    if (newestInChat == null) return this
    val flight = LocalChatContainerFlight.current ?: return this
    val text = remember(flight, newestInChat) { LastMessageText(newestInChat) }
    val preview = chatPreviewTextStyle().fontSize
    val own = style.fontSize
    text.scale = if (preview.isSp && own.isSp && own.value > 0f) preview.value / own.value else 1f
    DisposableEffect(flight, text) {
        flight.lastMessageText = text
        onDispose { if (flight.lastMessageText === text) flight.lastMessageText = null }
    }
    return onPlaced { text.coordinates = it }
}

/**
 * Ořez bubliny poslední zprávy v překryvu ([chatLastMessageTarget]): její tvar v animovaných
 * hranicích, ale jen tam, kde je kontejner, pod jeho hlavičkou a mimo plovoucí plochy nad
 * konverzací ([chatContainerObstacle]).
 *
 * Vysoká bublina (fotka) v konverzaci zajíždí pod hlavičku. Bez toho přes ni za letu přeletěla
 * celá, hlavičku zakryla, a na konci letu se pod ni propadla. Hlavička se s kontejnerem škáluje
 * na jeho šířku a leží u jeho horní hrany (`ScaleToBounds` v `chatContainerModifier`), takže
 * její spodek za letu je horní hrana kontejneru plus její výška v tomtéž měřítku.
 *
 * **Hlavička a plochy ořezávají jen v míře otevření.** U řádku je kontejner nízký a hlavička
 * v něm zabírá víc než jeho výšku — náhled, na který bublina přistává, leží v ní. Celý ořez
 * hlavičkou schoval bublinu dřív, než dosedla, a text se pak ukázal až s řádkem pod mizející
 * konverzací. S průběhem otevření hrana hlavičky sjíždí k hornímu okraji kontejneru, plochy se
 * stahují ke své horní hraně a u řádku bublinu neořezává nic než ona sama.
 *
 * **Rohy bubliny se u řádku srovnají**: hranice náhledu jsou jeden řádek textu a tvar bubliny
 * by jeho začátek a konec zakulatil. Tvar se proto kreslí na hranicích zvětšených o
 * [CORNER_RELAX] krát zbývající cesta a ořízne se hranicemi.
 */
private class LastMessageClip(private val shape: Shape, private val flight: ChatContainerFlight) : SharedTransitionScope.OverlayClip {
    // Tytéž objekty pro každý snímek, jak doporučuje dokumentace.
    private val bubble = Path()
    private val area = Path()
    private val clip = Path()
    private val hole = Path()
    private val cut = Path()
    private val placement = Matrix()

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val open = flight.openProgress()
        val outline = bounds.inflate(with(density) { CORNER_RELAX.toPx() } * (1f - open))
        bubble.reset()
        bubble.addOutline(shape.createOutline(outline.size, layoutDirection, density))
        bubble.translate(outline.topLeft)
        // Kontejner se v překryvu kreslí dřív (nižší `zIndexInOverlay`), jeho ořez je z tohoto snímku.
        val container = flight.container?.clipPathInOverlay?.getBounds() ?: bounds
        val content = flight.content?.takeIf { it.isAttached }
        val fullWidth = content?.size?.width ?: 0
        val scale = if (fullWidth > 0) container.width / fullWidth else 1f
        val top = (container.top + flight.headerBottom() * scale * open).coerceAtMost(container.bottom)
        val visible = bounds.intersect(Rect(container.left, top, container.right, container.bottom))
        clip.reset()
        if (visible.width <= 0f || visible.height <= 0f) return clip
        area.reset()
        area.addRect(visible)
        clip.op(bubble, area, PathOperation.Intersect)
        if (content == null) return clip
        var result = clip
        for (obstacle in flight.obstacles) {
            val coordinates = obstacle.coordinates?.takeIf { it.isAttached } ?: continue
            val local = content.localBoundingBoxOf(coordinates, clipBounds = false)
            if (local.isEmpty) continue
            // Tvar v plné velikosti, posunutý a zmenšený jako obsah kontejneru (`ScaleToBounds`),
            // svisle stažený s otevřením.
            hole.reset()
            hole.addOutline(obstacle.shape.createOutline(local.size, layoutDirection, density))
            placement.reset()
            placement.translate(container.left + local.left * scale, container.top + local.top * scale)
            placement.scale(scale, scale * open)
            hole.transform(placement)
            val target = if (result === clip) cut else clip
            target.reset()
            target.op(result, hole, PathOperation.Difference)
            result = target
        }
        return result
    }
}

/**
 * O kolik se u řádku zvětší hranice, na kterých se kreslí tvar bubliny: aspoň 0,3 poloměru rohu
 * (18 dp), aby oblouk do hranic nezasáhl.
 */
private val CORNER_RELAX = 8.dp

/** Bublina poslední zprávy: nad konverzací, pod avatarem a názvem. */
private const val LAST_MESSAGE_Z = -0.5f
