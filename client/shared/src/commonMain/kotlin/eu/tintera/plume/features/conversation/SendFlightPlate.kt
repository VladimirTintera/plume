package eu.tintera.plume.features.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import eu.tintera.plume.features.conversation.items.BUBBLE_CORNER
import eu.tintera.plume.features.conversation.items.QuotedMessage
import eu.tintera.plume.features.conversation.items.bubbleColorFor
import eu.tintera.plume.features.conversation.items.insetColorFor
import eu.tintera.plume.features.conversation.items.replyQuoteAccent

/**
 * Startovní strana letu: **už vypadá jako cílová zpráva**, ne jen jako text. Kreslí se přes
 * vyprázdněné pole, takže odeslání vypadá, jako by se napsaný text proměnil v bublinu a odletěl.
 * Sdílí se celý kontejner, takže po cestě roste i pozadí — kdyby se sdílel jen text, doletěl by
 * sám a bublina by pod ním na konci skokem naskočila.
 *
 * **Plochy startu musí mít barvy cíle, protože pod ním leží, dokud se cíl prolíná** (`SendFlight.kt`):
 * kde se barva liší, přebarví se za letu a oko to čte jako probliknutí. Proto:
 * - plocha má barvu odchozí bubliny (`bubbleColorFor`), velké emoji ji nemá (`sourcePlate`);
 * - **odpověď má nahoře pás citace** v barvě pásu cílové karty (`insetColorFor`) s citací
 *   v tomtéž vzhledu (`QuotedMessage`, `replyQuoteAccent`). Dřív byla celá plocha modrá a pás
 *   citace v cíli se za letu přebarvoval z modré do tónované.
 *
 * **Start leží nad cílem** a plochu kreslí jen tam, kde cíl není (`landingHole`), takže pod
 * cílem nic nepřebarvuje — ani u karet, které start nenapodobí (náhled odkazu s obrázkem).
 *
 * Pás kreslí plocha přes CELOU animovanou šířku, ne obsah: ten má velikost startu
 * (`skipToLookaheadSize`) a karta cíle má pás přes celou šířku. Obsah je u obou stran nahoře
 * vlevo, takže se pásy za letu kryjí.
 *
 * Citace přečnívá nad pole (`textPartOnly`): pole se kvůli ní nezvětší a text startu sedí tam,
 * kde stál text v poli. Místo nad polem podrží [FlightQuoteRoom].
 */
@Composable
internal fun SendFlightPlate(flight: MessageFlight, onLaunched: (Long) -> Unit, modifier: Modifier = Modifier) {
    // Container transform: plocha letí a roste, text zmizí a v cíli se objeví text
    // bubliny ve svém zalomení (viz `SendFlight.kt`).
    val source = rememberSendFlightSource(flight)
    val colors = MaterialTheme.colorScheme
    val bubble = bubbleColorFor(colors, isOutgoing = true, emphasized = false)
    val inset = insetColorFor(colors, bubble)
    val quote = flight.quote
    // Výška pásu citace z měření, pro kreslení plochy a umístění. Pole, ne stav: čte se až po
    // měření téhož snímku (stejně jako v `QuotedBubble`).
    val split = remember { intArrayOf(0) }
    Box(
        modifier
            .textPartOnly(split)
            // Start nahlásí, že se rozvrhl; teprve pak se ukáže cíl a let začne.
            .onGloballyPositioned { if (!flight.launched) onLaunched(flight.id) }
            .then(source.container)
            // Odesílaná zpráva je vždycky nejnovější, takže pod ní nic nenavazuje a všechna
            // nároží jsou zaoblená.
            .clip(RoundedCornerShape(BUBBLE_CORNER))
            .drawBehind {
                if (!flight.sourcePlate) return@drawBehind
                // Kde už je cíl, plocha není: cíl leží pod startem a jeho plochy jsou vidět hned.
                landingHole(flight.landing.size) {
                    drawRect(bubble)
                    if (quote != null) drawRect(inset, size = Size(size.width, split[0].toFloat()))
                }
            },
    ) {
        Column(source.content) {
            if (quote != null) {
                CompositionLocalProvider(LocalContentColor provides colors.onTertiaryContainer) {
                    QuotedMessage(
                        message = quote.message,
                        partnerName = quote.partnerName,
                        accent = replyQuoteAccent(quote.message, inset),
                        contained = false,
                        quoteText = quote.text,
                        modifier = Modifier.layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            split[0] = placeable.height
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        },
                    )
                }
            }
            Text(
                text = flight.text,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * Kreslí [block] všude kromě místa, kde leží cíl letu: obdélníku [landing] nahoře vlevo
 * (tam cíl v překryvu leží, viz `sendFlightTarget`) s nárožími bubliny. Mimo díru plocha
 * pokrývá i nároží cíle, kde na něj navazuje — bez děr v rozích. Než se cíl rozvrhne, kreslí
 * se všude.
 */
private fun DrawScope.landingHole(landing: IntSize, block: DrawScope.() -> Unit) {
    if (landing == IntSize.Zero) return block()
    val corner = CornerRadius(BUBBLE_CORNER.toPx())
    val hole = Path().apply {
        addRoundRect(RoundRect(0f, 0f, landing.width.toFloat(), landing.height.toFloat(), corner))
    }
    clipPath(hole, ClipOp.Difference, block)
}

/**
 * Rodiči nahlásí jen část pod citací (text) a citaci posadí NAD sebe. Start tak v poli zabere
 * místo jako dřív (zarovnání na střed pole drží text startu na místě textu v poli) a pole
 * kvůli citaci nevyroste. Bez citace je [split] nula a nic se nemění.
 */
private fun Modifier.textPartOnly(split: IntArray): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val above = split[0].coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - above) { placeable.place(0, -above) }
}

/**
 * Místo po pruhu odpovědi nad polem, dokud z něj start letu neodletí. Pruh zmizí ve snímku
 * odeslání (`clearReply`), ale start se v tom snímku kreslí ještě na místě, uvnitř karty pole,
 * a karta ořezává: bez podrženého místa by se citace startu na snímek uřízla a v dalším snímku
 * (už v překryvu letu) naskočila nad kartou. Pak se místo smrští s kartou.
 *
 * [height] je změřená výška pruhu odpovědi — citace startu je tentýž `QuotedMessage`.
 */
@Composable
internal fun ColumnScope.FlightQuoteRoom(flight: MessageFlight?, height: Dp) {
    AnimatedVisibility(
        visible = flight?.quote != null && flight.sourceVisible,
        enter = EnterTransition.None,
        exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        Spacer(Modifier.height(height))
    }
}
