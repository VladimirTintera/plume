package eu.tintera.plume.features.conversation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import eu.tintera.plume.core.ui.distinctOnBoth
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.core.ui.confirm
import eu.tintera.plume.features.conversation.items.ConversationItemScope
import eu.tintera.plume.features.conversation.items.bubbleColorFor
import eu.tintera.plume.features.conversation.items.MenuAnchor
import eu.tintera.plume.features.conversation.items.slot
import eu.tintera.plume.core.ui.submenusCascade
import eu.tintera.plume.features.conversation.items.MenuCopy
import eu.tintera.plume.features.conversation.items.MessageAction
import eu.tintera.plume.features.conversation.items.MessageItem
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * Nabídka nad dlouze stisknutou zprávou.
 *
 * Dva samostatné kusy, ne jeden seznam: **pruh rychlých reakcí** a pod ním **nabídka akcí**.
 * Reagovat a odpovědět nejsou varianty téhož — jedno je jedno ťuknutí na emoji, druhé otevírá
 * další krok. Stejně to dělí Google Zprávy a je to poznat na první pohled.
 *
 * **Vrstva nad obrazovkou konverzace, ne `Popup`.** Zpráva se v nabídce složí znovu ([MenuCopy])
 * — živá, i se hrající samolepkou —, v seznamu se skryje a nechá po sobě prázdné místo, a nabídka
 * ji vysune do pohledu a při zavření vrátí. `Popup` je vlastní okno: kopii zprávy do něj šlo dostat
 * jen jako snímek, a plný výběr reakcí musel být vlastní napodobenina sheetu.
 *
 * Zpráva, která zasahuje pod hlavičku nebo pod okraj obrazovky, **vyjede do pohledu**
 * ([placeMenuMessage]) — celá, s místem na pruh reakcí nad sebou, ale ne přes hlavičku chatu:
 * musí zůstat vidět, s kým je chat otevřený.
 *
 * **Zpět obsluhuje [NavigationBackHandler]**, ne `BackHandler` — ten by v téhle aplikaci zabil
 * predictive back (viz docs/poznatky/navigace.md).
 */
@Composable
internal fun MessageMenuLayer(
    menu: MessageMenu?,
    /** Blok zprávy, nad kterou je nabídka otevřená. */
    item: MessageItem?,
    /** Kde zpráva v okně právě je — odtud vyjede a sem se vrátí. Čte se každý snímek. */
    anchor: MenuAnchor,
    /** Spodek hlavičky chatu v souřadnicích okna. Výš nabídka nesmí. */
    contentTop: Float?,
    /**
     * Horní hrana vstupního pole v souřadnicích okna. Níž vysunutá zpráva ani nabídka nesmí —
     * pole leží nad seznamem a zpráva by skončila pod ním. `null` = jen navigační lišta.
     */
    contentBottom: Float?,
    itemScope: ConversationItemScope,
    /** Obsah pod vrstvou (Scaffold konverzace), který závoj rozostří. */
    hazeState: HazeState,
    /** Hlásí klíč zprávy, kterou nabídka právě kreslí (i při návratu); `null`, když žádnou. */
    onShownChange: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    /*
     * Otevření nabídky schová klávesnici. S ní by se na menším telefonu mezi hlavičku a vstupní
     * pole nevešla ani samotná nabídka (a zpráva by vyšla s nulovou výškou) — stejně to dělají
     * Telegram i Google Zprávy. Fokus pole zůstává, rozepsaný text i kurzor se nemění.
     */
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(menu?.messageId) { if (menu != null) keyboard?.hide() }

    /*
     * Poloha zprávy se čte každý snímek, dokud je nabídka vidět: když zmizí klávesnice, seznam se
     * posune a zpráva s ním. Nabídka tak vyjede i dosedne tam, kde zpráva doopravdy je.
     */
    val haptics = LocalHapticFeedback.current
    // Klíč `messageId`: další nabídka nesmí ani na snímek použít polohu předchozí zprávy.
    var anchorRect by remember(menu?.messageId) { mutableStateOf(anchor.bounds()) }
    // Šířka, se kterou se zpráva skládala v seznamu; kopie se složí stejně (viz `MenuAnchor`).
    val copyMaxWidth = remember(menu?.messageId) { anchor.maxWidth() }
    /*
     * Jen s otevřenou nabídkou. Vrstva je v konverzaci složená pořád, takže bez podmínky si
     * smyčka říkala o snímek 60× za vteřinu po celou dobu, co byl chat otevřený, i když nic
     * nehýbalo (změřeno Perfettem: nečinné Uložené zprávy 478 snímků za 8 s, po opravě nula).
     * Návrat kopie po zavření novou polohu nepotřebuje: `lingering` letí na poslední polohu
     * z doby, kdy byla nabídka otevřená.
     */
    LaunchedEffect(menu?.messageId, anchor) {
        if (menu == null) return@LaunchedEffect
        while (true) {
            anchor.bounds()?.let { if (it != anchorRect) anchorRect = it }
            withFrameNanos { }
        }
    }
    val currentAnchor = anchorRect

    val live = if (menu != null && item != null && currentAnchor != null) {
        ShownMenu(menu, item, currentAnchor)
    } else {
        null
    }
    val open = live != null

    /*
     * Po zavření se kreslí POSLEDNÍ otevřená nabídka, dokud se zpráva nevrátí na své místo.
     * Kdyby vrstva zmizela hned, neměl by sdílený prvek odkud letět zpátky.
     */
    var lingering by remember { mutableStateOf<ShownMenu?>(null) }
    SideEffect { if (live != null) lingering = live }
    val shown = live ?: lingering

    // Zpráva v seznamu se skryje ve stejném snímku, ve kterém se objeví kopie, a naopak.
    val shownKey = shown?.item?.frame?.key
    SideEffect { onShownChange(shownKey) }

    val close = { shown?.let { itemScope.onAction(it.menu.messageId, MessageAction.CloseMenu) } }
    var expanded by remember(shown?.menu?.messageId) { mutableStateOf(false) }
    // Druhá úroveň nabídky („Další"). Nová nabídka začíná vždycky nahoře.
    var showMore by remember(shown?.menu?.messageId) { mutableStateOf(false) }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        // Rozbalený výběr je sheet a zpět si obslouží sám.
        isBackEnabled = open && !expanded,
        // Z „Další" vede zpět o úroveň výš, ne rovnou pryč — jako šipka v nabídce.
        onBackCompleted = { if (showMore) showMore = false else close() },
    )

    val scrimAlpha by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "menu-scrim",
    )

    if (shown == null) return

    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val statusTop = WindowInsets.statusBars.getTop(density)
    val navigationBottom = WindowInsets.navigationBars.getBottom(density)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() },
    ) {
        // Závoj. Ťuknutí mimo nabídku ji zavírá; při zavírání už nic nechytá.
        // Průhlednost jde přes `graphicsLayer`, ne do stylu: styl je v Haze 2 neměnný, takže by se
        // musel skládat znovu v každém snímku animace a s ním i celá obrazovka.
        val scrimStyle = scrimStyle()
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrimAlpha }
                .hazeBlur(input = HazeInput.Sources(hazeState), style = scrimStyle)
                .then(if (open) Modifier.pointerInput(Unit) { detectTapGestures { close() } } else Modifier),
        )

        val anchorRect = shown.anchor.translate(-origin.x, -origin.y)
        val anchorTop = with(density) { anchorRect.top.toDp() }
        val anchorHeight = with(density) { anchorRect.height.toDp() }
        val anchorLeft = with(density) { anchorRect.left.toDp() }
        val anchorWidth = with(density) { anchorRect.width.toDp() }

        // Nahoře končí nabídka pod hlavičkou chatu, ne pod stavovou lištou (viz `contentTop`).
        val topLimit = with(density) {
            val header = contentTop?.let { (it - origin.y).toDp() + MENU_GAP } ?: 0.dp
            maxOf((statusTop - origin.y).coerceAtLeast(0f).toDp() + SCREEN_MARGIN, header)
        }
        // Dole končí nabídka nad vstupním polem, ne nad navigační lištou (viz `contentBottom`).
        val bottomMargin = with(density) {
            val input = contentBottom?.let { (maxHeight.toPx() - (it - origin.y)).toDp() + MENU_GAP } ?: 0.dp
            maxOf(navigationBottom.toDp() + SCREEN_MARGIN, input)
        }
        val showQuickRow = shown.menu.quickEmoji.isNotEmpty()

        /*
         * Označitelný text kopie. S označeným úryvkem se „Odpovědět" změní na „Citovat"
         * a „Kopírovat" kopíruje jen úryvek (`MessageMenuAction.withSelection`).
         *
         * Jen tam, kde jde text kopírovat (`canCopy`): chráněný obsah nesmí ven ani po kouskách,
         * a bez textu není co označit. Výběr se ptá přímo `SelectionState` (Compose 1.12) —
         * `selectedTexts` je snapshot stav, takže nabídka se přejmenuje hned při tažení úchytu.
         */
        val message = shown.item.frame.message
        val selectable = shown.menu.actions.canCopy && message.text.isNotBlank()
        val selectionState = remember(shown.menu.messageId) { SelectionState() }
        // Úryvek vybraný myší v bublině (desktop) platí, dokud se nevybere něco v kopii. Stejné
        // právo jako výběr v kopii: chráněný obsah ven nesmí.
        val bubbleSelection = shown.menu.bubbleSelection?.takeIf { shown.menu.actions.canCopy }
        val selection by remember(selectionState, message.text, bubbleSelection) {
            derivedStateOf { quoteSelection(selectionState.selectedTexts, message.text) ?: bubbleSelection }
        }
        // Zavřená nabídka výběr zahodí, jinak by úchyty doletěly se zprávou zpátky do seznamu.
        LaunchedEffect(open) { if (!open) selectionState.clear() }
        /*
         * Během označování pruh reakcí ustoupí. Systémová lišta výběru (Kopírovat, Vybrat vše…)
         * se kreslí nad označeným textem, tedy přesně přes pruh, a dvě plovoucí lišty přes sebe
         * byly nečitelné. Reagovat uprostřed označování stejně nikdo nechce.
         */
        val selecting = selectionState.selectedTexts.isNotEmpty()
        val quickRowAlpha by animateFloatAsState(
            targetValue = if (selecting) 0f else 1f,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "quick-row-selecting",
        )

        // Položky, které se opravdu ukážou: kandidáti od bloku, které dovolil server. Z nich, ne
        // z kandidátů, se počítá i výška nabídky — dokud se brali kandidáti, visela nabídka nad
        // zprávou o položku výš za každého kandidáta, kterého server nedovolil.
        val menuItems = shown.menu.items.mapNotNull { action ->
            action.presentation(shown.menu, selection)?.let { look ->
                // Hodnota MÍSTO popisku, ne za ním: výška nabídky se počítá na jeden řádek na položku
                // a „Sledovat zásilku · RR123456785CZ" by se zalomilo a konec nabídky usekl.
                MenuItem(look.icon, look.labelArg ?: stringResource(look.label), look.destructive, action.slot) {
                    itemScope.onAction(shown.menu.messageId, action.withSelection(selection))
                }
            }
        }
        val levels = arrangeMenu(menuItems) { it.slot }
        /*
         * Výška VYŠŠÍ z obou úrovní, ne té, která je zrovna vidět: přepnutí na „Další" by jinak
         * nabídku natáhlo pod prstem a s ní by poskočila i zpráva, která jí uvolňuje místo. Na
         * desktopu je „Další" vedle (kaskáda), takže stačí první úroveň.
         */
        val topHeight = menuLevelHeight(levels.topGroupSizes, header = true)
        val moreHeight = if (submenusCascade) 0.dp else menuLevelHeight(levels.moreGroupSizes, header = false)
        val menuHeight = maxOf(topHeight, moreHeight)

        // Kam zpráva DOJEDE a jak velká bude. Z toho se odvozuje i rozvržení nabídky, takže se
        // o umístění pruhu reakcí rozhodne jednou a nic během animace nepřeskakuje.
        // Nabídka smí až k navigační liště — vstupní pole je pod závojem a neruší. Zpráva ale musí
        // zůstat nad polem, jinak by vypadala, že je pod ním.
        val menuBottomMargin = with(density) { navigationBottom.toDp() } + SCREEN_MARGIN
        val placement = placeMenuMessage(
            anchorTop = anchorTop,
            anchorHeight = anchorHeight,
            screenHeight = maxHeight,
            topMargin = topLimit,
            bottomMargin = maxOf(bottomMargin, menuBottomMargin),
            quickRowSpace = if (showQuickRow) QUICK_ROW_HEIGHT + MENU_GAP else 0.dp,
            menuSpace = (menuHeight + MENU_GAP - (bottomMargin - menuBottomMargin)).coerceAtLeast(0.dp),
        )
        val top = placement.top
        val cropped = placement.isCropped(anchorHeight)

        /*
         * Let zprávy: kopie vyjede z místa zprávy na cílové místo a při zavření se vrátí; teprve
         * pak nabídka zmizí a zpráva v seznamu se znovu ukáže.
         *
         * Ručně, ne sdíleným prvkem. Sdílený prvek se během přechodu kreslí mimo ořezy rodičů,
         * takže zpráva, která začíná pod hlavičkou, přeletěla přes hlavičku — a ořez na plochu
         * pod ní (`clipInOverlayDuringTransition` ani kreslení na místě) nezabral. Kopie je ve
         * stejném okně jako seznam, takže sdílený prvek by tu stejně dělal jen tohle posunutí.
         */
        val liftPx = with(density) { (top - anchorTop).toPx() }
        // Průběh letu 0 (v seznamu) → 1 (v nabídce): posun, zmenšení i ořez. Zpátky bez odskoku
        // (překmit přejel místo o 46 px) a s prahem pod px ([landingPrecisely]).
        val progress = remember(shown.menu.messageId) { Animatable(0f) }
        val liftSpec = (if (open) MaterialTheme.motionScheme.defaultSpatialSpec<Float>() else MaterialTheme.motionScheme.defaultEffectsSpec()).landingPrecisely()
        LaunchedEffect(open) {
            progress.animateTo(if (open) 1f else 0f, liftSpec)
            if (!open) lingering = null
        }
        val lift = { progress.value * liftPx }
        val scale = { 1f + (placement.scale - 1f) * progress.value }
        val visibleHeightPx = with(density) {
            { anchorRect.height + (placement.visibleHeight.toPx() - anchorRect.height) * progress.value }
        }
        // O kolik je zpráva ještě od cíle; pruh reakcí a nabídka jedou s ní.
        val travel = { lift() - liftPx }
        val fadePx = with(density) { TALL_MESSAGE_FADE.toPx() }
        val anchorLeftPx = anchorRect.left.roundToInt()
        val anchorTopPx = anchorRect.top

        // Plocha mezi hlavičkou chatu a vstupním polem: zpráva, která začíná pod některým z nich,
        // z ní vyjede, ale nepřeletí přes něj.
        val clipTop = with(density) { (topLimit - MENU_GAP).toPx() }
        val clipBottom = with(density) { (maxHeight - bottomMargin + MENU_GAP).toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent { clipRect(top = clipTop, bottom = clipBottom) { this@drawWithContent.drawContent() } },
        ) {
            /*
             * Rámeček kopie: výška je VIDITELNÁ část (u oříznuté zprávy menší než zpráva), obsah
             * uvnitř je zpráva v plné výšce, zmenšená ke své straně a nahoře zarovnaná — ukazuje
             * se začátek. U oříznuté zprávy obsah dole vybledne, ať je poznat, že pokračuje.
             */
            Box(
                Modifier
                    .offset { IntOffset(anchorLeftPx, (anchorTopPx + lift()).roundToInt()) }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        // Pružina přestřelí a v těsném okně by výška vyšla záporná — Compose pak
                        // spadne (`Size(… x -2) is out of range`).
                        val height = visibleHeightPx().roundToInt().coerceIn(0, placeable.height)
                        layout(placeable.width, height) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        clip = true
                        if (cropped) compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        if (cropped) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = progress.value),
                                    startY = size.height - fadePx,
                                    endY = size.height,
                                ),
                                blendMode = BlendMode.DstOut,
                            )
                        }
                    },
            ) {
                /*
                 * Kopie dostává scope, který akce ZAHAZUJE: s označitelným textem na ni jdou
                 * dotyky, a ťuknutí na fotku, odkaz nebo citaci by jinak z nabídky otevřelo
                 * prohlížeč, web nebo skok. Nabídka o všem rozhoduje sama.
                 */
                val copyScope = remember(itemScope) { InertItemScope(itemScope) }
                /*
                 * Ťuknutí na kopii bez výběru nabídku zavře (jako dřív překryv); s výběrem ho
                 * zruší SelectionContainer sám. Dlouhý stisk a tah patří výběru, ne zavírání.
                 *
                 * **Na spotřebování se neohlíží** — `SelectionContainer` si ťuknutí bere i bez
                 * výběru, takže `waitForUpOrCancellation` by vrátil `null` a nabídka by nešla
                 * zavřít ťuknutím na zprávu. Rozhoduje jen: byl výběr při dotyku, jak dlouho
                 * prst ležel a jestli ujel.
                 */
                val closeOnTap = if (selectable && open) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val hadSelection = selectionState.selectedTexts.isNotEmpty()
                            var moved = false
                            var up: PointerInputChange? = null
                            while (up == null) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                if (!change.pressed) up = change
                            }
                            val released = up ?: return@awaitEachGesture
                            val long = released.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                            if (!hadSelection && !moved && !long) close()
                        }
                    }
                } else {
                    Modifier
                }
                /*
                 * Úchyty výběru visí přes spodní okraj bubliny: kus na ní, kus na ploše konverzace.
                 * Výchozí `primary` na odchozí `primary` bublině splynul a úchyty vypadaly jako
                 * její výběžky — barva se proto měří proti OBĚMA plochám ([distinctOnBoth]).
                 * Podklad výběru si podává bublina sama (`BubbleSurface`).
                 */
                val colors = MaterialTheme.colorScheme
                val bubble = bubbleColorFor(colors, shown.menu.isOutgoing, shown.item.frame.emphasized)
                val handleColor = remember(colors, bubble) {
                    distinctOnBoth(
                        preferred = colors.primary,
                        alternatives = listOf(colors.inversePrimary, colors.onSurface),
                        backgrounds = listOf(bubble, colors.background),
                    )
                }
                val baseSelectionColors = LocalTextSelectionColors.current
                val selectionColors = remember(baseSelectionColors, handleColor) {
                    TextSelectionColors(handleColor = handleColor, backgroundColor = baseSelectionColors.backgroundColor)
                }
                MaybeSelectable(
                    enabled = selectable,
                    state = selectionState,
                    colors = selectionColors,
                    modifier = closeOnTap,
                ) {
                    with(shown.item) {
                        MenuCopy(
                            scope = copyScope,
                            // Stejná šířka jako v seznamu: obsah se zalomí stejně a návrat skončí bez
                            // skoku. Posun i zmenšení se čtou až v layoutu a při kreslení.
                            modifier = Modifier
                                .layout { measurable, constraints ->
                                    /*
                                     * Stejné omezení šířky jako v seznamu, ne šířka zprávy napevno.
                                     * S šířkou zprávy jako stropem vyšlo všechno, co se řídí dostupnou
                                     * šířkou, jinak — fotka s popiskem (podlaha 75 %) se v nabídce
                                     * zúžila a po návratu skokem dorostla.
                                     */
                                    val width = anchorRect.width.roundToInt()
                                    val placeable = measurable.measure(
                                        constraints.copy(minWidth = 0, maxWidth = copyMaxWidth ?: width),
                                    )
                                    layout(width, placeable.height) {
                                        placeable.place(if (shown.menu.isOutgoing) width - placeable.width else 0, 0)
                                    }
                                }
                                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                .graphicsLayer {
                                    val current = scale()
                                    scaleX = current
                                    scaleY = current
                                    transformOrigin = TransformOrigin(if (shown.menu.isOutgoing) 1f else 0f, 0f)
                                },
                        )
                    }
                }
            }
        }
        // Kopie bez označitelného textu nemá gesta (odkaz ani fotka se z nabídky neotevírají);
        // ťuknutí na ni zavírá. S textem si dotyky bere výběr, zavírání řeší `closeOnTap`.
        if (open && !selectable) {
            Box(
                Modifier
                    .offset { IntOffset(anchorLeftPx, (anchorTopPx + lift()).roundToInt()) }
                    .size(anchorWidth, placement.visibleHeight.coerceAtLeast(0.dp))
                    .pointerInput(Unit) { detectTapGestures { close() } },
            )
        }

        // V těsném okně dostane nabídka strop výšky a posouvá se (viz `placeMenuMessage`).
        val menuMaxHeight = (maxHeight - menuBottomMargin - (top + placement.visibleHeight + MENU_GAP))
            .coerceAtLeast(MENU_MIN_HEIGHT)
        val shownMenuHeight = minOf(menuHeight, menuMaxHeight)
        val layout = placeMenu(
            anchorTop = top,
            anchorBottom = top + placement.visibleHeight,
            quickRowHeight = if (showQuickRow) QUICK_ROW_HEIGHT else 0.dp,
            menuHeight = shownMenuHeight,
            screenHeight = maxHeight,
            topMargin = topLimit,
            bottomMargin = menuBottomMargin,
        )
        val sheet = reactionSheetLayout(anchorTop = top, screenHeight = maxHeight, topMargin = topLimit)

        // Pruh a nabídka naběhnou po zprávě a s ní i odejdou. Náběh se spouští až po prvním
        // složení, jinak by animace neměla z čeho vyjet.
        var appeared by remember(shown.menu.messageId) { mutableStateOf(false) }
        LaunchedEffect(shown.menu.messageId) { appeared = true }
        val appear by animateFloatAsState(
            targetValue = if (open && appeared) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "menu-appear",
        )
        val onAction = { action: MessageAction -> itemScope.onAction(shown.menu.messageId, action) }

        if (showQuickRow) {
            // Nad vyjetý sheet se pruh posouvá plynule — skok by vypadal jako přeskládání.
            val quickY by animateDpAsState(
                targetValue = if (expanded) sheet.quickY else layout.quickY,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "quick-row-y",
            )
            QuickReactions(
                menu = shown.menu,
                // Reakce je přepnutí stavu, ne potvrzení: druhé ťuknutí ji sundá.
                onPick = { emoji ->
                    // Schovaný pruh (během označování) ťuknutí nebere.
                    if (!selecting) {
                        haptics.toggle(on = emoji !in shown.menu.chosenEmoji)
                        onAction(MessageAction.React(emoji))
                    }
                },
                onMore = { if (!selecting) expanded = true },
                modifier = Modifier
                    // Pruh je široký, takže se zarovnává ke KRAJI obrazovky podle strany zprávy.
                    .align(if (shown.menu.isOutgoing) Alignment.TopEnd else Alignment.TopStart)
                    .offset { IntOffset(0, (quickY.toPx() + travel()).roundToInt()) }
                    .padding(horizontal = SCREEN_MARGIN)
                    .graphicsLayer {
                        alpha = appear * quickRowAlpha
                        scaleX = 0.9f + 0.1f * appear
                        scaleY = 0.9f + 0.1f * appear
                    },
            )
        }

        /*
         * Nabídka akcí zůstává vidět i s rozbaleným výběrem reakcí — sheet ji jen překryje a klikat
         * se na ni nedá, protože sheet je modální. Dřív se schovávala a po zasunutí sheetu
         * bleskově naskočila; zmizet nemá proč, je to pořád táž otevřená nabídka.
         */
        run {
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            menuX(
                                anchorLeft = anchorLeft,
                                anchorRight = anchorLeft + anchorWidth,
                                isOutgoing = shown.menu.isOutgoing,
                                screenWidth = maxWidth,
                            ).roundToPx(),
                            (layout.menuY.toPx() + travel()).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        alpha = appear
                        scaleX = 0.9f + 0.1f * appear
                        scaleY = 0.9f + 0.1f * appear
                    },
            ) {
                ActionMenu(
                    levels = levels,
                    timestamp = shown.menu.timestamp,
                    // Do nabídky jde SKUTEČNÝ stav, ne to, co zrovna ukazuje odznak.
                    delivery = shown.item.frame.delivery,
                    showMore = showMore,
                    onShowMore = { showMore = it },
                    cascade = submenusCascade,
                    open = open,
                    height = shownMenuHeight,
                    // Nabídka nad zprávou (dole nebylo místo) se drží spodní hrany, ať úroveň
                    // s méně řádky nevisí nad zprávou s mezerou.
                    alignBottom = layout.menuY < top,
                )
            }
        }

        if (expanded && open) {
            ReactionPickerSheet(
                emoji = shown.menu.emoji,
                chosen = shown.menu.chosenEmoji,
                gridHeight = sheet.height - SHEET_HANDLE_HEIGHT,
                onPick = { emoji ->
                    haptics.toggle(on = emoji !in shown.menu.chosenEmoji)
                    onAction(MessageAction.React(emoji))
                },
                onDismiss = { expanded = false },
                onClearRecent = {
                    haptics.confirm()
                    onAction(MessageAction.ClearRecentReactions)
                }.takeIf { shown.menu.hasRecentReactions },
            )
        }
    }
}

/** Co nabídka kreslí: otevřená nabídka, blok její zprávy a kde zpráva byla. */
private data class ShownMenu(val menu: MessageMenu, val item: MessageItem, val anchor: Rect)
