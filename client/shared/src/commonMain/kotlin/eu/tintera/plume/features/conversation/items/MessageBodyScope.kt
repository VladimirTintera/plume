package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.ui.model.label
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.ui.accentOn
import eu.tintera.plume.core.ui.surfaceApart
import eu.tintera.plume.features.conversation.MessageMenu
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density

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
 * Nároží bubliny, které čte animovanou hodnotu až při výpočtu obrysu. Pružina přestřelí;
 * zaoblení pod nulou by `RoundedCornerShape` odmítl.
 */
private class AnimatedCorner(private val dp: State<Dp>) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float =
        with(density) { dp.value.coerceAtLeast(0.dp).toPx() }
}
