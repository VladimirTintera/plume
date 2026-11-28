package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import eu.tintera.plume.ui.components.customEmojiRanges
import eu.tintera.plume.ui.components.buildMessageText
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import eu.tintera.plume.core.telegram.MessageEntity

/**
 * Text zprávy s formátováním z entit (tučné, kurzíva, podtržení, přeškrtnutí, kód, citace,
 * odkazy, zmínky, tagy) jako na telefonu. Dřív byl na televizi všechno holý text — i spoiler
 * byl rovnou čitelný.
 *
 * Stavba je sdílená s telefonem a hodinkami (`buildMessageText` z `:client:ui-components`):
 *
 * - **Odkazy a zmínky jen vypadají jako odkaz** ([accent]); otevírat je televize neumí (ovladač
 *   by musel vybírat mezi odkazy v textu). Kde je [accent] stejný jako text (odchozí bublina:
 *   `primary` na `primaryContainer` nemá kontrast), odliší je podtržení.
 * - **Spoiler je opravdu nečitelný**, dokud ho uživatel neodkryje ([spoilersRevealed]): průhledné
 *   písmo na tónovaném podkladu, ne jiná barva — ta by obsah vyzradila.
 * - Vlastní emoji jsou značka vloženého obsahu nad náhradním emoji; obrázek dosadí `Text`
 *   s [rememberCustomEmojiContent] (bez něj zůstane náhrada). Datum a čas textem od pisatele.
 *
 * Rozsahy se smí vnořovat; každý jen přidá svůj styl, vnoření vznikne samo. Offsety jsou
 * v UTF-16 jako indexy `String`, mimo text se ořežou.
 */
@Composable
fun rememberRichText(
    text: String,
    entities: List<MessageEntity>,
    content: Color,
    accent: Color,
    spoilersRevealed: Boolean,
): AnnotatedString = remember(text, entities, content, accent, spoilersRevealed) {
    if (entities.isEmpty()) return@remember AnnotatedString(text)
    buildMessageText(
        text = text,
        entities = entities,
        linkColor = accent,
        overlayColor = content,
        spoilersRevealed = spoilersRevealed,
        // Klikat v textu ovladačem nejde: odkaz a zmínku otevře OK na zprávě, tady jen vypadají
        // jako odkaz.
        markInertEntities = true,
        // Citace jako dřív na televizi: jemný podklad a kurzíva (telefon kreslí pás zvlášť).
        quoteStyle = SpanStyle(background = content.copy(alpha = QUOTE_BACKGROUND_ALPHA), fontStyle = FontStyle.Italic),
        customEmoji = customEmojiRanges(text, entities, spoilersRevealed),
    )
}

/** Podklad citace z barvy textu bubliny. */
private const val QUOTE_BACKGROUND_ALPHA = 0.08f
