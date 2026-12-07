package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import eu.tintera.plume.core.ui.LocalSharedTransitionScope
import eu.tintera.plume.core.ui.flightSpec
import eu.tintera.plume.core.ui.sharedKey
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.features.conversation.items.BUBBLE_CORNER
import eu.tintera.plume.ui.model.MessageKind
import eu.tintera.plume.ui.model.messageKind

/*
 * Let odeslané zprávy ze vstupního pole do konverzace jako container transform (Material motion),
 * stejně jako otevření chatu ze seznamu (`ChatContainerTransform`).
 *
 * Dřív letěla jen cílová bublina (`sharedElementWithCallerManagedVisibility`) a Compose ji
 * v každém snímku letu PŘEMĚŘIL do animovaných hranic (`SharedContentNode.approachMeasure`,
 * `Constraints.fixed`). Text se tak zalamoval znovu v každém snímku podle zrovna animované šířky
 * a výšku dostal vnucenou: když měla zpráva v poli jiný počet řádků než v bublině, konce řádků
 * po cestě přeskakovaly a čas s fajfkou skákal mezi řádky — let blikal.
 *
 * Teď letí obě strany naráz, každá ve SVÉM rozvržení, a obsah se prolne (fade through):
 * - **start u pole je kontejner**: plocha bubliny roste přeměřováním (je to jen tvar s barvou),
 *   jeho text drží svou velikost a hned na začátku zmizí;
 * - **cíl v seznamu se rozvrhne jednou, ve finální podobě** (`skipToLookaheadSize`), objeví se,
 *   až text startu zmizí, a co z něj zatím přečnívá, ořízne tvar bubliny;
 * - plocha startu zmizí až pod úplně viditelným cílem — u bubliny to není vidět (stejná barva)
 *   a mezi plochou a cílem neprosvitne konverzace;
 * - **u cíle bez bubliny** (velká emoji, animované emoji, `MessageFlight.targetBare`) se plocha
 *   naopak prolne s cílem a zmizí současně s jeho objevením. Pružina letu dosedne kolem 200 ms,
 *   dřív, než by plocha začala mizet, takže pod emoji dosedla barevná bublina a pak zmizela;
 * - **když už text vypadá jako velké emoji, plocha startu není vůbec** (`MessageFlight.sourcePlate`).
 *   Samotné prolnutí nestačilo: plocha se u pole ukázala naplno dřív, než se o cíli cokoli
 *   vědělo, a modré pozadí tak probliklo na začátku letu místo na konci;
 * - **u odpovědi kreslí plocha startu i pás citace** v barvě pásu cílové karty
 *   (`SendFlightPlate`): cíl se objevuje nad plochou, a kde má plocha jinou barvu než cíl,
 *   přebarví se za letu — pás citace probliknul modře.
 *
 * **Cíl se neškáluje** (`ScaleToBounds`, jako konverzace u otevření chatu): s ním byl na snímku
 * před dosednutím text o dva řádky níž a přečníval vpravo (nahrávka emulátoru). Přeměřovaný
 * kontejner s obsahem ve finální velikosti je totéž, co dělá řádek seznamu u otevření chatu.
 *
 * Veřejné API umí obě strany vykreslit naráz jen u `sharedBounds`, a ten chce
 * `AnimatedVisibilityScope`. Viditelnost tu ale řídí stav letu, ne `AnimatedVisibility`
 * (položka `LazyColumn` ani pole v něm nejsou), takže scope staví [FlightVisibilityScope] nad
 * vlastním `Transition` — `sharedBounds` ze scope čte jen `transition`.
 */

/** Start letu u pole: [container] patří na plochu bubliny, [content] na text v ní. */
@Stable
internal class SendFlightSource(val container: Modifier, val content: Modifier)

private val NoSendFlightSource = SendFlightSource(Modifier, Modifier)

/**
 * Startovní strana letu. Po odletu zůstane složená, dokud se let neuklidí
 * (`FLIGHT_DURATION_MS`), a `sharedBounds` mimo přechod kreslí na místě — proto plocha
 * na konci zprůhlední, jinak by se bublina po doletu znovu ukázala u pole.
 */
@Composable
internal fun rememberSendFlightSource(flight: MessageFlight): SendFlightSource {
    val shared = LocalSharedTransitionScope.current ?: return NoSendFlightSource
    val transition = updateTransition(
        targetState = if (flight.sourceVisible) EnterExitState.Visible else EnterExitState.PostExit,
        label = "send-flight-source",
    )
    val scope = remember(transition) { FlightVisibilityScope(transition) }
    val contentAlpha = transition.animateFloat(
        transitionSpec = { tween(SOURCE_CONTENT_FADE_MS, easing = LinearEasing) },
        label = "send-flight-source-content",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val containerAlpha = transition.animateFloat(
        transitionSpec = {
            when {
                targetState == EnterExitState.Visible -> snap()
                // Cíl bez bubliny (velká emoji, animované emoji): plocha se s ním prolne, mizí
                // zároveň s tím, jak se objevuje. Kdyby čekala až pod viditelným cílem, doletěla
                // by pružina do cíle dřív (~200 ms) a barevná plocha by pod emoji dosedla
                // a teprve pak zmizela.
                flight.targetBare -> tween(TARGET_FADE_MS, delayMillis = SOURCE_CONTENT_FADE_MS, easing = LinearEasing)
                else -> tween(CONTAINER_FADE_MS, delayMillis = CONTAINER_FADE_DELAY_MS, easing = LinearEasing)
            }
        },
        label = "send-flight-source-container",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val state = with(shared) { rememberSharedContentState(key = sharedKey(flight.sharedKey)) }
    return with(shared) {
        SendFlightSource(
            container = Modifier
                .sharedBounds(
                    sharedContentState = state,
                    animatedVisibilityScope = scope,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    boundsTransform = { _, _ -> flightSpec },
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                    // Ořez tvarem bubliny tu NENÍ, i když by se hodil: s ním (vlastním i
                    // `OverlayClip(shape)` z Compose) se start během letu kreslil POD kartou
                    // vstupního pole a cíl se prolínal do prázdna (nahrávka emulátoru, Compose
                    // 1.13.0-rc01). Proč, ověřené není; tvar bubliny si start kreslí sám (`Surface`).
                    zIndexInOverlay = SOURCE_Z,
                )
                // Čte se až ve vrstvě: průběh se mění každý snímek a nic se kvůli tomu nerekomponuje.
                .graphicsLayer { alpha = containerAlpha.value },
            content = Modifier.skipToLookaheadSize().graphicsLayer { alpha = contentAlpha.value },
        )
    }
}

/**
 * Cílová strana letu: celá zpráva v seznamu. Skládá se, až let odstartoval
 * (`MessageFlight.targetVisible`), a hned se rozjede z `PreEnter` do `Visible`.
 */
@Composable
internal fun Modifier.sendFlightTarget(flight: MessageFlight): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibleState = remember {
        MutableTransitionState(EnterExitState.PreEnter).apply { targetState = EnterExitState.Visible }
    }
    val transition = rememberTransition(visibleState, label = "send-flight-target")
    val scope = remember(transition) { FlightVisibilityScope(transition) }
    val alpha = transition.animateFloat(
        transitionSpec = {
            tween(TARGET_FADE_MS, delayMillis = SOURCE_CONTENT_FADE_MS, easing = LinearEasing)
        },
        label = "send-flight-target-alpha",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val state = with(shared) { rememberSharedContentState(key = sharedKey(flight.sharedKey)) }
    val clip = remember(shared) { shared.OverlayClip(BubbleFlightShape) }
    return with(shared) {
        this@sendFlightTarget
            .sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = scope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = { _, _ -> flightSpec },
                // Přeměřuje se jen plocha; obsah pod ní se rozvrhne jednou ve finální podobě
                // (`skipToLookaheadSize`) — přeměřování obsahu v každém snímku je právě to, co text
                // zalamovalo pořád znovu.
                resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                clipInOverlayDuringTransition = clip,
                zIndexInOverlay = TARGET_Z,
            )
            .skipToLookaheadSize()
            .graphicsLayer { this.alpha = alpha.value }
    }
}

/** `AnimatedVisibilityScope` nad vlastním přechodem; `sharedBounds` z něj čte jen [transition]. */
private class FlightVisibilityScope(
    override val transition: Transition<EnterExitState>,
) : AnimatedVisibilityScope

/**
 * Ořez cíle v překryvu tvarem bubliny v animovaných hranicích: obsah ve finální velikosti bývá
 * větší než plocha letu a bez ořezu by z ní během prolnutí přečníval.
 */
private val BubbleFlightShape = RoundedCornerShape(BUBBLE_CORNER)

/** Pořadí v překryvu: start pod cílem, takže se cíl objevuje PŘES plochu startu. */
private const val SOURCE_Z = 0f
private const val TARGET_Z = 0.5f

/** Text startu zmizí dřív, než se začne objevovat cíl — dvojí expozice textu nenastane. */
private const val SOURCE_CONTENT_FADE_MS = 75
private const val TARGET_FADE_MS = 150

/** Plocha startu mizí až pod úplně viditelným cílem. */
private const val CONTAINER_FADE_DELAY_MS = SOURCE_CONTENT_FADE_MS + TARGET_FADE_MS
private const val CONTAINER_FADE_MS = 75

/**
 * Text na cestě ze vstupního pole do bubliny.
 *
 * Existuje jen po dobu animace. [itemKey] je `null`, dokud TDLib nevrátí rozepsanou zprávu —
 * do té doby se text kreslí u vstupního pole, pak ho převezme bublina.
 *
 * Míří na **klíč položky**, ne na id zprávy. Potvrzení ze serveru často dorazí dřív, než let
 * doběhne, a zprávě změní id; klíč zůstává (viz [ConversationState.itemKeys]).
 *
 * [id] rozlišuje jednotlivé lety: bez něj by dvě rychle po sobě odeslané zprávy sdílely jeden
 * klíč a animace by se popraly.
 *
 * [launched]: startovní bublina u pole se už rozvrhla a let může začít. Do té doby je cíl
 * v seznamu skrytý a start zůstává vidět, i když [itemKey] už známe. TDLib totiž vrátí
 * rozepsanou zprávu během pár milisekund a navázání cíle se často vešlo do TÉHOŽ snímku jako
 * samo odeslání — start se pak nevykreslil ani jednou, sdílený prvek neměl odkud letět
 * a bublina se ukázala rovnou dole přes předchozí zprávu, na snímek zmizela a teprve pak
 * dosedla (viz „Let odeslané zprávy" v `docs/poznatky/konverzace-psani.md`).
 *
 * [targetBare]: cíl se kreslí bez bubliny (velká emoji, animované emoji). Plocha startu pak
 * nesmí doletět do cíle — mizí současně s tím, jak se cíl objevuje (`SendFlight.kt`).
 *
 * [sourcePlate]: kreslí start u pole plochu bubliny? Rozhoduje se při odeslání odhadem
 * z textu (`looksLikeLargeEmoji`), protože start se vykreslí dřív, než je [targetBare] známé —
 * s plochou u velkého emoji probliklo u pole modré pozadí, které emoji v konverzaci nemá.
 * Během letu se nemění: plocha, která by se objevila nebo zmizela skokem, by bliknula taky.
 *
 * [quote]: odpověď s citací. Cílová karta má nahoře tónovaný pás citace (`QuotedBubble`), takže
 * ho start u pole kreslí taky (`SendFlightPlate`) — s celou plochou v barvě bubliny se pás
 * za letu přebarvoval z modré a vypadalo to jako probliknutí.
 */
data class MessageFlight(
    val id: Long,
    val text: String,
    val itemKey: Long?,
    val launched: Boolean = false,
    val targetBare: Boolean = false,
    val sourcePlate: Boolean = true,
    val quote: FlightQuote? = null,
) {
    /** Kreslí se ještě start u pole? Do startu ano, i když cíl už známe. */
    val sourceVisible: Boolean get() = itemKey == null || !launched

    /** Smí se ukázat cíl v seznamu? Až když let opravdu odstartoval. */
    val targetVisible: Boolean get() = itemKey != null && launched

    /** Klíč sdíleného prvku. Musí být na obou stranách stejný, jinak se prvky nespárují. */
    val sharedKey: String get() = "message-flight-$id"
}

/**
 * Citace, se kterou zpráva odletěla — tytéž údaje, ze kterých kreslí citaci cílová karta
 * (`ReplyQuote` v bublině): citovaná zpráva, jméno chatu pro citaci bez jména odesílatele
 * a citovaný úryvek.
 */
data class FlightQuote(val message: ChatMessage, val partnerName: String?, val text: String?)

/**
 * Citace pro let odpovědi, kterou se právě chystá odeslat [ConversationState] — `null`, když
 * cílová karta citaci mít nebude. Pravidla jako u citace v seznamu (`ConversationItems`):
 * odpověď kořeni vlákna citaci nemá, jméno je název chatu.
 */
internal fun ConversationState.flightQuote(): FlightQuote? = replyingTo
    ?.takeIf { it.id != threadRootId }
    ?.let { FlightQuote(message = it, partnerName = info?.title, text = replyQuote?.text) }

/**
 * Naváže čekající let na právě příchozí zprávu, pokud je to ta odesílaná.
 *
 * Pozná se podle textu a stavu `Sending` — id zatím neznáme, `send` ho ještě nevrátil. Zpráva
 * odeslaná z jiného zařízení v tomhle stavu nepřijde, takže se nespáruje omylem.
 */
internal fun MessageFlight?.landingOn(message: ChatMessage, threadRootId: Long?): MessageFlight? = when {
    this == null || itemKey != null -> this
    message.isOutgoing && message.sendState == SendState.Sending && message.text == text ->
        landsOn(message, threadRootId)
    else -> this
}

/**
 * Naváže let na zprávu [message] a zapamatuje si, jestli bude mít bublinu. Rozhoduje [messageKind],
 * totéž, podle čeho se zpráva v seznamu kreslí: pár emoji nebo animované emoji jdou bez bubliny,
 * s citací naopak bublinu dostanou.
 */
internal fun MessageFlight.landsOn(message: ChatMessage, threadRootId: Long?): MessageFlight = copy(
    itemKey = message.id,
    targetBare = messageKind(message, threadRootId = threadRootId) != MessageKind.Bubble,
)

/** Doba, po kterou se drží klíč sdíleného prvku po přistání v bublině. */
internal const val FLIGHT_DURATION_MS = 450L

/**
 * Jak dlouho se čeká, než se startovní bublina letu u pole rozvrhne. Normálně je to jeden
 * snímek; kde se pole nekreslí, let se po téhle době zruší a zpráva se ukáže bez animace.
 */
internal const val FLIGHT_LAUNCH_TIMEOUT_MS = 250L
