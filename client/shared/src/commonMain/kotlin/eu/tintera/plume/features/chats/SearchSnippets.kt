package eu.tintera.plume.features.chats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.ui.highlightRanges
import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import androidx.compose.material3.Text

/**
 * Text zprávy tak, aby nalezené slovo bylo vidět: začíná kousek ([SNIPPET_CONTEXT] znaků) před
 * prvním výskytem, na začátku slova, se „…" na začátku. Výsledek má dva řádky a slovo z konce
 * dlouhé zprávy by jinak skončilo za výpustkou — řádek by pak nevysvětlil, proč se našel.
 */
internal fun snippetAround(text: String, query: String): String = snippetOf(text, query).text

/** Ukázka nalezené zprávy a entity, které do ní padnou, s offsety posunutými na ni. */
internal data class Snippet(val text: String, val entities: List<MessageEntity>)

/**
 * [snippetAround] i s [entities] (vlastní emoji, spoilery). Ukázka začíná kus před nalezeným
 * slovem, takže se offsety posunou o uříznutý začátek a výpustku. Entita, která končí před
 * ukázkou, vypadne; spoiler zasahující přes začátek se zkrátí (emoji v něm má zůstat skryté),
 * useknuté vlastní emoji vypadne — kreslit půlku obrázku nejde.
 */
internal fun snippetOf(text: String, query: String, entities: List<MessageEntity> = emptyList()): Snippet {
    val first = highlightRanges(text, query).firstOrNull()?.first
    if (first == null || first <= SNIPPET_CONTEXT) return Snippet(text, entities)
    val space = text.lastIndexOf(' ', first - SNIPPET_CONTEXT)
    val start = if (space in 0 until first) space + 1 else first - SNIPPET_CONTEXT
    val shift = ELLIPSIS.length - start
    val shifted = entities.mapNotNull { entity ->
        val end = entity.offset + entity.length
        when {
            end <= start -> null
            entity.offset >= start -> entity.copy(offset = entity.offset + shift)
            entity.type == MessageEntityType.Spoiler -> entity.copy(offset = ELLIPSIS.length, length = end - start)
            else -> null
        }
    }
    return Snippet(ELLIPSIS + text.substring(start), shifted)
}

private const val ELLIPSIS = "…"

/** Kolik znaků před nalezeným slovem zůstane ve výsledku vidět. */
private const val SNIPPET_CONTEXT = 24

/** Věta, ne jméno: aspoň tři slova. Podle toho se nabídne „Hledat s AI". */
internal fun naturalSentence(text: String): Boolean =
    text.trim().split(Regex("\\s+")).count { it.isNotEmpty() } >= NATURAL_SEARCH_MIN_WORDS

private const val NATURAL_SEARCH_MIN_WORDS = 3
