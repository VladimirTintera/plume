package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.core.ai.ScamKind
import eu.tintera.plume.ui.model.label
import eu.tintera.plume.ui.model.Delivery
import eu.tintera.plume.features.conversation.ContextFinding
import eu.tintera.plume.resources.menu_reply
import eu.tintera.plume.core.ui.asTimeOfDay
import eu.tintera.plume.resources.conversation_react_with
import eu.tintera.plume.resources.conversation_react
import eu.tintera.plume.resources.conversation_message_options
import androidx.compose.foundation.LocalIndication
import eu.tintera.plume.core.ui.bubbleTextSelectable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import eu.tintera.plume.core.ui.SwipeDirection
import eu.tintera.plume.core.ui.SwipeThresholdBadge
import eu.tintera.plume.core.ui.detectHorizontalSwipe
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.core.ui.threshold
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.profile_open
import eu.tintera.plume.core.ui.chatAvatarKey
import eu.tintera.plume.core.ui.sharedNavElement
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import eu.tintera.plume.core.ui.contextClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.features.conversation.sendFlightTarget
import eu.tintera.plume.features.conversation.MessageFlight
import eu.tintera.plume.features.conversation.MessageMenu
import eu.tintera.plume.features.conversation.reportSelectionTarget
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_circle_filled_24dp
import eu.tintera.plume.resources.conversation_selection_deselect
import eu.tintera.plume.resources.conversation_selection_select
import eu.tintera.plume.resources.radio_button_unchecked_24dp
import eu.tintera.plume.core.telegram.PostStats
import eu.tintera.plume.resources.reply_24dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Co mají všechny zprávy společné a co proto nese RÁM, ne obsah: stranu, sousedy, tvář
 * odesílatele, reakce, doručení, zvýraznění, let a nabídku.
 *
 * Počítá to builder ([conversationItems]), takže se o tom rozhoduje jednou a testovaně.
 */
@Immutable
internal data class MessageFrameData(
    val key: Long,
    /** Co blok kreslí; u alba primární zpráva s časem a stavem celého alba (viz [MessageRow]). */
    val message: ChatMessage,
    /** Navazuje zpráva na STARŠÍHO souseda (tedy na zprávu nad ní)? */
    val continuesAbove: Boolean,
    /** Navazuje na zprávu NOVĚJŠÍ soused (zpráva pod ní)? */
    val continuesBelow: Boolean,
    val avatar: SenderAvatar,
    /** Skutečný stav doručení — ukazuje ho nabídka nad zprávou. `null` u příchozí zprávy. */
    val delivery: Delivery?,
    /** Co ukazuje odznak pod zprávou; „přečteno" jen u vybraných zpráv (viz `rowPlacements`). */
    val badge: Delivery?,
    /** Krátce po skoku (citace, výsledek hledání) — zpráva, na kterou se skočilo. */
    val highlighted: Boolean,
    /** Ukázaný výsledek hledání v chatu — zvýrazněný, dokud se nepřejde jinam nebo hledání nezavře. */
    val searchFocused: Boolean = false,
    /** V kanálu detail reakcí není (`BROADCAST_FORBIDDEN`), čip se proto nedá ťuknout. */
    val reactionsOpenable: Boolean,
    /** Let ze vstupního pole, který přistává právě v téhle zprávě; jinak `null`. */
    val flight: MessageFlight?,
    /** Vyplněné jen u zprávy, nad kterou je nabídka otevřená. */
    val menu: MessageMenu?,
    /** Kandidáti do nabídky; co z nich server dovolí, se zjistí až při otevření. */
    val menuActions: List<MessageMenuAction>,
    /** Co udělá ťuknutí na zprávu samotnou (ne na odkaz, fotku…); `null` = nic. */
    val onTap: MessageAction?,
    /** Je blok vybraný? `null` = režim výběru neběží a rám ho vůbec nekreslí. */
    val selected: Boolean? = null,
    /** Počty pod příspěvkem kanálu (viz [PostStatsRow]); `null` = zpráva žádné nemá. */
    val postStats: PostStats? = null,
    /**
     * U nepřečtené reakce ukázat i KDO reagoval — jen ve skupině. V soukromém chatu je to vždycky
     * protějšek, takže jméno by jen opakovalo hlavičku; zvýrazněný čip stačí.
     */
    val namesReactors: Boolean = false,
) {
    /**
     * Zpráva je zvýrazněná: jednorázově po skoku ([highlighted]), nebo trvale jako ukázaný
     * výsledek hledání ([searchFocused]). Vypadá to stejně — liší se jen tím, jak dlouho to trvá.
     */
    val emphasized: Boolean get() = highlighted || searchFocused
}

/**
 * Blok se zprávou. Rám (tvář, tah na odpověď, zvýraznění, reakce, doručení, kotva nabídky) je
 * pro všechny společný a implementuje ho tohle rozhraní; blok dodá jen [Body].
 *
 * Jestli má zpráva bublinu, **není příznak rámu**: [Body] buď použije sdílený kus
 * [MessageBodyScope.Bubble], nebo kreslí rovnou na plochu konverzace.
 */
internal interface MessageItem : ConversationItem {
    val frame: MessageFrameData

    override val key: Any get() = frame.key

    override fun containsMessage(messageId: Long): Boolean = frame.message.id == messageId

    /**
     * Nejvyšší šířka zprávy jako podíl řádku. Protější strana zůstává volná, aby bylo na první
     * pohled poznat, kdo zprávu poslal — u holého snímku je ten pruh jediné vodítko, bublinu
     * ani její barvu nemá (viz [MESSAGE_MAX_WIDTH_FRACTION]).
     *
     * Blok to smí přebít, ale je to výjimka, kterou musí odůvodnit.
     */
    val maxWidthFraction: Float get() = MESSAGE_MAX_WIDTH_FRACTION

    @Composable
    fun MessageBodyScope.Body()

    @Composable
    override fun LazyItemScope.Content(scope: ConversationItemScope) {
        // Cíl letu se nezjevuje prolnutím: během letu se kreslí v překryvu sdílených prvků, kam
        // průhlednost položky nedosáhne, a po přistání by skočil z plné viditelnosti do
        // rozjetého prolnutí.
        val modifier = Modifier.animateItem(
            fadeInSpec = if (frame.flight != null) null else spring(stiffness = Spring.StiffnessMediumLow),
        ).arrival(frame, scope).gathered(frame.key, scope)
        val effect = frame.message.effect
        val effectPlayback = remember { EffectPlayback() }
        // Efekt hraje sám jen jednou: u zprávy, která přišla po otevření, nebo u nepřečtené.
        // Hranice nepřečtených dorazí až po prvních zprávách, proto se na ni čeká — a čte ji
        // efekt, ne kompozice: čtená tady invalidovala obal KAŽDÉ viditelné zprávy s každou
        // změnou stavu konverzace (viz `docs/poznatky/vykon.md`, „Výkon a paměť").
        LaunchedEffect(frame.key, effect?.id) {
            if (effect?.animationFileId == null) return@LaunchedEffect
            snapshotFlow { scope.motion.unreadBoundary() }
                .first { boundary -> scope.motion.claimEffect(frame.key, frame.message, boundary) }
            effectPlayback.play()
        }
        // Příchozí zpráva při odkrývání časů stojí, čas se vejde vedle ní (viz RevealAnchor).
        val anchor = remember(frame.message.isOutgoing) { if (frame.message.isOutgoing) null else RevealAnchor() }
        // Efekty, které zprávu přesahují, kreslí vrstva nad konverzací (`EffectLayer`), ne položka.
        RevealingTime(frame.message.timestamp, scope.motion.timeReveal, modifier, anchor = anchor) {
            MessageFrame(frame, scope, maxWidthFraction, effectPlayback, anchor) { Body() }
        }
    }
}

/**
 * Rám zprávy.
 *
 * Zprávy téhož odesílatele v řadě se **seskupují**: jméno se ukáže jen u první a nároží u sebe
 * navazujících bublin se zaoblí míň. Bez toho vypadá delší monolog jako dvacet nesouvisejících
 * kartiček.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MessageFrame(
    frame: MessageFrameData,
    scope: ConversationItemScope,
    maxWidthFraction: Float,
    effectPlayback: EffectPlayback,
    revealAnchor: RevealAnchor?,
    body: @Composable MessageBodyScope.() -> Unit,
) {
    val message = frame.message

    /*
     * Kde zpráva v okně je — pro nabídku, která z toho místa vyjede. Drží se souřadnice, ne stav:
     * čtou se jen při dlouhém stisku, a zápis stavu při každém layoutu by položku rekomponoval.
     */
    val boxCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Nejvyšší šířka, kterou zpráva v seznamu dostala — kopie v nabídce se složí se stejnou.
    val boxMaxWidth = remember { IntArray(1) { -1 } }
    val anchor = remember {
        MenuAnchor(
            bounds = { boxCoordinates[0]?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), it.size.toSize()) } },
            maxWidth = { boxMaxWidth[0].takeIf { it >= 0 } },
        )
    }
    // Dokud zprávu kreslí nabídka, drží se reakce z doby před jejím otevřením — nová reakce pak
    // naskočí, až se zpráva vrátí na místo, a je ji vidět.
    val reactions = heldReactions(frame.message.reactions, hold = scope.menuHost.isInMenu(frame.key))
    val bodyScope = rememberMessageBodyScope(frame, scope, anchor, hasReactions = reactions.isNotEmpty())

    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val drag = remember { Animatable(0f) }
    val threshold = with(density) { REPLY_THRESHOLD.toPx() }
    val maxDrag = with(density) { REPLY_MAX_DRAG.toPx() }
    // Spec se musí vzít v kompozici — konec gesta je obyčejná suspend funkce, ne composable.
    val returnSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    /** Tah je právě za prahem; hlídá, aby se haptika ozvala jednou za každé překročení. */
    var armed by remember { mutableStateOf(false) }
    // Šipka ukazuje, jestli by odpověď odešla PRÁVĚ TEĎ (vrácený prst ji vrátí do kolečka).
    // Přes `derivedStateOf`, aby se rámeček nerekomponoval každý snímek tahu.
    val replyArmed by remember(threshold) { derivedStateOf { drag.value >= threshold } }

    // Detektor gesta vzniká jednou za život položky, ale id zprávy se po potvrzení odeslání
    // mění (klíč položky ne) — odpověď musí mířit na aktuální id, ne na dočasné.
    val currentMessageId by rememberUpdatedState(message.id)

    /*
     * Zvýraznění po skoku: zpráva dvakrát krátce PULZNE měřítkem.
     *
     * Dřív to byl pruh přes celou šířku, který se rozsvítil a vyhasl. Pulz je výraznější, patří
     * jen té zprávě (u alba celé bublině) a nemění barvy — obarvit bublinu by u odchozí `primary`
     * nebylo vidět. Měřítko se čte až při kreslení, takže pulz nic nerekomponuje.
     */
    val pulse = remember { Animatable(1f) }
    val pulseSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(frame.highlighted) {
        if (!frame.highlighted) return@LaunchedEffect
        repeat(HIGHLIGHT_PULSES) {
            pulse.animateTo(HIGHLIGHT_SCALE, pulseSpec)
            pulse.animateTo(1f, pulseSpec)
        }
    }

    /*
     * Odesílaná zpráva je průhlednější a po potvrzení se „usadí". Odznak s hodinami je malý
     * a snadno se přehlédne; tohle je vidět hned. Klíč položky se potvrzením nemění, takže
     * přechod plynule dobíhá na téže bublině.
     *
     * **Ale až když odesílání trvá** ([SENDING_DIM_DELAY_SECONDS]), a nikdy během letu z pole.
     * Letící bublina se kreslí v překryvu nad aplikací, kam průhlednost z vrstvy položky
     * nedosáhne: doletěla plně sytá, po přistání skočila na 0,65 a s potvrzením od serveru
     * (běžně pár set ms po přistání) zase ztmavla — po dosednutí tak bublina dvakrát problikla.
     * Při běžném potvrzení se teď neztlumí vůbec; offline zpráva zesvětlá plynule po chvíli.
     * Zpráva, která se odesílá už déle (návrat do chatu bez sítě), je ztlumená hned.
     */
    val sending = frame.delivery == Delivery.Sending
    var sendingLong by remember {
        mutableStateOf(sending && Clock.System.now().epochSeconds - frame.message.timestamp >= SENDING_DIM_STALE_SECONDS)
    }
    LaunchedEffect(sending) {
        if (!sending) {
            sendingLong = false
        } else if (!sendingLong) {
            delay(SENDING_DIM_DELAY_SECONDS * 1000L)
            sendingLong = true
        }
    }
    val sendingAlpha by animateFloatAsState(
        targetValue = if (sendingLong && frame.flight == null) SENDING_ALPHA else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "sending-alpha",
    )

    /*
     * Vybraná zpráva má za sebou pruh PŘES CELOU ŠÍŘKU, ne obarvenou bublinu: odchozí bublina je
     * sytá `primary` a barvu by nenesla, a u zprávy bez bubliny (fotka, samolepka) by nebylo co
     * obarvit. `secondaryContainer` je tatáž role, jakou má vybraná položka v seznamu chatů —
     * výběr je v M3 selekční stav, ne zvýraznění obsahu. Průsvitný, aby text zůstal čitelný.
     *
     * Pruh zahrnuje i mezeru nad zprávou, takže z vybraných sousedů vznikne souvislý blok.
     */
    val selectionTint by animateColorAsState(
        targetValue = if (frame.selected == true) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = SELECTION_TINT_ALPHA)
        } else {
            Color.Transparent
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "selection-tint",
    )

    /*
     * Najetí myší na ŘÁDEK (ne jen na bublinu) ukáže u zprávy čas, Odpovědět a ⋮
     * ([MessageHoverActions]). Řádek jde přes celou šířku, takže pilulka na volné straně v něm
     * leží a přejetí kurzorem k ní ji neschová. Dotyk najetí nemá.
     */
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    // Řádek, ze kterého pilulka nesmí vyjet ([outsideBubble]); souřadnice, ne stav — čtou se až
    // při pokládání.
    val rowCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }

    Box(Modifier.fillMaxWidth().background(selectionTint)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .hoverable(hover)
                .onGloballyPositioned { rowCoordinates[0] = it }
                // Zprávy od jednoho odesílatele drží u sebe, nová skupina se oddělí. Tvar bublin
                // to už rozlišuje staženým nárožím, mezera tomu jen dává prostor.
                .padding(top = if (frame.continuesAbove) 0.dp else GROUP_SPACING)
                /*
                 * Tažení do strany = odpověď.
                 *
                 * Rozhoduje sdílený [detectHorizontalSwipe]: tah si vezme až po dvojnásobku touch
                 * slopu a jen když jde výrazně víc doprava než svisle. Dřív to byl
                 * `awaitHorizontalTouchSlopOrCancellation`, který se ptá JEN na vodorovnou složku
                 * a jen na jeden slop — a bublina je potomek seznamu, takže dotyk dostane dřív než
                 * on. Palec jde na začátku scrollu obloukem do strany, a místo scrollu se zakládala
                 * odpověď. Doleva se tah nebere a propadne odkrývání časů nad seznamem.
                 *
                 * Táhne se **doprava u obou stran konverzace**. Zrcadlit směr podle odesílatele by
                 * znamenalo, že uživatel musí před každým gestem přemýšlet, čí zpráva to je.
                 *
                 * V režimu výběru gesto NENÍ: překryv nad zprávou bere ťuknutí, ale tah by mu
                 * propadl a založil odpověď uprostřed vybírání.
                 */
                .then(if (frame.selected != null) Modifier else Modifier
                    .pointerInput(Unit) {
                        detectHorizontalSwipe(
                            direction = SwipeDirection.Right,
                            // Na desktopu patří tah myší výběru textu; odpověď nese pilulka po najetí.
                            mouse = !bubbleTextSelectable,
                            onDrag = { delta ->
                                coroutineScope.launch {
                                    // Za prahem klade tah odpor — jinak by šla bublina odtáhnout přes půl
                                    // obrazovky a nebylo by poznat, že se dál nic nestane.
                                    val resistance = if (drag.value < threshold) 1f else DRAG_RESISTANCE
                                    val next = (drag.value + delta * resistance).coerceIn(0f, maxDrag)
                                    drag.snapTo(next)

                                    // Vrácený prst práh zase odjistí: další překročení v témže tahu
                                    // se musí ozvat znovu, stejně jako se znovu vyplní šipka.
                                    val past = next >= threshold
                                    if (past && !armed) haptics.threshold()
                                    armed = past
                                }
                            },
                            onEnd = { released ->
                                coroutineScope.launch {
                                    // Odpověď odchází při PUŠTĚNÍ, ne při překročení prahu. Kdo si to
                                    // rozmyslí, vrátí prst zpátky a nic se nestane. Zrušené gesto
                                    // (přerušení systémem) bublinu jen vrátí.
                                    if (released && armed && drag.value >= threshold) scope.onAction(currentMessageId, MessageAction.SwipeReply)
                                    armed = false
                                    drag.animateTo(0f, returnSpec)
                                }
                            },
                        )
                    }),
            horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start,
            // Tvář sedí u spodní hrany bubliny — u dlouhé zprávy by uprostřed nebylo poznat, ke které
            // části bloku patří.
            verticalAlignment = Alignment.Bottom,
        ) {
            if (frame.selected != null && message.isOutgoing) SelectionMark(frame.selected)

            // Mimo posouvaný `Box`: při tažení na odpověď jede bublina, tvář zůstává na místě.
            SenderAvatarSlot(frame, scope)

            Column(
                // Posun se čte až ve fázi layoutu (`offset { }`), ne v kompozici. Jinak by se celá
                // zpráva i s obsahem přeskládávala na každý snímek tahu.
                Modifier
                    // Před posunem tahu na odpověď: ukotvení měří, kde zpráva stojí v klidu.
                    .then(if (revealAnchor != null) Modifier.onPlaced { revealAnchor.content = it } else Modifier)
                    .offset { IntOffset(drag.value.roundToInt(), 0) },
                // Zpráva drží svou stranu, i když je něco pod ní širší než ona — „Neodesláno. Ťukni
                // a zkus to znovu." pod krátkou bublinou ji jinak odsunulo od pravého okraje.
                horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
            ) {
                /*
                 * Zpráva sama. Když je nad ní otevřená nabídka, SKRYJE se, ale drží místo — nabídka ji
                 * kreslí u sebe (viz `MessageMenuLayer`), vysune ji do pohledu a při zavření vrátí.
                 * Stejně to dělají Google Zprávy: místo zprávy zůstane prázdné.
                 *
                 * Odznak doručení do ní nepatří: stojí až za ní, ve sloupci.
                 */
                /*
                 * Varování před podvodem, kontrola faktů a tlačítka bota visí pod zprávou a jedou s ní i při tahu na odpověď.
                 * Do `MessageBox` nepatří: ten je ořezaný tvarem bubliny a kreslí ho i nabídka nad
                 * zprávou — a pod holou fotkou žádná bublina, do které by se daly vložit, není.
                 */
                val scam = scope.insights.scamWarning(message.id)
                // Akce u zprávy, před kterou se varuje, nejsou: QR platba k podvodu je přesně to, co
                // podvodník chce. V režimu výběru ťuknutí patří výběru.
                val context = if (scam == null && frame.selected == null) scope.insights.messageContext(message) else emptyList()
                WithBelowMessage(
                    hasBelow = message.keyboard != null || message.factCheck != null || scam != null ||
                        message.suggestedPost != null,
                    isOutgoing = message.isOutgoing,
                    maxWidthFraction = maxWidthFraction,
                    below = { BelowMessageCards(frame, scope, bodyScope, scam) },
                ) {
                    // Zpráva pro čtečku obrazovky jedním uzlem (`MessageA11y.kt`): kdo, kdy, stav, akce.
                    val optionsLabel = stringResource(Res.string.conversation_message_options)
                    val reactLabel = scope.chat.quickReactionEmoji()?.let { stringResource(Res.string.conversation_react_with, it) }
                        ?: stringResource(Res.string.conversation_react)
                    val a11y = MessageA11y(
                        sender = a11ySender(message, frame.continuesAbove),
                        state = listOfNotNull(message.timestamp.asTimeOfDay(), frame.delivery?.let { stringResource(it.label) })
                            .joinToString(", "),
                        replyLabel = stringResource(Res.string.menu_reply).takeIf { scope.chat.canReply() && frame.selected == null },
                        reactLabel = reactLabel.takeIf { frame.selected == null },
                        onReply = { scope.onAction(currentMessageId, MessageAction.SwipeReply) },
                        onReact = { bodyScope.act(MessageAction.QuickReact) },
                    )
                    MessageBox(
                        frame = frame,
                        bodyScope = bodyScope,
                        maxWidthFraction = maxWidthFraction,
                        reactions = reactions,
                        body = body,
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                boxMaxWidth[0] = constraints.maxWidth
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            }
                            .onGloballyPositioned { boxCoordinates[0] = it }
                            // Průhledná, ne vyřazená z layoutu: místo zůstane prázdné a kopie v nabídce se
                            // na něj po zavření vrátí. Čte se až při kreslení, takže nic nerekomponuje.
                            .graphicsLayer {
                                alpha = when {
                                    scope.menuHost.isInMenu(frame.key) -> 0f
                                    // Cíl letu čeká na start u pole (`MessageFlight.launched`): na místě
                                    // se ukázat nesmí, jinak by se bublina na snímek vykreslila dole
                                    // a teprve pak přiletěla.
                                    frame.flight?.targetVisible == false -> 0f
                                    else -> sendingAlpha
                                }
                                scaleX = pulse.value
                                scaleY = pulse.value
                                transformOrigin = TransformOrigin(if (message.isOutgoing) 1f else 0f, 0.5f)
                            },
                        // Cílová strana letu ze vstupního pole. Sdílí se CELÁ zpráva, ne jen text —
                        // kdyby se sdílel jen text, doletěl by sám a pozadí by pod ním na konci
                        // skokem naskočilo.
                        beforeClip = frame.flight?.takeIf { it.targetVisible }
                            ?.let { Modifier.sendFlightTarget(it) } ?: Modifier,
                        /*
                         * Ťuknutí na VLASTNÍ zprávu si vyžádá odznak přečtení, druhé ho schová.
                         *
                         * Je to ubezpečení na vyžádání: odznak se automaticky ukazuje jen u nejnovější
                         * zprávy, takže u starší se jinak nedá zjistit, jestli ji protějšek přečetl.
                         *
                         * Potomci s vlastním klikáním (odkaz v textu, citace, fotka, náhled odkazu,
                         * samolepka) si ťuknutí berou sami, takže u zprávy složené z fotky není kam
                         * ťuknout. Přidávat jim ho by znamenalo brát ťuknutí těm akcím — u fotky
                         * otevření prohlížeče —, a to je horší než chybějící zkratka.
                         */
                        /*
                         * Dvojité ťuknutí přepne rychlou reakci. Jen tam, kam se ťuknutí dostane — fotka
                         * nebo odkaz si ho vezmou samy, jako u odznaku přečtení výš. Cena: jednoduché
                         * ťuknutí na vlastní zprávu (odznak přečtení) čeká, jestli nepřijde druhé.
                         * Haptika tu není: jestli reakce v chatu vůbec jde, se ví až po dotazu,
                         * a potvrzení u ťuknutí, po kterém se nic nestane, by lhalo. Odezvu nese
                         * výbuch za přidanou reakcí.
                         */
                        /*
                         * Na desktopu ťuknutí na zprávu nic nedělá a stisk nemá vlnku: patří výběru textu
                         * myší (`bubbleTextSelectable`). Odznak přečtení by zprávu při každém kliknutí
                         * posunul a výběr pak ujel; stav doručení nese pilulka po najetí myší. Ani pravé
                         * tlačítko na bublině nabídku nad zprávou neotevírá — nad textem patří běžné
                         * textové nabídce (Kopírovat, Vybrat vše), do nabídky nad zprávou vede ⋮ v pilulce.
                         * Přílohy (fotka, soubor) mají pravé tlačítko vlastní a to zůstává.
                         */
                        afterClip = Modifier.contextClickable(
                            interactionSource = null,
                            indication = if (bubbleTextSelectable) null else LocalIndication.current,
                            rightClick = !bubbleTextSelectable,
                            // Čtečka obrazovky dlouhý stisk nabízí jako akci; bez popisku zněla „podržet".
                            onLongClickLabel = optionsLabel,
                            onLongClick = bodyScope::requestMenu,
                            onDoubleClick = if (scope.chat.doubleTapReaction()) {
                                { bodyScope.act(MessageAction.QuickReact) }
                            } else {
                                null
                            },
                            onClick = { if (!bubbleTextSelectable) frame.onTap?.let(bodyScope::act) },
                        ).semantics { messageA11y(a11y) },
                        onReactionClick = if (frame.reactionsOpenable) {
                            { bodyScope.act(MessageAction.ShowReactions) }
                        } else {
                            null
                        },
                    ) {
                        /*
                         * Šipka odpovědi. Sedí hned vedle zprávy a jede s ní, takže je jasné, čeho se gesto
                         * týká. Posazená `offset`em mimo `Box` do layoutu nezasahuje.
                         *
                         * Vlevo u OBOU stran konverzace: tam vzniká mezera, když se táhne doprava.
                         */
                        ReplyHint(
                            progress = { (drag.value / threshold).coerceIn(0f, 1f) },
                            armed = replyArmed,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = -REPLY_ICON_SLOT),
                        )

                        SideMarks(
                            frame = frame,
                            scope = scope,
                            bodyScope = bodyScope,
                            context = context,
                            effectPlayback = effectPlayback,
                            hovered = hovered,
                            row = { rowCoordinates[0] },
                            onReply = if (scope.chat.canReply()) {
                                { scope.onAction(currentMessageId, MessageAction.SwipeReply) }
                            } else {
                                null
                            },
                        )
                    }
                }

                MessageFooter(frame, bodyScope)
            }

            /*
             * Zaškrtnutí stojí na VOLNÉ straně zprávy — u odchozí vlevo, u příchozí vpravo. Volný
             * pruh tam je vždycky (zpráva zabere nejvýš [MESSAGE_MAX_WIDTH_FRACTION] řádku), takže
             * se kvůli němu nic neposouvá a oko ho najde tam, kde se stejně dívá.
             */
            if (frame.selected != null && !message.isOutgoing) SelectionMark(frame.selected)
        }

        /*
         * V režimu výběru bere ťuknutí i dlouhý stisk CELÝ řádek, přes překryv nad obsahem.
         * Bez něj by fotka otevřela prohlížeč, odkaz prohlížeč a citace skok — potomci
         * s vlastním klikáním si ťuknutí berou sami a k rámu ho nepustí.
         */
        if (frame.selected != null) {
            val label = stringResource(if (frame.selected) Res.string.conversation_selection_deselect else Res.string.conversation_selection_select)
            Box(
                Modifier
                    .matchParentSize()
                    // Podržení a tah patří výběru tahem v seznamu (`selectionDrag`), řádek mu
                    // jen hlásí, kde leží.
                    .reportSelectionTarget(currentMessageId)
                    .contextClickable(
                        onClickLabel = label,
                        // Přidání a odebrání z výběru se liší (na Androidu) — je to přepnutí
                        // stavu, ne potvrzení akce.
                        onClick = {
                            haptics.toggle(on = !frame.selected)
                            scope.onAction(currentMessageId, MessageAction.ToggleSelection)
                        },
                    ),
            )
        }
    }
}

/**
 * Kolečko výběru vedle zprávy. Vybrané je plné v akcentní barvě, nevybrané prázdné — samotné
 * podbarvení řádku by u jediné vybrané zprávy nedalo poznat, že jdou vybírat i další.
 */
/** Tvář odesílatele vedle bubliny ve skupině (viz [SenderAvatar]); ťuknutí otevře profil. */
@Composable
private fun SenderAvatarSlot(frame: MessageFrameData, scope: ConversationItemScope) {
    val message = frame.message
    when (frame.avatar) {
        SenderAvatar.None -> Unit
        SenderAvatar.Spacer -> Spacer(Modifier.width(SENDER_AVATAR_SLOT))
        SenderAvatar.Shown -> {
            // Profil jen u člověka: záporné id je chat (anonymní správce, kanál), ne uživatel.
            val userId = message.senderId.takeIf { it > 0 }
            val profileLabel = stringResource(Res.string.profile_open)
            Avatar(
                chatId = message.senderId,
                title = message.senderName.orEmpty(),
                avatarFileId = message.senderAvatarFileId,
                size = SENDER_AVATAR_SIZE,
                modifier = Modifier
                    .padding(end = SENDER_AVATAR_SLOT - SENDER_AVATAR_SIZE)
                    .then(
                        if (userId != null && scope.motion.isProfileFlight(message.id)) {
                            Modifier.sharedNavElement(chatAvatarKey(userId))
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .then(
                        if (userId != null) {
                            Modifier.clickable(onClickLabel = profileLabel) {
                                scope.onAction(message.id, MessageAction.OpenSenderProfile(userId))
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}

/**
 * Co visí pod zprávou: varování před podvodem, navrhovaný příspěvek, kontrola faktů a tlačítka
 * bota. Jede se zprávou i při tahu na odpověď; do `MessageBox` nepatří (je ořezaný tvarem
 * bubliny a kreslí ho i nabídka nad zprávou).
 */
@Composable
private fun BelowMessageCards(frame: MessageFrameData, scope: ConversationItemScope, bodyScope: MessageBodyScope, scam: ScamKind?) {
    val message = frame.message
    Column(verticalArrangement = Arrangement.spacedBy(FACT_CHECK_GAP)) {
        // Varování první: je nejdůležitější a tlačítka bota pod ním jsou to,
        // před čím varuje.
        scam?.let { kind ->
            ScamWarningCard(kind = kind, onDismiss = { scope.insights.dismissScamWarning(message.id) })
        }
        message.suggestedPost?.let { post ->
            SuggestedPostCard(
                post = post,
                onApprove = { bodyScope.act(MessageAction.ApproveSuggestedPost) },
                onDecline = { bodyScope.act(MessageAction.DeclineSuggestedPost) },
            )
        }
        message.factCheck?.let { check ->
            FactCheckCard(
                check = check,
                onLinkClick = { bodyScope.act(MessageAction.OpenLink(it)) },
                onLongClick = bodyScope::requestMenu,
            )
        }
        message.keyboard?.let { keyboard ->
            BotKeyboardView(
                keyboard = keyboard,
                pressing = scope.chat.pressingBotButton(message.id),
                onPress = { row, column -> bodyScope.act(MessageAction.PressBotButton(row, column)) },
            )
        }
    }
}

/**
 * Značky na volné straně zprávy, u spodku, od bubliny ven: efekt ([EffectMark]), akce z textu
 * ([MessageContextMark]) a pilulka po najetí myší ([MessageHoverActions]). Každá posune ty za
 * sebou — dřív si to každá počítala sama součtem velikostí těch před ní, takže nová značka
 * znamenala upravit všechny ostatní.
 */
@Composable
private fun BoxScope.SideMarks(
    frame: MessageFrameData,
    scope: ConversationItemScope,
    bodyScope: MessageBodyScope,
    context: List<ContextFinding>,
    effectPlayback: EffectPlayback,
    hovered: Boolean,
    row: () -> LayoutCoordinates?,
    onReply: (() -> Unit)?,
) {
    val message = frame.message
    val outgoing = message.isOutgoing
    val side = if (outgoing) Alignment.BottomStart else Alignment.BottomEnd
    val sign = if (outgoing) -1 else 1
    var reach = 0.dp

    message.effect?.let { effect ->
        reach += EFFECT_MARK_SIZE + EFFECT_MARK_GAP
        EffectMark(
            effect = effect,
            playback = effectPlayback,
            isOutgoing = outgoing,
            modifier = Modifier.align(side).offset(x = reach * sign),
        )
    }

    if (context.isNotEmpty()) {
        reach += CONTEXT_MARK_SIZE + EFFECT_MARK_GAP
        MessageContextMark(
            findings = context,
            onClick = { scope.insights.openMessageContext(message.id, context) },
            modifier = Modifier.align(side).offset(x = reach * sign),
        )
    }

    // Čas, Odpovědět a ⋮ po najetí myší, za ostatními značkami.
    MessageHoverActions(
        visible = hovered && frame.selected == null && !scope.menuHost.isInMenu(frame.key),
        timestamp = message.timestamp,
        delivery = frame.delivery,
        onReply = onReply,
        onOptions = bodyScope::requestMenu,
        modifier = Modifier
            .align(side)
            .outsideBubble(row = row, isOutgoing = outgoing, gap = EFFECT_MARK_GAP + reach),
    )
}

/** Pod zprávou: řádek pod příspěvkem kanálu (počty, komentáře, podpis), mizející zpráva, doručení. */
@Composable
private fun ColumnScope.MessageFooter(frame: MessageFrameData, bodyScope: MessageBodyScope) {
    val message = frame.message
    // Podpis autora nese řádek pod příspěvkem i tam, kde počty nejsou.
    (frame.postStats ?: SIGNATURE_ONLY.takeIf { message.authorSignature != null })?.let { stats ->
        PostFooter(
            stats = stats,
            signature = message.authorSignature,
            isOutgoing = message.isOutgoing,
            onOpenComments = { bodyScope.act(MessageAction.OpenComments) },
            modifier = Modifier.align(
                when {
                    // S čipem komentářů je řádek na straně zprávy — čip je to hlavní.
                    stats.comments != null -> if (message.isOutgoing) Alignment.End else Alignment.Start
                    // Samotné počty na protější straně než čipy reakcí, které visí přes
                    // nároží na straně odesílatele.
                    else -> if (message.isOutgoing) Alignment.Start else Alignment.End
                },
            ),
        )
    }

    message.ephemeral?.let { ephemeral ->
        EphemeralFooter(
            ephemeral = ephemeral,
            isOutgoing = message.isOutgoing,
            onShowOriginal = { bodyScope.act(MessageAction.ShowOriginalContent) },
            modifier = Modifier.align(if (message.isOutgoing) Alignment.End else Alignment.Start),
        )
    }

    DeliveryBadge(
        delivery = frame.badge,
        failure = message.sendFailure,
        onFailedClick = { bodyScope.act(MessageMenuAction.Resend) },
        modifier = Modifier
            .align(Alignment.End)
            // Odznak leží mimo vrstvu zprávy: dokud cíl letu čeká na start, skryje se
            // s ní, jinak by hodiny visely pod prázdným místem dřív, než bublina vyletí.
            // Skrývá se průhledností, ne vyřazením — místo v rozvržení zůstává, takže
            // se po přistání nic neposune.
            .graphicsLayer { alpha = if (frame.flight?.targetVisible == false) 0f else 1f },
    )
}

@Composable
private fun RowScope.SelectionMark(selected: Boolean) {
    Icon(
        painter = painterResource(
            if (selected) Res.drawable.check_circle_filled_24dp else Res.drawable.radio_button_unchecked_24dp,
        ),
        contentDescription = null,
        tint = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .align(Alignment.CenterVertically)
            .padding(horizontal = SELECTION_MARK_PADDING)
            .size(SELECTION_MARK_SIZE),
    )
}

/**
 * Šipka, která se odkrývá při tažení zprávy.
 *
 * [progress] je **funkce, ne hodnota**. Čte se až ve vykreslovací fázi (`graphicsLayer`), takže
 * se při tahu nic nerekomponuje — jinak by každý snímek gesta znamenal přeskládání bubliny.
 * Za prahem ([armed]) se kolečko vyplní a morfne do sušenky ([SwipeThresholdBadge]).
 */
@Composable
private fun ReplyHint(progress: () -> Float, armed: Boolean, modifier: Modifier = Modifier) {
    SwipeThresholdBadge(
        armed = armed,
        painter = painterResource(Res.drawable.reply_24dp),
        surface = MaterialTheme.colorScheme.surface,
        idleFill = MaterialTheme.colorScheme.surfaceContainerHighest,
        idleIcon = MaterialTheme.colorScheme.onSurfaceVariant,
        size = REPLY_ICON_SIZE,
        iconSize = 18.dp,
        modifier = modifier.graphicsLayer {
            val current = progress()
            alpha = current
            // Roste s tahem, takže je poznat, jak daleko k prahu zbývá.
            val scale = REPLY_ICON_MIN_SCALE + (1f - REPLY_ICON_MIN_SCALE) * current
            scaleX = scale
            scaleY = scale
        },
    )
}

/** Profilovka odesílatele ve skupině. Menší než v seznamu chatů — doprovází bublinu, nevede ji. */
internal val SENDER_AVATAR_SIZE = 32.dp

/** Místo pro profilovku i s mezerou k bublině; stejné u zpráv s tváří i bez ní. */
internal val SENDER_AVATAR_SLOT = 40.dp

/**
 * Jak daleko se musí zpráva odtáhnout, aby se z gesta stala odpověď.
 *
 * Dost na to, aby to nešlo udělat omylem při scrollu, ale ne tolik, aby se palec musel
 * překládat. Bublina jede s prstem od položení (posun nasbíraný při rozhodování se
 * nezahazuje), takže tohle je celá dráha prstu.
 */
private val REPLY_THRESHOLD = 64.dp

/** Kam až se dá zpráva odtáhnout. Za prahem už jen kus navíc, aby gesto mělo doraz. */
private val REPLY_MAX_DRAG = 84.dp

/** Jak moc se tah za prahem brzdí. */
private const val DRAG_RESISTANCE = 0.3f

private val REPLY_ICON_SIZE = 32.dp

/** O kolik vlevo od bubliny šipka sedí — velikost ikony a mezera. */
private val REPLY_ICON_SLOT = 40.dp

/** Jak malá je šipka na začátku tahu. */
private const val REPLY_ICON_MIN_SCALE = 0.6f

/** Omezí šířku obsahu na [fraction] nabídnuté šířky (na rozdíl od `fillMaxWidth` jen shora). */
internal fun Modifier.maxWidthFraction(fraction: Float): Modifier =
    if (fraction >= 1f) {
        this
    } else {
        layout { measurable, constraints ->
            val max = if (constraints.hasBoundedWidth) (constraints.maxWidth * fraction).toInt() else constraints.maxWidth
            val placeable = measurable.measure(
                constraints.copy(maxWidth = max, minWidth = constraints.minWidth.coerceAtMost(max)),
            )
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
    }

/**
 * Pružný příchod nové zprávy: naskočí z menšího měřítka od strany odesílatele, s jemným
 * přeskokem (spatial spec). Jen u zpráv, které přišly, když byla konverzace otevřená, a jen
 * jednou — položka se při scrollu skládá znovu a pružit by nemělo co. Zpráva s letem ze
 * vstupního pole má vlastní animaci, ta se nepřebíjí. Obě se kreslí nad sousedy, dokud k nim nedojedou.
 */
@Composable
private fun Modifier.arrival(frame: MessageFrameData, scope: ConversationItemScope): Modifier {
    val start = remember(frame.key) {
        if (frame.flight == null && scope.motion.claimArrival(frame.key, frame.message.timestamp)) ARRIVAL_SCALE else 1f
    }
    val raised = raisedOnArrival(frame.key, arriving = frame.flight != null || start != 1f)
    if (start == 1f) return raised
    val scale = remember(frame.key) { Animatable(start) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(frame.key) { scale.animateTo(1f, spec) }
    val outgoing = frame.message.isOutgoing
    return raised.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (outgoing) 1f else 0f, 1f)
    }
}

/** Z jakého měřítka nová zpráva naskočí. */
private const val ARRIVAL_SCALE = 0.85f

/** Pulz zvýraznění po skoku: kolikrát a na jaké měřítko. */
private const val HIGHLIGHT_PULSES = 2
private const val HIGHLIGHT_SCALE = 1.06f

/** Průhlednost odesílané zprávy, než ji server potvrdí. */
private const val SENDING_ALPHA = 0.65f

/** Řádek pod příspěvkem bez počtů — jen s podpisem autora (kanál s podpisy, počty nemá). */
private val SIGNATURE_ONLY = PostStats(views = 0, forwards = 0, comments = null)

/** Po jaké době odesílání se zpráva ztlumí (viz `sendingAlpha`). */
private const val SENDING_DIM_DELAY_SECONDS = 1L

/**
 * Jak stará odesílaná zpráva je ztlumená rovnou. Víc než [SENDING_DIM_DELAY_SECONDS]: čas zprávy
 * má rozlišení vteřin, takže čerstvá zpráva může vypadat o vteřinu starší.
 */
private const val SENDING_DIM_STALE_SECONDS = 3L

/** Jak silný je pruh za vybranou zprávou. Průsvitný, aby text i bubliny zůstaly čitelné. */
private const val SELECTION_TINT_ALPHA = 0.55f

/** Kolečko výběru je menší než ikona v liště — je to značka vedle zprávy, ne tlačítko. */
private val SELECTION_MARK_SIZE = 20.dp

/** Odstup kolečka od zprávy i od kraje. */
private val SELECTION_MARK_PADDING = 6.dp
