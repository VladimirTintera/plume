package eu.tintera.plume.core.ui

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import eu.tintera.plume.core.accounts.LocalAccount

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/*
 * Otevření chatu ze seznamu jako container transform (Material motion): řádek se rozroste
 * v obrazovku chatu a zpět se do něj zase smrští. Dřív letěl jen avatar a název přes prolnutí
 * obou obrazovek — malá ikona a holý text bez ničeho kolem působily vytrženě. Teď letí UVNITŘ
 * plochy, která roste s nimi.
 *
 * Pár tvoří [rememberChatContainerSource] na řádku a [ChatContainer] kolem obrazovky chatu. Přechod
 * scén se pro tuhle dvojici vypíná (`NavTransitions`): seznam zůstává stát pod rostoucí plochou
 * a obrazovka chatu je celá v ní.
 */

/**
 * Klíč páru řádek seznamu ↔ obrazovka chatu, s účtem: ve společném seznamu víc účtů je tentýž
 * chat dvakrát (chat s týmž člověkem, společná skupina), jako u [chatAvatarKey].
 */
@Composable
fun chatContainerKey(chatId: Long): String = "chat-container-${LocalAccount.current.slot.id}-$chatId"

/**
 * Řádek seznamu chatů, ze kterého se chat otevírá: [container] patří na plochu řádku,
 * [content] na jeho obsah.
 */
@Stable
class ChatContainerSource internal constructor(val container: Modifier, val content: Modifier)

private val NoChatContainerSource = ChatContainerSource(Modifier, Modifier)

/**
 * **Plocha řádku roste PŘEMĚŘOVÁNÍM** (`RemeasureToBounds`), aby vyplnila celý kontejner.
 * Neprolíná se (`None`): leží POD obrazovkou chatu, která se na ní objeví, takže kontejner
 * není v žádné chvíli průhledný a seznam jím neprosvítá.
 *
 * **Obsah řádku drží svou velikost** (`skipToLookaheadSize`, jinak by se roztáhl do celé
 * obrazovky) **a na začátku letu rychle zmizí** — fade through jako v Material container
 * transform. Dokud zůstával, prosvítal náhled zprávy přes objevující se hlavičku konverzace.
 * Zpátky se objeví brzy, ještě pod konverzací, která ho kryje, dokud sama nezmizí.
 *
 * Mizení platí jen při spárovaném letu. Délky se drží v mezích přechodů scén
 * (`NavTransitions`): animace řádku je animací TÉHOŽ přechodu a delší by u návratu gestem
 * z jiné obrazovky (Nastavení) natáhla celý přechod a posunula tah.
 */
@Composable
fun rememberChatContainerSource(chatId: Long): ChatContainerSource {
    val shared = LocalSharedTransitionScope.current ?: return NoChatContainerSource
    if (LocalPanesSideBySide.current) return NoChatContainerSource
    val scope = LocalNavAnimatedContentScope.current
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatContainerKey(chatId))) }
    val contentAlpha = scope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(CONTENT_FADE_MS, delayMillis = SOURCE_FADE_IN_DELAY_MS, easing = LinearEasing)
            } else {
                tween(SOURCE_FADE_OUT_MS, easing = LinearEasing)
            }
        },
        label = "chat-row-content",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    return with(shared) {
        ChatContainerSource(
            container = Modifier.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = scope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = { _, _ -> flightSpec },
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                zIndexInOverlay = SOURCE_Z,
            ),
            content = Modifier.skipToLookaheadSize().graphicsLayer {
                // Čte se až ve vrstvě: průběh se mění každý snímek a řádek se kvůli tomu nerekomponuje.
                alpha = if (isTransitionActive && state.isMatchFound) contentAlpha.value else 1f
            },
        )
    }
}

/**
 * Obrazovka chatu, která vyrůstá z řádku seznamu ([rememberChatContainerSource]).
 *
 * [fromList] = obrazovka leží v zásobníku přímo na seznamu chatů. Jinak se kontejner nezakládá:
 * téma skupiny nad seznamem témat má tentýž chat a kontejnery by se spárovaly navzájem.
 *
 * **Obsah se ŠKÁLUJE na šířku kontejneru, nepřeměřuje** (`ScaleToBounds`, jako „fit width"
 * v Material container transform). Konverzace se tak rozloží jednou v plné velikosti; přeměřovat
 * ji v každém snímku letu by bylo drahé. Co z ní přečnívá dolů, ořízne [ContainerClip].
 */
@Composable
fun ChatContainer(chatId: Long, fromList: Boolean, content: @Composable () -> Unit) {
    val shared = LocalSharedTransitionScope.current
    val grows = shared != null && fromList && !LocalPanesSideBySide.current
    val flight = remember(chatId) { ChatContainerFlight(chatId) }
    // Před obsahem, ne v `SideEffect`: sklo v obsahu ho čte už při prvním složení.
    flight.transition = if (grows) LocalNavAnimatedContentScope.current.transition else null
    val modifier = if (shared == null || !grows) Modifier else chatContainerModifier(shared, flight)
    // Obsah VŽDY z tohoto jediného místa, mění se jen modifikátor. Otočení telefonu přepne
    // `LocalPanesSideBySide` (jeden panel ↔ seznam vedle konverzace) a obsah volaný v každé větvi
    // zvlášť by Compose zahodil a složil znovu — i s rozepsanou zprávou (`rememberSaveable`
    // uvnitř téže položky stav nevrátí). Viz „Obsah přesouvaný mezi scénami" v navigace.md.
    CompositionLocalProvider(LocalChatContainerFlight provides flight.takeIf { grows }) {
        // Za sdílenými hranicemi: souřadnice obsahu v plné velikosti, ne letící kontejner.
        Box(modifier.onPlaced { flight.content = it }) { content() }
    }
}

/**
 * Let obrazovky chatu z řádku seznamu, jak ho potřebuje bublina poslední zprávy, která letí
 * s ní ([chatLastMessageTarget]): průběh otevření, sdílené hranice kontejneru a kde v něm končí
 * hlavička. Pole, ne stavy: čtou se až při kreslení letu, kdy se stejně kreslí každý snímek.
 */
@Stable
class ChatContainerFlight internal constructor(val chatId: Long) {
    /** 0 = obrazovka je ještě řádkem, 1 = je celá; jen za letu ze seznamu. */
    internal var open: State<Float>? = null

    /** Sdílené hranice kontejneru: jejich ořez v překryvu říká, kde kontejner právě je. */
    internal var container: SharedTransitionScope.SharedContentState? = null

    /** Přechod obrazovky, se kterým kontejner roste ze řádku a zpátky se do něj smršťuje. */
    internal var transition: Transition<EnterExitState>? = null

    /** Bublina poslední zprávy, je-li v konverzaci vidět. */
    internal var lastMessage: SharedTransitionScope.SharedContentState? = null

    /** Obsah kontejneru v plné velikosti, a v něm hlavička obrazovky ([chatContainerHeader]). */
    internal var content: LayoutCoordinates? = null
    internal var header: LayoutCoordinates? = null

    /** Plovoucí plochy nad konverzací, pod které bublina zajíždí ([chatContainerObstacle]). */
    internal val obstacles = mutableListOf<FlightObstacle>()

    /**
     * Průhlednost plochy bubliny poslední zprávy ([chatLastMessageSurfaceAlpha]): v řádku nemá
     * náhled žádnou plochu, takže se bublina za letu dobarvuje s průběhem otevření.
     */
    internal fun lastMessageSurfaceAlpha(): Float {
        val progress = open ?: return 1f
        return if (lastMessage?.isMatchFound == true) progress.value.coerceIn(0f, 1f) else 1f
    }

    /** Spodní hrana hlavičky v obsahu kontejneru v plné velikosti, px; 0 = hlavička nehlášená. */
    internal fun headerBottom(): Float {
        val content = content?.takeIf { it.isAttached } ?: return 0f
        val header = header?.takeIf { it.isAttached } ?: return 0f
        return content.localBoundingBoxOf(header, clipBounds = false).bottom
    }
}

/**
 * Obrazovka chatu, která právě vyrůstá z řádku seznamu ([ChatContainer]); `null` jinde. Podle ní
 * bublina poslední zprávy ví, že má z řádku přiletět ([chatLastMessageTarget]) — téma nad
 * seznamem témat ani konverzace otevřená odjinud ji nemá.
 */
val LocalChatContainerFlight = compositionLocalOf<ChatContainerFlight?> { null }

/**
 * Hlavička obrazovky, která vyrůstá z řádku seznamu ([ChatContainer]). Bublina poslední zprávy
 * se za letu kreslí nad konverzací a přes hlavičku nesmí: v konverzaci pod ní zajíždí (vysoká
 * fotka), takže by přes ni přeletěla a na konci se pod ni propadla ([chatLastMessageTarget]).
 */
@Composable
fun Modifier.chatContainerHeader(): Modifier {
    val flight = LocalChatContainerFlight.current ?: return this
    return onPlaced { flight.header = it }
}

/**
 * Kolik smí sklo nad obsahem obrazovky, která roste z řádku seznamu ([ChatContainer]), propustit
 * z obsahu pod sebou: za letu 0, po dosednutí plynule 1; mimo let ze seznamu vždy 1. Při návratu
 * spadne na 0 hned: bublina v tu chvíli odlétá z místa do překryvu, pod sklem nic nezůstane.
 *
 * Bublina poslední zprávy letí v překryvu ([chatLastMessageTarget]), ne v seznamu, ze kterého
 * sklo bere obraz. Pod hlavičkou a pruhy tedy za letu nic není a vysoká fotka se pod sklem
 * objevila až s dosednutím bubliny na místo — skokem. Takhle je sklo za letu plné (jako bez
 * obsahu pod sebou) a obraz pod ním se po dosednutí rozsvítí.
 */
@Composable
fun chatContainerGlassReveal(): Float {
    val transition = LocalChatContainerFlight.current?.transition ?: return 1f
    val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
    val motion = MaterialTheme.motionScheme
    val reveal by animateFloatAsState(
        targetValue = if (settled) 1f else 0f,
        animationSpec = if (settled) motion.defaultEffectsSpec() else snap(),
        label = "glass-reveal",
    )
    return reveal
}

/** Plovoucí plocha nad konverzací (pruh, dock) v obsahu kontejneru ([chatContainerObstacle]). */
internal class FlightObstacle {
    var shape: Shape = RectangleShape
    var coordinates: LayoutCoordinates? = null
}

/**
 * Plovoucí plocha nad obsahem obrazovky, která vyrůstá z řádku seznamu ([ChatContainer]), ve
 * tvaru [shape]: pruh připnutých a další pruhy nad konverzací, dock polohy nebo přehrávače.
 * Bublina poslední zprávy pod ně v konverzaci zajíždí, takže za letu nad konverzací by je
 * překryla a na konci by plocha přes bublinu skočila; ořez letu je proto z bubliny vyřízne
 * ([LastMessageClip]), jako hlavičku ([chatContainerHeader]).
 */
@Composable
fun Modifier.chatContainerObstacle(shape: Shape): Modifier {
    val flight = LocalChatContainerFlight.current ?: return this
    val obstacle = remember(flight) { FlightObstacle() }
    obstacle.shape = shape
    DisposableEffect(flight, obstacle) {
        flight.obstacles += obstacle
        onDispose { flight.obstacles -= obstacle }
    }
    return onPlaced { obstacle.coordinates = it }
}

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
 * ([chatLastMessageTarget]), jako avatar a název letí do hlavičky.
 *
 * Kreslí se NA MÍSTĚ, ne v překryvu (`renderInOverlayDuringTransition = false`): je součástí
 * obsahu řádku, takže s ním na začátku letu zmizí a při návratu se pod konverzací zase objeví
 * ([rememberChatContainerSource]). Drží svou velikost (`skipToLookaheadSize`), jen udává, odkud
 * bublina letí.
 */
@Composable
fun Modifier.chatLastMessageSource(chatId: Long, messageId: Long?): Modifier {
    if (messageId == null) return this
    val shared = LocalSharedTransitionScope.current ?: return this
    if (LocalPanesSideBySide.current) return this
    val scope = LocalNavAnimatedContentScope.current
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatLastMessageKey(chatId, messageId))) }
    return with(shared) {
        this@chatLastMessageSource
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
 * zmizí až s konverzací, kdy už je skoro v řádku. Plochu bubliny dobarvuje průběh otevření
 * ([chatLastMessageSurfaceAlpha]).
 */
@Composable
fun Modifier.chatLastMessageTarget(messageId: Long, shape: Shape): Modifier {
    val flight = LocalChatContainerFlight.current ?: return this
    val shared = LocalSharedTransitionScope.current ?: return this
    val scope = LocalNavAnimatedContentScope.current
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatLastMessageKey(flight.chatId, messageId))) }
    SideEffect { flight.lastMessage = state }
    val clip = remember(flight, shape) { LastMessageClip(shape, flight) }
    return with(shared) {
        this@chatLastMessageTarget
            .sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = scope,
                // Hned od startu, ne až s konverzací: náhled v řádku mizí v prvních 60 ms a bublina
                // ho vystřídá na témže místě. S objevením až s konverzací byla průhledná skoro
                // celou cestu a let nebyl vidět (série snímků na emulátoru).
                enter = fadeIn(tween(CONTENT_FADE_MS, easing = LinearEasing)),
                exit = fadeOut(tween(CONTENT_FADE_MS, delayMillis = EXIT_FADE_DELAY_MS, easing = LinearEasing)),
                boundsTransform = { _, _ -> flightSpec },
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                clipInOverlayDuringTransition = clip,
                zIndexInOverlay = LAST_MESSAGE_Z,
            )
            .skipToLookaheadSize()
    }
}

/** Sdílená plocha kontejneru, která vyrůstá z řádku seznamu, s ořezem a průhledností letu. */
@Composable
private fun chatContainerModifier(shared: SharedTransitionScope, flight: ChatContainerFlight): Modifier {
    val scope = LocalNavAnimatedContentScope.current
    // 0 = obrazovka je ještě řádkem, 1 = je celá. Táž pružina jako let, aby rohy dosedly s ním.
    val open = scope.transition.animateFloat(
        transitionSpec = { clipSpec },
        label = "chat-container-open",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val clip = remember(open) { ContainerClip(open) }
    /*
     * Průhlednost obrazovky řídí ona sama, ne `enter`/`exit` sdílené plochy. Plocha bez páru
     * (řádek odscrollovaný, chat se mezitím přesunul, nebo chat v seznamu vůbec není) svoje
     * mizení nepoužila: konverzace při návratu stála a pak zmizela skokem. Bez páru proto mizí
     * a objevuje se jako fade through ostatních přechodů, s párem zpožděně podle letu.
     */
    val flightAlpha = scope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                // Objeví se brzy, ať je kontejner co nejdřív neprůhledný.
                tween(CONTENT_FADE_MS, delayMillis = ENTER_FADE_DELAY_MS, easing = LinearEasing)
            } else {
                // Zpět mizí až na konci, když už je zase skoro řádkem (zrcadlově k otevření).
                tween(CONTENT_FADE_MS, delayMillis = EXIT_FADE_DELAY_MS, easing = LinearEasing)
            }
        },
        label = "chat-container-alpha",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val plainAlpha = scope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(PLAIN_FADE_IN_MS, delayMillis = PLAIN_FADE_OUT_MS, easing = LinearEasing)
            } else {
                tween(PLAIN_FADE_OUT_MS, easing = LinearEasing)
            }
        },
        label = "chat-container-plain-alpha",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val transition = scope.transition
    val state = with(shared) { rememberSharedContentState(key = sharedKey(chatContainerKey(flight.chatId))) }
    SideEffect {
        flight.open = open
        flight.container = state
    }
    return with(shared) {
        Modifier.fillMaxSize().sharedBounds(
            sharedContentState = state,
            animatedVisibilityScope = scope,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = { _, _ -> flightSpec },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                contentScale = ContentScale.FillWidth,
                alignment = Alignment.TopCenter,
            ),
            clipInOverlayDuringTransition = clip,
            zIndexInOverlay = TARGET_Z,
        ).graphicsLayer {
            // Čte se až ve vrstvě, let nic nerekomponuje.
            alpha = when {
                transition.currentState == transition.targetState -> 1f
                state.isMatchFound -> flightAlpha.value
                else -> plainAlpha.value
            }
        }
    }
}

/**
 * Ořez kontejneru v překryvu: obdélník s rohy, které se s otevřením srovnají z [CONTAINER_CORNER]
 * na nulu. Škálovaný obsah je delší než kontejner, takže ořez je i to, co ho zkracuje.
 */
private class ContainerClip(private val open: State<Float>) : SharedTransitionScope.OverlayClip {
    // Tentýž objekt pro každý snímek, jak doporučuje dokumentace.
    private val path = Path()

    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val corner = with(density) { CONTAINER_CORNER.toPx() } * (1f - open.value.coerceIn(0f, 1f))
        path.reset()
        path.addRoundRect(RoundRect(bounds, CornerRadius(corner)))
        return path
    }
}

/**
 * Ořez bubliny poslední zprávy v překryvu ([chatLastMessageTarget]): její tvar v animovaných
 * hranicích, ale jen tam, kde je kontejner, pod jeho hlavičkou a mimo plovoucí plochy nad
 * konverzací ([chatContainerObstacle]).
 *
 * Vysoká bublina (fotka) v konverzaci zajíždí pod hlavičku. Bez toho přes ni za letu přeletěla
 * celá, hlavičku zakryla, a na konci letu se pod ni propadla. Hlavička se s kontejnerem škáluje
 * na jeho šířku a leží u jeho horní hrany (`ScaleToBounds` v [chatContainerModifier]), takže
 * její spodek za letu je horní hrana kontejneru plus její výška v tomtéž měřítku.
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
        bubble.reset()
        bubble.addOutline(shape.createOutline(bounds.size, layoutDirection, density))
        bubble.translate(bounds.topLeft)
        // Kontejner se v překryvu kreslí dřív (nižší `zIndexInOverlay`), jeho ořez je z tohoto snímku.
        val container = flight.container?.clipPathInOverlay?.getBounds() ?: return bubble
        val content = flight.content?.takeIf { it.isAttached }
        val fullWidth = content?.size?.width ?: 0
        val scale = if (fullWidth > 0) container.width / fullWidth else 1f
        val top = (container.top + flight.headerBottom() * scale).coerceAtMost(container.bottom)
        area.reset()
        area.addRect(Rect(container.left, top, container.right, container.bottom))
        clip.reset()
        clip.op(bubble, area, PathOperation.Intersect)
        if (content == null) return clip
        var result = clip
        for (obstacle in flight.obstacles) {
            val coordinates = obstacle.coordinates?.takeIf { it.isAttached } ?: continue
            val local = content.localBoundingBoxOf(coordinates, clipBounds = false)
            if (local.isEmpty) continue
            // Tvar v plné velikosti, posunutý a zmenšený jako obsah kontejneru (`ScaleToBounds`).
            hole.reset()
            hole.addOutline(obstacle.shape.createOutline(local.size, layoutDirection, density))
            placement.reset()
            placement.translate(container.left + local.left * scale, container.top + local.top * scale)
            placement.scale(scale, scale)
            hole.transform(placement)
            val target = if (result === clip) cut else clip
            target.reset()
            target.op(result, hole, PathOperation.Difference)
            result = target
        }
        return result
    }
}

/** Rohy kontejneru na začátku letu — rohy krajních řádků skupiny. */
private val CONTAINER_CORNER = GROUP_CORNER

/**
 * Pořadí v překryvu: řádek pod obrazovkou chatu, obojí pod avatarem a názvem (0) a tečkou
 * dostupnosti (1), které letí samy.
 */
private const val SOURCE_Z = -2f
private const val TARGET_Z = -1f

/** Bublina poslední zprávy: nad konverzací, pod avatarem a názvem. */
private const val LAST_MESSAGE_Z = -0.5f

private const val CONTENT_FADE_MS = 150
private const val EXIT_FADE_DELAY_MS = 200

/** Bez páru jako fade through ostatních přechodů (`NavTransitions`). */
private const val PLAIN_FADE_OUT_MS = 90
private const val PLAIN_FADE_IN_MS = 210

/** Obsah řádku zmizí rychleji, než se konverzace začne objevovat — dvojí expozice nenastane. */
private const val SOURCE_FADE_OUT_MS = 60
private const val SOURCE_FADE_IN_DELAY_MS = 90
private const val ENTER_FADE_DELAY_MS = SOURCE_FADE_OUT_MS
