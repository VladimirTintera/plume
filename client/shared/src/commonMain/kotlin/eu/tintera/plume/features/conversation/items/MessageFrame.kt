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
import eu.tintera.plume.features.conversation.quoteSelection
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.ui.messageTextStyle
import eu.tintera.plume.core.ui.resolve
import eu.tintera.plume.core.ui.SwipeDirection
import eu.tintera.plume.core.ui.SwipeThresholdBadge
import eu.tintera.plume.core.ui.detectHorizontalSwipe
import eu.tintera.plume.core.ui.VerificationBadge
import eu.tintera.plume.core.ui.tabularNumbers
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import eu.tintera.plume.resources.bolt_filled_24dp
import eu.tintera.plume.resources.sender_boosts
import eu.tintera.plume.core.ui.threshold
import eu.tintera.plume.core.ui.toggle
import eu.tintera.plume.resources.profile_open
import eu.tintera.plume.core.ui.chatAvatarKey
import eu.tintera.plume.core.ui.sharedNavElement
import androidx.compose.foundation.clickable
import eu.tintera.plume.core.ui.highlightRanges
import eu.tintera.plume.core.telegram.MessageEntityType
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SpeechTranscript
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.NewReaction
import eu.tintera.plume.core.telegram.SendState
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.RichText
import eu.tintera.plume.core.ui.QuoteBlockStyle
import eu.tintera.plume.core.ui.TextHighlights
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.ui.senderColor
import eu.tintera.plume.core.ui.surfaceApart
import eu.tintera.plume.core.ui.sharedFlight
import eu.tintera.plume.features.conversation.MessageFlight
import eu.tintera.plume.features.conversation.MessageMenu
import eu.tintera.plume.features.conversation.REACTION_BADGE_ROOM
import eu.tintera.plume.features.conversation.REACTION_ROW_HEIGHT
import eu.tintera.plume.features.conversation.REACTION_SHADOW_ROOM
import eu.tintera.plume.features.conversation.ReactionRow
import eu.tintera.plume.features.conversation.reportSelectionTarget
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.check_circle_filled_24dp
import eu.tintera.plume.resources.conversation_selection_deselect
import eu.tintera.plume.resources.conversation_selection_select
import eu.tintera.plume.resources.radio_button_unchecked_24dp
import eu.tintera.plume.resources.conversation_edited
import eu.tintera.plume.resources.conversation_forwarded
import eu.tintera.plume.resources.conversation_forwarded_from
import eu.tintera.plume.resources.forward_24dp
import eu.tintera.plume.resources.smart_toy_24dp
import eu.tintera.plume.resources.conversation_via_bot
import eu.tintera.plume.core.telegram.ForwardOrigin
import eu.tintera.plume.core.telegram.PostStats
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    /** Co ukazuje odznak pod zprávou; „přečteno" jen u vybraných zpráv (viz [readBadgeRows]). */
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
 * Co blok zprávy dostane od rámu pro kreslení obsahu: tvar a barvy bubliny a obsluhu.
 *
 * Barvy bubliny jsou tu i pro bloky, které bublinu nemají — popisek pod holou fotkou a text
 * u náhledu odkazu je potřebují pro svůj kontejner.
 */
@Stable
internal class MessageBodyScope(
    val items: ConversationItemScope,
    val frame: MessageFrameData,
    /** Tvar bubliny se staženými nárožími podle sousedů; bloky bez bubliny z něj odvozují svůj. */
    val shape: RoundedCornerShape,
    val bubbleColor: Color,
    val onBubbleColor: Color,
    /**
     * Akcent (citace, odkaz, proužek náhledu) uvnitř bubliny. V odchozí bublině je pozadí samo
     * `primary`, takže tam akcent nese barva popředí — `primary` by byla neviditelná.
     */
    val accent: Color,
    /**
     * Plocha vloženého obsahu — citace nahoře na kartě zprávy, popis webu u náhledu odkazu dole.
     * `tertiaryContainer`, dokud se od bubliny pozná; jinak posunutá (viz [surfaceApart]).
     */
    val insetColor: Color,
    /**
     * Barvy výběru textu na ploše bubliny (viz [BubbleSurface]). Výchozí podklad výběru je
     * `primary` s průhledností, a ten na odchozí `primary` bublině nebyl vidět vůbec.
     */
    val selectionColors: TextSelectionColors,
    /** Animované [contentBottom]; scope drží stav, aby se při animaci neměnil celý. */
    private val contentBottomState: State<Dp>,
    /** Kde zpráva v okně právě je; nabídka z toho místa vyjede. U kopie v nabídce prázdná. */
    private val anchor: MenuAnchor,
    /** Co je v bublině vybrané myší (desktop); nabídka to dostane s sebou, viz [MessageText]. */
    val textSelection: BubbleTextSelection = BubbleTextSelection(),
) {
    /**
     * Kolik místa si obsah nechá dole. Čip reakce leží PŘES dolní nároží a odznak počtu ještě
     * nad ním, takže se zpráva s reakcemi dole rozšíří, aby poslední řádek skončil nad nimi.
     * Platí pro to, co je ve zprávě poslední: bublinu, popisek pod holou fotkou i popis náhledu
     * odkazu. Čte se ze stavu, takže při animaci rekomponuje jen to, co ho čte.
     */
    val contentBottom: Dp get() = contentBottomState.value.coerceAtLeast(0.dp)

    val message: ChatMessage get() = frame.message
    val continuesAbove: Boolean get() = frame.continuesAbove

    /** Akce nad touhle zprávou, nebo nad [messageId] — u alba nad konkrétní fotkou. */
    fun act(action: MessageAction, messageId: Long = message.id) = items.onAction(messageId, action)

    /**
     * Dlouhý stisk: nabídka s kandidáty, které nabízí blok. Potomci s vlastním klikáním (odkaz,
     * citace, fotka) ho k rámu nepustí, takže ho musí zopakovat sami — proto je tu, ne v rámu.
     */
    fun requestMenu() {
        items.menuHost.onMenuAnchor(anchor)
        act(MessageAction.ShowMenu(frame.menuActions, selection = textSelection.current()))
    }

    /** Dlouhý stisk na odpovědi ankety, kterou jde smazat — nabídka pak nabídne i to. */
    fun requestMenuForPollOption(optionId: String) {
        items.menuHost.onMenuAnchor(anchor)
        act(MessageAction.ShowMenu(frame.menuActions, pollOptionId = optionId))
    }

    /** Dlouhý stisk na KONKRÉTNÍ zprávě bloku (fotka alba) — odpověď pak míří na ni. */
    fun requestMenuFor(pressed: Long) {
        items.menuHost.onMenuAnchor(anchor)
        act(MessageAction.ShowMenu(frame.menuActions, pressed = pressed))
    }
}

/**
 * Tvar, barvy a obsluha pro obsah zprávy — v seznamu i v kopii, kterou kreslí nabídka.
 * Obě místa tak kreslí zprávu stejně, jinak by let sdíleného prvku skončil skokem.
 */
@Composable
internal fun rememberMessageBodyScope(
    frame: MessageFrameData,
    scope: ConversationItemScope,
    anchor: MenuAnchor,
    /** Kreslí se u zprávy čipy reakcí — podle reakcí, které kreslí [MessageBox], ne podle zprávy. */
    hasReactions: Boolean,
): MessageBodyScope {
    val message = frame.message

    /*
     * Odchozí bublina je `primary`, ne `primaryContainer`.
     *
     * S `primaryContainer` byly obě strany konverzace světlé plochy s podobnou světlostí a při
     * rychlém průletu očima nebylo poznat, kdo co napsal — rozlišovala je jen strana. Sytá
     * `primary` proti světlé `surfaceContainerHigh` dělá ten rozdíl barvou, takže se čte
     * i bez čtení zarovnání. Stejným způsobem to řeší Google Messages.
     *
     * Vrstvení jinak drží surface role, ne elevation — viz konvence v CLAUDE.md.
     */
    /*
     * Zvýrazněná zpráva (skok, výsledek hledání) přejde do TERCIÁRNÍ role — jediné, kterou
     * konverzace jinak nepoužívá pro bubliny, takže se nesplete s žádnou stranou. Odchozí
     * sytá `tertiary`, příchozí světlá `tertiaryContainer`: rozdíl mezi stranami zůstane.
     * Barva se prolíná, ne přepíná.
     */
    val colors = MaterialTheme.colorScheme
    val emphasisSpec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val targetBubble = bubbleColorFor(colors, message.isOutgoing, frame.emphasized)
    val targetOnBubble = when {
        message.isOutgoing && frame.emphasized -> colors.onTertiary
        message.isOutgoing -> colors.onPrimary
        frame.emphasized -> colors.onTertiaryContainer
        else -> colors.onSurface
    }
    val bubbleColor by animateColorAsState(targetBubble, emphasisSpec, label = "bubble-color")
    val onBubbleColor by animateColorAsState(targetOnBubble, emphasisSpec, label = "bubble-content-color")
    /*
     * Akcent (odkaz, citace, proužek náhledu) se bere z role, ale MUSÍ projít kontrolou proti
     * ploše, na které leží — viz [accentOn]. V odchozí bublině je pozadí samo `primary`, takže
     * tam akcent nese rovnou barva popředí; u příchozí je to `primary` na `surfaceContainerHigh`
     * a u zvýrazněné `tertiary` na `tertiaryContainer`. To druhé se v paletě se zvýšeným
     * kontrastem potkalo na téže světlosti a odkaz zmizel.
     *
     * Rozhoduje se z CÍLOVÝCH barev a výsledek se prolíná: kdyby se kontrast počítal z právě
     * animované plochy, přepnul by se akcent uprostřed přechodu skokem.
     */
    val accent by animateColorAsState(
        targetValue = when {
            message.isOutgoing -> targetOnBubble
            else -> accentOn(
                background = targetBubble,
                accent = if (frame.emphasized) colors.tertiary else colors.primary,
                fallback = targetOnBubble,
            )
        },
        animationSpec = emphasisSpec,
        label = "bubble-accent",
    )
    /*
     * Podklad výběru textu (označování v kopii zprávy v nabídce). Výchozí je `primary`
     * s průhledností — na odchozí `primary` bublině tedy barva na barvě a označený úsek nebyl
     * vidět. Stejné pravidlo jako u akcentu: `primary`, dokud je na bublině vidět, jinak barva
     * popředí bubliny. Úchyty výběru se tu jen převezmou: čte je `SelectionContainer` kolem
     * celé kopie a barvu jim dává nabídka (`MessageMenu`, [distinctOnBoth]).
     */
    val selectionColor by animateColorAsState(
        targetValue = accentOn(background = targetBubble, accent = colors.primary, fallback = targetOnBubble),
        animationSpec = emphasisSpec,
        label = "bubble-selection",
    )
    val selectionHandle = LocalTextSelectionColors.current.handleColor
    val selectionColors = remember(selectionHandle, selectionColor) {
        TextSelectionColors(handleColor = selectionHandle, backgroundColor = selectionColor.copy(alpha = SELECTION_BACKGROUND_ALPHA))
    }
    /*
     * Plocha citace a popisu webu se počítá tady se zbytkem barev, ne v místě kreslení: rozhoduje
     * se z CÍLOVÉ barvy bubliny (z animované by se přepnula uprostřed přechodu) a výsledek se
     * prolíná spolu s ní. Dřív skákala, protože visela rovnou na `frame.emphasized`.
     */
    val insetColor by animateColorAsState(
        targetValue = surfaceApart(
            background = targetBubble,
            container = colors.tertiaryContainer,
            toward = colors.onTertiaryContainer,
        ),
        animationSpec = emphasisSpec,
        label = "inset-color",
    )

    /*
     * Stažené nároží drží skupinu pohromadě, takže je jen TAM, KDE NA SEBE BUBLINY NAVAZUJÍ.
     *
     * Dřív bylo spodní nároží na straně odesílatele stažené VŽDY, bez ohledu na souseda. Díky tomu
     * vznikla dvojice „spodek předchozí + vršek navazující" bez toho, aby bublina musela cokoli
     * vědět o novějším sousedovi — jenže tím pádem chybělo zaoblení i tam, kde blok SKONČIL:
     * poslední bublina odchozí skupiny měla ostré pravé dolní nároží (u příchozích zrcadlově levé).
     *
     * Obě strany se proto teď ptají stejně. Stahuje se jen nároží na straně odesílatele — na té
     * druhé jde bublina k okraji obrazovky a stažené nároží by tam nemělo co navazovat.
     */
    /*
     * Nároží se ANIMUJÍ. Když přijde další zpráva a tahle se stane navazující, stáhne se jí
     * spodní nároží — skokem to vypadalo jako chyba vykreslení. Stejně to dělá seznam chatů
     * u skupin (`animateDpAsState` přes spatial spec).
     */
    /*
     * Zvýrazněná zpráva se z bloku vyčlení i tvarem: stažená nároží se zakulatí. Totéž hrající
     * hlasovka — rozvlní se (viz `MessageBox`), a vlnky vedené přes stažené nároží by v něm
     * dělaly špičku.
     */
    val detached = frame.emphasized || rememberVoicePlaying(message, scope)
    val topInner = animateDpAsState(
        targetValue = if (frame.continuesAbove && !detached) BUBBLE_TIGHT else BUBBLE_CORNER,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "bubble-corner-top",
    )
    val bottomInner = animateDpAsState(
        targetValue = if (frame.continuesBelow && !detached) BUBBLE_TIGHT else BUBBLE_CORNER,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "bubble-corner-bottom",
    )
    /*
     * Průběh animace se čte až při KRESLENÍ (`AnimatedCorner.toPx` běží v `createOutline`), ne
     * tady. Dokud se hodnota četla v kompozici, přeskládala příchozí zpráva starší bublinu
     * v každém snímku animace nároží — i s textem, reakcemi a vším pod ní. Tvar je proto jedna
     * stálá instance a ořez vrstvy, pozadí `Surface` i vlnka zvýraznění si změnu přečtou samy:
     * Compose hlídá čtení stavu při počítání obrysu ve všech třech.
     */
    val shape = remember(message.isOutgoing, topInner, bottomInner) {
        val top = AnimatedCorner(topInner)
        val bottom = AnimatedCorner(bottomInner)
        if (message.isOutgoing) {
            RoundedCornerShape(topStart = CornerSize(BUBBLE_CORNER), topEnd = top, bottomEnd = bottom, bottomStart = CornerSize(BUBBLE_CORNER))
        } else {
            RoundedCornerShape(topStart = top, topEnd = CornerSize(BUBBLE_CORNER), bottomEnd = CornerSize(BUBBLE_CORNER), bottomStart = bottom)
        }
    }

    /*
     * S reakcemi se zpráva dole rozšíří, aby čip ani odznak počtu nepřekryl poslední řádek.
     * Plynule a stejnou pružinou, jakou se otevírá místo pod zprávou (`MessageBox`): dřív si
     * obsah dělal místo skokem, a pak vůbec ne a čip lezl do textu.
     */
    val contentBottom = animateDpAsState(
        targetValue = if (hasReactions) REACTION_CONTENT_BOTTOM else MESSAGE_PADDING_V,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "reaction-content-bottom",
    )

    // Mimo klíče: scope se při změně barev skládá znovu, výběr v bublině má přežít.
    val textSelection = remember { BubbleTextSelection() }
    return remember(scope, frame, shape, bubbleColor, onBubbleColor, accent, insetColor, selectionColors, contentBottom) {
        MessageBodyScope(
            textSelection = textSelection,
            items = scope,
            frame = frame,
            shape = shape,
            bubbleColor = bubbleColor,
            onBubbleColor = onBubbleColor,
            accent = accent,
            insetColor = insetColor,
            selectionColors = selectionColors,
            contentBottomState = contentBottom,
            anchor = anchor,
        )
    }
}

/**
 * Výběr textu myší v bublině (desktop): kolik toho je vybrané v [MessageText] téhle zprávy.
 * Text může mít zpráva ve víc kusech (článek mezi médii), takže čtenářů je víc a platí první
 * neprázdný. Čte se jen při otevření nabídky — proto obyčejné pole, ne stav.
 */
internal class BubbleTextSelection {
    val readers = mutableListOf<() -> String?>()

    fun current(): String? = readers.firstNotNullOfOrNull { it() }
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
                            ?.let { Modifier.sharedFlight(it.sharedKey, visible = true) } ?: Modifier,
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
 * Zpráva bez rámu řádku: obsah bloku ve tvaru bubliny a čipy reakcí přes její dolní nároží.
 * Kreslí ji seznam i nabídka nad zprávou (viz [MenuCopy]), a proto je to samostatný kus.
 *
 * [beforeClip] a [afterClip] jsou modifikátory před ořezem tvarem a za ním. Ořez MUSÍ být před
 * klikáním, jinak by se vlnka dlouhého stisku kreslila do obdélníku a přetekla přes nároží.
 */
@Composable
internal fun MessageBox(
    frame: MessageFrameData,
    bodyScope: MessageBodyScope,
    body: @Composable MessageBodyScope.() -> Unit,
    modifier: Modifier = Modifier,
    beforeClip: Modifier = Modifier,
    afterClip: Modifier = Modifier,
    /** Ťuknutí na čip reakce; `null` = čip se ťuknout nedá (kanál, kopie v nabídce). */
    onReactionClick: (() -> Unit)?,
    /** Podíl šířky, kterou zpráva dostane; kopie v nabídce má šířku napevno, tam je 1. */
    maxWidthFraction: Float = 1f,
    /** Reakce, které se mají kreslit — viz [heldReactions]. */
    reactions: List<MessageReaction> = frame.message.reactions,
    /** Nepřečtené reakce ke zvýraznění; kopie v nabídce je nezvýrazňuje (viz [ReactionRow]). */
    newReactions: List<NewReaction> = frame.message.newReactions,
    extra: @Composable BoxScope.() -> Unit = {},
) {
    val message = frame.message
    /*
     * Místo na čip reakce POD zprávou, a animované.
     *
     * Čip leží jako odznak přes spodní nároží bubliny ([REACTION_ON_BUBBLE]), dolní půlkou visí
     * pod ní. Místo pod zprávou se otevře pružinou, takže zpráva při první reakci plynule
     * popojede, místo aby poskočila. Bublina se dole rozšíří tou samou pružinou
     * ([REACTION_CONTENT_BOTTOM]), aby čip nepřekryl poslední řádek.
     *
     * Čip patří ke zprávě, takže místo je uvnitř toho, co kreslí i nabídka nad zprávou.
     */
    val overhang by animateDpAsState(
        targetValue = if (reactions.isEmpty()) 0.dp else REACTION_OVERHANG,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "reaction-overhang",
    )
    /*
     * Zvýraznění: okraj zprávy se rozvlní a vlnky pomalu obíhají (viz `WavyShape`). Zvlňuje se
     * sám ořez zprávy, žádný obrys navíc. Průběh i fáze se čtou až ve vrstvě, takže obíhání
     * nerekomponuje.
     *
     * Stejně se rozvlní hrající hlasovka: vlnka v aplikaci znamená „teď zní hlas" (i karta
     * vstupního pole při nahrávání). V klidu je hlasovka hladká — stálá vlna nic neoznamovala
     * a vypadala jako rozbitý okraj.
     */
    val waving = frame.emphasized || rememberVoicePlaying(message, bodyScope.items)
    val wave = animateFloatAsState(
        targetValue = if (waving) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "emphasis-wave",
    )
    val wavePhase = rememberWavePhase(running = waving)
    Box(modifier) {
        Box(
            Modifier
                .padding(bottom = overhang.coerceAtLeast(0.dp))
                .maxWidthFraction(maxWidthFraction)
                .widthIn(max = ContentWidth.Bubble)
                .then(beforeClip)
                /*
                 * Vrstva ořezává tvarem BUBLINY, vlnky jsou jen ořez při kreslení.
                 *
                 * Ořez vrstvy rozhoduje i o tom, kam jde dotyk: Compose u ořezané vrstvy zkouší,
                 * jestli bod leží v obrysu. Dokud vrstva nesla `WavyShape` (obrys je polygon
                 * s tisíci body), dotyk do zvýrazněné zprávy neprošel — nabídka nad ukázaným
                 * výsledkem hledání (i nad hrající hlasovkou) se dlouhým stiskem neotevřela
                 * a nic uvnitř nereagovalo. Kreslení na hit test nemá vliv a vlnky leží uvnitř
                 * bubliny, takže dvojí ořez vypadá stejně. Fáze se čte až při kreslení, takže
                 * obíhání dál nerekomponuje.
                 */
                .graphicsLayer {
                    shape = bodyScope.shape
                    clip = true
                }
                .drawWithContent {
                    val progress = wave.value
                    if (progress <= 0f) {
                        drawContent()
                    } else {
                        val outline = WavyShape(bodyScope.shape, progress = progress, phase = wavePhase.value)
                            .createOutline(size, layoutDirection, this)
                        clipPath(Path().apply { addOutline(outline) }) { this@drawWithContent.drawContent() }
                    }
                }
                .then(afterClip),
        ) {
            // Bez bubliny se kreslí na plochu konverzace, takže výchozí barva popředí patří
            // k NÍ. Bublina (`Bubble`) si ji přepíše svou.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                bodyScope.body()
            }
        }

        // Čipy reakcí LEŽÍ NA zprávě, u dolního nároží na straně odesílatele, a jedou s ní i při
        // tahu na odpověď — posun sedí na sloupci kolem.
        ReactionRow(
            reactions = reactions,
            onOpenDetails = onReactionClick,
            newReactions = newReactions,
            namesReactors = frame.namesReactors,
            // Popisek jde do volného pruhu, tedy na stranu od kraje obrazovky: u odchozí zprávy
            // vlevo od čipů.
            reactorsAtStart = message.isOutgoing,
            modifier = Modifier
                .align(if (message.isOutgoing) Alignment.BottomEnd else Alignment.BottomStart)
                // Kolečko lícuje s hranou bubliny, jako v Google Zprávách: řádek má kolem sebe
                // místo na stín a vpravo od kolečka ještě místo na odznak počtu, o to se vysune.
                .offset(
                    x = if (message.isOutgoing) {
                        REACTION_SHADOW_ROOM + REACTION_BADGE_ROOM
                    } else {
                        -REACTION_SHADOW_ROOM
                    },
                ),
        )

        extra()
    }
}

/**
 * Hraje právě tahle hlasovka? Přes `derivedStateOf`: pozice přehrávání se mění dvacetkrát za
 * vteřinu a položka se má překreslit jen při spuštění a zastavení.
 */
@Composable
private fun rememberVoicePlaying(message: ChatMessage, scope: ConversationItemScope): Boolean {
    if (message.media !is MessageMedia.VoiceNote) return false
    val playing by remember(scope, message.id) {
        derivedStateOf { scope.playback.voicePlayback(message.id)?.playing == true }
    }
    return playing
}

/**
 * Zpráva, jak ji kreslí nabídka nad zprávou: tentýž obsah i tvar jako v seznamu — živý, takže
 * i samolepka hraje dál —, ale bez gest; nabídka nad ní rozhoduje sama.
 */
@Composable
internal fun MessageItem.MenuCopy(scope: ConversationItemScope, modifier: Modifier = Modifier) {
    // Kopie ukazuje reakce z okamžiku otevření: výběr reakce nabídku hned zavře a kopie letí
    // zpátky — nová reakce patří až zprávě v seznamu, kde ji je vidět naskočit.
    val reactions = heldReactions(frame.message.reactions, hold = true)
    val bodyScope = rememberMessageBodyScope(frame, scope, NoMenuAnchor, hasReactions = reactions.isNotEmpty())
    MessageBox(
        frame = frame,
        bodyScope = bodyScope,
        body = { Body() },
        modifier = modifier,
        // Kopie dostává stejné omezení šířky jako zpráva v seznamu (`MenuAnchor.maxWidth`),
        // takže i podíl šířky musí být stejný — jinak by se text zalomil jinak.
        maxWidthFraction = maxWidthFraction,
        onReactionClick = null,
        reactions = reactions,
        // Zvýraznění patří zprávě v seznamu; kopie by ho přehrála podruhé.
        newReactions = emptyList(),
    )
}

/** Kopie v nabídce nabídku znovu neotevírá, takže nemá odkud vyjet. */
private val NoMenuAnchor = MenuAnchor(bounds = { null }, maxWidth = { null })

/**
 * Reakce, které se mají kreslit: dokud [hold] platí, drží se ty, co byly vidět naposledy.
 *
 * Reakce se přidává v nabídce nad zprávou a ta se tím zavře. Kdyby se změna projevila hned,
 * doběhla by animace náběhu čipu na zprávě, která je v tu chvíli skrytá (kreslí ji nabídka),
 * a uživatel by čip viděl už jen hotový. Takhle naskočí, až se zpráva vrátí na své místo —
 * stejně to dělají Google Zprávy.
 */
@Composable
private fun heldReactions(current: List<MessageReaction>, hold: Boolean): List<MessageReaction> {
    var held by remember { mutableStateOf(current) }
    if (!hold) held = current
    return held
}

/**
 * Obsah zprávy s odsazením. Bez pozadí je to celý obsah samolepky nebo velkých emoji,
 * v [Bubble] vnitřek bubliny.
 *
 * Se čipy reakcí se dole přidá místo, které zaberou — leží NA zprávě a bez toho by podlézaly
 * poslední řádek.
 */
@Composable
internal fun MessageBodyScope.PaddedColumn(
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.padding(start = MESSAGE_PADDING_H, end = MESSAGE_PADDING_H, top = MESSAGE_PADDING_V, bottom = contentBottom),
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/**
 * Barva bubliny podle strany a zvýraznění — cílová, bez animace. Potřebuje ji i nabídka nad
 * zprávou: úchyty výběru se musí odlišit od bubliny, na jejímž okraji visí.
 */
internal fun bubbleColorFor(colors: ColorScheme, isOutgoing: Boolean, emphasized: Boolean): Color = when {
    isOutgoing && emphasized -> colors.tertiary
    isOutgoing -> colors.primary
    emphasized -> colors.tertiaryContainer
    else -> colors.surfaceContainerHigh
}

/** Bublina: pozadí ve tvaru a barvě podle strany a sousedů, obsah odsazený. */
@Composable
internal fun MessageBodyScope.Bubble(content: @Composable ColumnScope.() -> Unit) {
    BubbleSurface(shape = shape) {
        PaddedColumn(content = content)
    }
}

/**
 * Plocha v barvě bubliny — celá bublina i její díly (popisek pod holou fotkou, text u karty
 * náhledu odkazu, hlavička přeposlání). Kromě barvy popředí podává i barvy výběru textu, které
 * k té ploše patří ([MessageBodyScope.selectionColors]); jinak by výběr převzal výchozí
 * `primary`, na odchozí bublině neviditelný.
 */
@Composable
internal fun MessageBodyScope.BubbleSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier, shape = shape, color = bubbleColor, contentColor = onBubbleColor) {
        CompositionLocalProvider(LocalTextSelectionColors provides selectionColors, content = content)
    }
}

/**
 * Jméno odesílatele — jen u první zprávy bloku a jen tam, kde ho TDLib vyplní (skupiny). Ve stálé
 * barvě odesílatele ([senderColor]), aby se dal poznat i bez čtení jména.
 *
 * [background] je plocha, na které jméno leží: uvnitř bubliny její barva, u bloků bez bubliny
 * (holá fotka, album, karta náhledu odkazu) plocha konverzace. Barva odesílatele je laděná na
 * plochu konverzace, takže na zvýrazněné bublině může splynout — pak ustoupí barvě popředí
 * (viz [accentOn]).
 */
@Composable
internal fun MessageBodyScope.SenderName(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.background,
) {
    if (continuesAbove) return
    val name = message.senderName ?: return
    val nameColor = accentOn(background, senderColor(message.senderId), LocalContentColor.current)
    val tag = message.senderTag
    val boosts = message.senderBoostCount
    val verification = message.senderVerification
    if (tag == null && boosts == 0 && verification == null) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = nameColor,
            modifier = modifier,
        )
        return
    }
    /*
     * Za jménem blesk boostu (odesílatel skupinu podporuje) a štítek (vlastní štítek člena,
     * u anonymního správce jeho podpis), ztlumeně. Jméno i štítek mají váhu BEZ vyplnění —
     * s vyplněním by se dlouhé jméno a štítek dělily o místo napůl (tatáž past jako u jména
     * a štítku ověření v seznamu chatů). Blesk se nezkracuje.
     */
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        // Hned za jménem, jako v seznamu chatů a v hlavičce: podvodník ve skupině je jinak
        // k nerozeznání od kohokoli jiného. Fajfka nese akcent plochy, štítek podvodu svou barvu.
        verification?.let {
            VerificationBadge(
                verification = it,
                accent = accentOn(background, MaterialTheme.colorScheme.primary, LocalContentColor.current),
                iconSize = SENDER_BADGE_SIZE,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (boosts > 0) SenderBoosts(boosts, nameColor)
        if (tag != null) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelMedium,
                color = LocalContentColor.current.copy(alpha = SENDER_TAG_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
            )
        }
    }
}

/** Fajfka ověření u jména: o kus menší než v seznamu chatů, jméno je tu `labelLarge`. */
private val SENDER_BADGE_SIZE = 14.dp

/**
 * Blesk boostu v barvě jména, s počtem jen od dvou — „1" by u každého boostujícího opakovalo,
 * co říká samotný blesk (stejně jako počet u čipu reakce).
 */
@Composable
private fun SenderBoosts(count: Int, color: Color) {
    val description = stringResource(Res.string.sender_boosts, count)
    Row(
        modifier = Modifier.padding(start = 3.dp).semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.bolt_filled_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        if (count > 1) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = color,
            )
        }
    }
}

/** Štítek za jménem je ztlumený — doplňuje jméno, nesoutěží s ním. */
private const val SENDER_TAG_ALPHA = 0.7f

/**
 * Údaje o původu zprávy nad jejím obsahem: „Přeposláno od …" a „přes @bot". Dohromady proto, že
 * obojí je údaj O ZPRÁVĚ a stojí na témže místě — pro přeposlání i pro inline bota platí, že
 * obsah s údajem navíc je karta (viz [hasOriginLabel]).
 */
@Composable
internal fun MessageBodyScope.OriginLabel(modifier: Modifier = Modifier) {
    val origin = message.forwardOrigin
    val viaBot = message.viaBot
    if (origin == null && viaBot == null) return
    Column(modifier) {
        origin?.let { ForwardLabel(it) }
        viaBot?.let { ViaBotLabel(it) }
    }
}

/**
 * „Přeposláno od …" nad obsahem přeposlané zprávy. Na rozdíl od jména odesílatele u KAŽDÉ
 * zprávy bloku — přeposlané zprávy téhož člověka bývají každá odjinud.
 *
 * Barva je barva popředí plochy, jen ztlumená: značka říká, odkud obsah je, a nesmí se
 * přetahovat se jménem odesílatele nad ní ani s textem pod ní. Jméno zdroje nese řez, ne
 * barvu — barva zdroje by se musela kontrolovat proti každé ploše zvlášť (viz [accentOn]).
 *
 * Ťuknutí vede ke zdroji ([MessageAction.OpenForwardOrigin]); vlastní klikání by bez
 * opakovaného dlouhého stisku nad značkou spolklo nabídku zprávy (stejná past jako u citace).
 */
@Composable
private fun MessageBodyScope.ForwardLabel(origin: ForwardOrigin) {
    val color = LocalContentColor.current.copy(alpha = FORWARD_LABEL_ALPHA)
    val name = origin.name
    val template = stringResource(Res.string.conversation_forwarded_from, FORWARD_NAME_SLOT)
    val fallback = stringResource(Res.string.conversation_forwarded)
    val text = remember(name, template, fallback) {
        if (name == null) {
            AnnotatedString(fallback)
        } else {
            // Jméno se vkládá až sem, aby šlo zvýraznit řezem, a pořadí slov zůstalo na překladu.
            val start = template.indexOf(FORWARD_NAME_SLOT)
            buildAnnotatedString {
                append(template.substring(0, start))
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(name) }
                append(template.substring(start + FORWARD_NAME_SLOT.length))
            }
        }
    }
    val clickable = origin !is ForwardOrigin.Hidden
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(
                if (clickable) {
                    Modifier.contextClickable(
                        onClick = { act(MessageAction.OpenForwardOrigin(origin)) },
                        onLongClick = ::requestMenu,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = 2.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.forward_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * „přes @gif" u zprávy poslané přes inline bota. Ťuknutí dá bota do pole
 * ([MessageAction.UseInlineBot]) — jako u oficiálních klientů je to nejrychlejší cesta, jak
 * poslat další výsledek od téhož bota.
 *
 * Stejná ztlumená barva jako značka přeposlání; jméno bota nese řez.
 */
@Composable
private fun MessageBodyScope.ViaBotLabel(username: String) {
    val color = LocalContentColor.current.copy(alpha = FORWARD_LABEL_ALPHA)
    val template = stringResource(Res.string.conversation_via_bot, FORWARD_NAME_SLOT)
    val text = remember(username, template) {
        val start = template.indexOf(FORWARD_NAME_SLOT)
        buildAnnotatedString {
            append(template.substring(0, start))
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("@$username") }
            append(template.substring(start + FORWARD_NAME_SLOT.length))
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .contextClickable(
                onClick = { act(MessageAction.UseInlineBot(username)) },
                onLongClick = ::requestMenu,
            )
            .padding(vertical = 2.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.smart_toy_24dp),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Hlavička karty bez bubliny (holý snímek, karta odkazu s obrázkem nahoře): jméno odesílatele
 * a údaje o původu v barvě bubliny, jako horní díl karty. Přeposlání i „přes @bot" jsou údaj
 * O ZPRÁVĚ, takže patří do téhož balíku jako obsah — volně nad fotkou vypadala značka jako
 * popisek něčeho jiného.
 *
 * **Jméno jde do hlavičky, jakmile karta nějakou má** ([withName]) — jako v bublině, kde je
 * prvním řádkem. Dřív stálo i nad kartou s hlavičkou na ploše, takže blok začínající kartou
 * vypadal jinak než blok začínající textem. Holý snímek bez hlavičky má jméno nad sebou dál:
 * přidat hlavičku jen kvůli jménu by z fotky udělalo kartu.
 */
@Composable
internal fun MessageBodyScope.CardHeader(withName: Boolean) {
    val name = withName && showsSenderName
    if (!name && !message.hasOriginLabel) return
    BubbleSurface {
        Column(Modifier.fillMaxWidth().padding(start = MESSAGE_PADDING_H, end = MESSAGE_PADDING_H, top = 6.dp, bottom = 4.dp)) {
            if (name) SenderName(background = bubbleColor)
            OriginLabel()
        }
    }
}

/**
 * Akcent obsahu bez bubliny (holý snímek, samolepka, velká emoji): leží na ploše konverzace,
 * takže je to `primary` na obou stranách. Dřív měla odchozí strana barvu popředí plochy — zbytek
 * z doby, kdy snímky ležely v bublině a v odchozí `primary` bublině akcentem být `primary`
 * nemohl; bez bubliny se strany lišily jen tímhle omylem.
 */
internal val MessageBodyScope.surfaceAccent: Color
    @Composable get() = MaterialTheme.colorScheme.primary

/**
 * Akcent předaný kartě, a když žádný není ([Color.Unspecified] — karta mimo bublinu, třeba
 * v nabídce), barva popředí plochy. Dřív to stálo opsané v každé kartě (hovor, kontakt, soutěž,
 * produkt).
 */
@Composable
internal fun Color.orContentColor(): Color = takeIf { it.isSpecified } ?: LocalContentColor.current

/**
 * Barva ikony na tlačítku přehrát u hlasovky a skladby: kolečko má barvu akcentu, ikona barvu,
 * která na něm vynikne — v odchozí bublině je akcentem barva popředí, takže ikona bere bublinu.
 */
internal val MessageBodyScope.voiceOnAccent: Color
    @Composable get() = if (message.isOutgoing) bubbleColor else MaterialTheme.colorScheme.onPrimary

/** Ukáže se u téhle zprávy jméno odesílatele? Jen u první zprávy bloku a jen tam, kde ho TDLib vyplní. */
internal val MessageBodyScope.showsSenderName: Boolean get() = !continuesAbove && message.senderName != null

/** Nese zpráva údaj o původu (přeposlání, inline bot)? Obsah s ním je karta, ne holý obsah. */
internal val ChatMessage.hasOriginLabel: Boolean get() = forwardOrigin != null || viaBot != null

/** Značka přeposlání je doplněk, ne obsah — ustoupí textu zprávy. */
private const val FORWARD_LABEL_ALPHA = 0.78f

/** Jak silně se tónuje pás citace v textu. Stejný řád jako podklad kódu (0,15). */
internal const val QUOTE_TINT_ALPHA = 0.1f

/** Průhlednost podkladu výběru textu — stejná jako výchozí `TextSelectionColors` v Material 3. */
private const val SELECTION_BACKGROUND_ALPHA = 0.4f

/** Zástupný řetězec za jméno v šabloně „Přeposláno od %1$s"; ve jménech se nevyskytne. */
private const val FORWARD_NAME_SLOT = "\u0001"

/**
 * Text zprávy s formátováním a odkazy. [linkColor] podle pozadí — viz [MessageBodyScope.accent].
 *
 * Při hledání v chatu je v textu zvýrazněné hledané slovo, u každé zprávy, ne jen u ukázaného
 * výsledku: je vidět, proč se zpráva našla, i u sousedů. Zvýraznění je OBRÁCENÁ bublina —
 * podklad v barvě textu, písmo v barvě bubliny. Funguje tak na každé z nich (odchozí, příchozí,
 * zvýrazněná, popisek pod fotkou), bez jediné pevné barvy.
 */
@Composable
internal fun MessageBodyScope.MessageText(
    linkColor: Color,
    /** Výchozí je písmo zpráv z nastavení ([messageTextStyle]); velká emoji si nesou vlastní. */
    style: TextStyle = messageTextStyle(),
    /** Sbalená citace: kolik řádků je vidět, než se rozbalí. */
    maxLines: Int = Int.MAX_VALUE,
    /** Ořez posledního řádku nad [maxLines] (viz `RichText`). */
    overflow: TextOverflow = TextOverflow.Ellipsis,
    /**
     * O kolik smí pás citace přesáhnout na okraj bubliny. Nenulové jen tam, kde nad textem
     * (pod ním) opravdu nic není — viz `RichText`.
     */
    bleedTop: Dp = 0.dp,
    bleedBottom: Dp = 0.dp,
    onOverflow: ((Boolean) -> Unit)? = null,
    /** Citace je celý text zprávy — odsadí se `padding`em, viz `RichText`. */
    wholeTextQuote: Boolean = false,
    /**
     * Úsek textu místo celého textu zprávy (článek mezi médii, viz `articleSegments`), s entitami
     * posunutými na jeho začátek. `null` = celý text zprávy.
     */
    segment: ArticleSegment.Text? = null,
) {
    val query = items.chat.searchHighlight()
    // Zpráva bez vlastního textu (anketa, neznámý typ) nese náš popis; ten se překládá TADY,
    // ne při převodu zprávy — převedená zpráva přežije změnu jazyka. Entity patří jen vlastnímu textu.
    val description = message.description?.takeIf { message.text.isBlank() && segment == null }?.resolve()
    val text = segment?.text ?: description ?: message.text
    val highlights = remember(text, query) { query?.let { highlightRanges(text, it) }.orEmpty() }
    val selectable = description == null && items.chat.selectableText()
    val richText = @Composable {
        RichText(
            highlights = TextHighlights(ranges = highlights, color = bubbleColor, background = onBubbleColor),
            quote = QuoteBlockStyle(
                // Citace v textu se tónuje Z INKOUSTU, ne container rolí: `tertiaryContainer` uvnitř
                // bubliny byla druhá karta v kartě (a na odchozí `primary` bublině cizí barva). Stejná
                // úvaha jako u podkladu kódu v `RichText`.
                background = onBubbleColor.copy(alpha = QUOTE_TINT_ALPHA),
                bleedTop = bleedTop,
                bleedBottom = bleedBottom,
                bleed = MESSAGE_PADDING_H,
                padding = MESSAGE_PADDING_V,
                indentAsPadding = wholeTextQuote,
            ),
            maxLines = maxLines,
            onOverflow = onOverflow,
            overflow = overflow,
            text = text,
            entities = when {
                segment != null -> segment.entities
                description != null -> emptyList()
                else -> message.entities
            },
            style = style,
            linkColor = linkColor,
            onLinkClick = { act(MessageAction.OpenLink(it)) },
            onEntityClick = { type ->
                when (type) {
                    is MessageEntityType.Mention -> act(MessageAction.OpenMention(type.username))
                    is MessageEntityType.MentionUser -> act(MessageAction.OpenUser(type.userId))
                    is MessageEntityType.Hashtag -> act(MessageAction.SearchHashtag(type.tag))
                    is MessageEntityType.BotCommand -> act(MessageAction.SendBotCommand(type.command))
                    is MessageEntityType.MediaTimestamp -> act(MessageAction.PlayMediaAt(type.seconds))
                    else -> Unit
                }
            },
            commandsClickable = items.chat.canSendCommands(),
            timestampsClickable = true,
            // S výběrem myší (desktop) nemá odkaz vlastní podržení ani pravé tlačítko: pravé
            // tlačítko na odkazu ukáže tutéž textovou nabídku jako zbytek textu.
            onLongClick = if (selectable) null else ::requestMenu,
        )
    }
    /*
     * Na desktopu jde text vybrat myší přímo v bublině (tažení, dvojklik, trojklik, Ctrl+C), viz
     * `bubbleTextSelectable`. Náš popis (anketa) vybírat nejde — není to text zprávy. Pravé
     * tlačítko nad textem ukáže běžnou textovou nabídku platformy (Kopírovat, Vybrat vše); do
     * nabídky nad zprávou se jde přes ⋮ v pilulce po najetí a ta dostane vybraný úryvek
     * ([BubbleTextSelection]) — „Kopírovat" ho zkopíruje, „Odpovědět" je „Citovat".
     */
    if (selectable) {
        val selectionState = remember { SelectionState() }
        val messageText = message.text
        DisposableEffect(textSelection, selectionState, messageText) {
            val reader = { quoteSelection(selectionState.selectedTexts, messageText) }
            textSelection.readers += reader
            onDispose { textSelection.readers -= reader }
        }
        SelectionContainer(state = selectionState) { richText() }
    } else {
        richText()
    }
}

/**
 * „Upraveno". Čas v bublině není — datum nese předěl dne a plovoucí datum, čas tah doleva —,
 * ale že se zpráva změnila, se jinde nedozvíme.
 */
@Composable
internal fun MessageBodyScope.EditedLabel(color: Color, modifier: Modifier = Modifier) {
    if (!message.isEdited) return
    Text(
        text = stringResource(Res.string.conversation_edited),
        style = MaterialTheme.typography.labelSmall,
        color = color.copy(alpha = 0.7f),
        modifier = modifier,
    )
}

/**
 * Příloha zprávy s obsluhou napojenou na [ConversationItemScope].
 *
 * [mediaShape] je tvar fotky a videa bez bubliny; `null` znamená přílohu uvnitř bubliny.
 */
@Composable
internal fun MessageBodyScope.Attachment(
    media: MessageMedia,
    accent: Color,
    mediaShape: Shape? = null,
    fillWidth: Boolean = false,
) {
    val id = message.id
    MessageAttachment(
        media = media,
        messageId = id,
        onOpen = { openMedia(media) },
        onRequestMenu = ::requestMenu,
        file = FileTransfer(
            uploading = message.sendState == SendState.Sending,
            onCancelUpload = { act(MessageAction.CancelUpload) },
            documentProgress = items.chat::documentProgress,
            onOpenDocument = { act(MessageAction.OpenDocument) },
        ),
        accent = accent,
        mediaShape = mediaShape,
        fillWidth = fillWidth,
        emoji = EmojiPlay(
            // Rozhoduje se jednou za život položky: po odscrollování a návratu už je vidět výsledek.
            diceThrow = remember(frame.key) {
                media is MessageMedia.Dice && items.motion.claimDiceThrow(frame.key, message.timestamp)
            },
            diceCelebrate = message.isOutgoing,
            bursts = items.motion.emojiBursts(),
            isOutgoing = message.isOutgoing,
        ),
        videoNote = VideoNoteHandlers(
            sounding = { items.playback.videoNoteSounding(id) },
            onToggleSound = { act(MessageAction.ToggleVideoNoteSound) },
            shared = { items.playback.soundingVideoNote(id) },
        ),
        voice = VoiceHandlers(
            playback = { items.playback.voicePlayback(id) },
            speed = { items.playback.voiceSpeed() },
            onToggle = { act(MessageAction.ToggleVoice) },
            onSeek = { fraction -> act(MessageAction.SeekVoice(fraction)) },
            onCycleSpeed = { act(MessageAction.CycleVoiceSpeed) },
            accent = accent,
            onAccent = voiceOnAccent,
            transcript = (media as? MessageMedia.VoiceNote)?.let { rememberTranscript(it.transcript, it.durationSeconds) },
        ),
        onAction = { action -> act(action) },
    )
}

/** Přepis záznamu téhle zprávy: co nabídnout, rozhoduje [ConversationItemScope.transcribeOffer]. */
@Composable
internal fun MessageBodyScope.rememberTranscript(transcript: SpeechTranscript?, durationSeconds: Int): TranscriptState =
    rememberTranscriptState(
        key = message.id,
        // Přepis od serveru nese zpráva; z telefonu leží zvlášť (`LocalTranscripts`), stejně
        // jako přepis opravený modelem Telegramu — ten přebíjí i přepis od serveru.
        transcript = items.playback.localTranscript(message.id)
            ?.takeIf { it is SpeechTranscript.Done && it.fixedByAi }
            ?: transcript
            ?: items.playback.localTranscript(message.id),
        offer = items.playback.transcribeOffer(durationSeconds),
        onTranscribe = { act(MessageAction.Transcribe) },
        onDownloadLanguage = { act(MessageAction.DownloadSpeechLanguage) },
        fix = TranscriptFix(
            available = items.playback.canFixTranscript(),
            running = items.playback.fixingTranscript(message.id),
            onFix = { act(MessageAction.FixTranscript) },
        ),
    )

/** Mřížka (nebo seznam) alba. [shape] je tvar mřížky bez bubliny; `null` uvnitř bubliny. */
@Composable
internal fun MessageBodyScope.Album(members: List<ChatMessage>, accent: Color, shape: Shape? = null) {
    AlbumContent(
        members = members,
        // Ťuknutí míří na KONKRÉTNÍ zprávu alba, ne na blok.
        onOpen = { id -> act(MessageAction.OpenMedia, id) },
        onRequestMenu = ::requestMenuFor,
        onCancelUpload = { id -> act(MessageAction.CancelUpload, id) },
        documentProgress = items.chat::documentProgress,
        onOpenDocument = { id -> act(MessageAction.OpenDocument, id) },
        accent = accent,
        shape = shape,
    )
}

/** Ťuknutí na samolepku otevře její sadu, na mapu mapy platformy, na fotku a video prohlížeč. */
private fun MessageBodyScope.openMedia(media: MessageMedia) {
    when (media) {
        is MessageMedia.Sticker -> if (media.setId != 0L) act(MessageAction.OpenStickerSet(media.setId))
        is MessageMedia.Location -> act(MessageAction.OpenLink(media.mapUrl))
        // „Napsat zprávu" u kontaktu na Telegramu: soukromý chat s ním.
        is MessageMedia.Contact -> media.userId?.let { act(MessageAction.OpenUser(it)) }
        // Nezaplacené médium do prohlížeče nemůže — soubor server nevydá. Aspoň vysvětlení.
        is MessageMedia.PaidMedia -> act(MessageAction.ExplainPaidMedia)
        // Soutěž do prohlížeče nemůže; ťuknutí ukáže, jak je na tom tenhle účet.
        is MessageMedia.Giveaway -> act(MessageAction.ShowGiveaway)
        // Příběh s fotkou nebo videem jde do prohlížeče; živé vysílání do prohlížeče příběhů,
        // kde ho umíme přehrát, jinak vysvětlí, proč ne (rozhoduje `ConversationLinks.openStory`).
        is MessageMedia.Story -> when {
            media.content != null -> act(MessageAction.OpenMedia)
            media.isLive -> act(MessageAction.OpenStory(media.posterChatId, media.storyId))
            else -> Unit
        }
        else -> act(MessageAction.OpenMedia)
    }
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
 * Kolik z kolečka čipu leží NA bublině. Čip je odznak zprávy, takže přes nároží zasahovat musí —
 * ale jen o spodní odsazení obsahu (8 dp), ne středem: jinak by zakryl začátek posledního řádku.
 * Google Zprávy reakce taky nepřilepují středem.
 */
private val REACTION_CHIP_ON_BUBBLE = 8.dp

/** Kolik z řádku reakcí leží na bublině: kousek kolečka a nad ním místo na odznak počtu. */
private val REACTION_ON_BUBBLE = REACTION_SHADOW_ROOM + REACTION_BADGE_ROOM + REACTION_CHIP_ON_BUBBLE

/** Místo pod bublinou: celý čip i s místem na odznak počtu, bez části, která leží na bublině. */
private val REACTION_OVERHANG = REACTION_ROW_HEIGHT - REACTION_ON_BUBBLE

/** Mezera mezi spodkem posledního řádku a horní hranou odznaku počtu. */
private val REACTION_CONTENT_GAP = 4.dp

/**
 * Odsazení pod obsahem zprávy s reakcemi: část čipu na bublině, nad ní odznak počtu a mezera.
 * S pevnými 8 dp lezl odznak do posledního řádku a kolečko se dotýkalo jeho dolních dotahů.
 * Počítá s odznakem vždycky, i u reakcí bez počtu — jinak by se zpráva při druhé reakci
 * téhož emoji zvětšila podruhé.
 */
private val REACTION_CONTENT_BOTTOM = REACTION_CHIP_ON_BUBBLE + REACTION_BADGE_ROOM + REACTION_CONTENT_GAP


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
private fun Modifier.maxWidthFraction(fraction: Float): Modifier =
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
 * jednou — položka se při scrollu skládá znovu a pružit by nemělo co.
 *
 * Zpráva s letem ze vstupního pole má vlastní animaci, ta se nepřebíjí.
 */
@Composable
private fun Modifier.arrival(frame: MessageFrameData, scope: ConversationItemScope): Modifier {
    val start = remember(frame.key) {
        if (frame.flight == null && scope.motion.claimArrival(frame.key, frame.message.timestamp)) ARRIVAL_SCALE else 1f
    }
    if (start == 1f) return this
    val scale = remember(frame.key) { Animatable(start) }
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(frame.key) { scale.animateTo(1f, spec) }
    val outgoing = frame.message.isOutgoing
    return graphicsLayer {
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

/**
 * Nároží bubliny, které čte animovanou hodnotu až při výpočtu obrysu. Pružina přestřelí;
 * zaoblení pod nulou by `RoundedCornerShape` odmítl.
 */
private class AnimatedCorner(private val dp: State<Dp>) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float =
        with(density) { dp.value.coerceAtLeast(0.dp).toPx() }
}
