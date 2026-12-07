package eu.tintera.plume.features.conversation.items

import eu.tintera.plume.features.conversation.rememberFlightContentAlpha
import eu.tintera.plume.features.conversation.LocalFlightContentAlpha
import eu.tintera.plume.ui.model.label
import eu.tintera.plume.core.adaptive.ContentWidth
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.MessageReaction
import eu.tintera.plume.core.telegram.NewReaction
import eu.tintera.plume.features.conversation.REACTION_BADGE_ROOM
import eu.tintera.plume.features.conversation.REACTION_SHADOW_ROOM
import eu.tintera.plume.features.conversation.ReactionRow
import eu.tintera.plume.features.conversation.REACTION_ROW_HEIGHT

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
    val follow = LocalNeighbourFollow.current
    Box(modifier) {
        Box(
            Modifier
                .padding(bottom = overhang.coerceAtLeast(0.dp))
                .maxWidthFraction(maxWidthFraction)
                .widthIn(max = ContentWidth.Bubble)
                // Narůstání bubliny se dojíždí uvnitř jejího ořezu (`drawFollowingNeighbours` níž).
                .onSizeChanged { follow?.bubbleMeasured(it) }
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
                        drawFollowingNeighbours(follow) { this@drawWithContent.drawContent() }
                    } else {
                        val outline = WavyShape(bodyScope.shape, progress = progress, phase = wavePhase.value)
                            .createOutline(size, layoutDirection, this)
                        clipPath(Path().apply { addOutline(outline) }) {
                            drawFollowingNeighbours(follow) { this@drawWithContent.drawContent() }
                        }
                    }
                }
                .then(afterClip),
        ) {
            // Bez bubliny se kreslí na plochu konverzace, takže výchozí barva popředí patří
            // k NÍ. Bublina (`Bubble`) si ji přepíše svou. Za letu odeslané zprávy se obsah
            // prolíná zvlášť od ploch (`flightContent`).
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                LocalFlightContentAlpha provides rememberFlightContentAlpha(frame.flight),
            ) {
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
internal fun rememberVoicePlaying(message: ChatMessage, scope: ConversationItemScope): Boolean {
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
internal fun heldReactions(current: List<MessageReaction>, hold: Boolean): List<MessageReaction> {
    var held by remember { mutableStateOf(current) }
    if (!hold) held = current
    return held
}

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
internal val REACTION_CONTENT_BOTTOM = REACTION_CHIP_ON_BUBBLE + REACTION_BADGE_ROOM + REACTION_CONTENT_GAP
