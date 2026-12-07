package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.ComposedText
import eu.tintera.plume.core.telegram.TextFormat
import eu.tintera.plume.ui.model.MAX_LARGE_EMOJI

/**
 * Odhad při odeslání: dosedne zpráva jako velké emoji bez bubliny? Podle toho start letu u pole
 * vůbec nekreslí plochu bubliny (`MessageFlight.sourcePlate`).
 *
 * Jistě to ví až `messageKind` nad rozepsanou zprávou od TDLib (`landsOn`), jenže start se
 * vykreslí dřív: barevná plocha se pak ukázala u pole naplno a mizela až během letu — modrá
 * bublina probliknula, ačkoli emoji v konverzaci bublinu nemá. Proto se hádá z textu hned.
 *
 * Odhad je přísnější než TDLib (jen emoji z výběru, [EMOJI_GROUPS]); emoji, které nezná, dostane
 * plochu jako dřív a o zbytek se postará prolnutí plochy s cílem (`MessageFlight.targetBare`).
 * Citace si bublinu vynutí, stejně jako v `messageKind` ([replyTo] mimo kořen vlákna).
 */
internal fun ComposedText.looksLikeLargeEmoji(replyTo: Long?, threadRootId: Long?): Boolean {
    if (replyTo != null && replyTo != threadRootId) return false
    if (formats.any { it.format != TextFormat.CustomEmoji }) return false
    return catalogEmojiCount(text) in 1..MAX_LARGE_EMOJI
}

/**
 * Počet emoji v [text], když v něm mimo emoji z výběru nejsou než mezery; jinak 0. Odstín pleti
 * a výběr varianty (U+FE0F) se při porovnání vynechávají — výběr je má jen v základní podobě.
 * Počítá se nejvýš do `MAX_LARGE_EMOJI + 1`, víc velkých emoji stejně nebude.
 */
internal fun catalogEmojiCount(text: String): Int {
    val normalized = text.withoutEmojiModifiers()
    var position = 0
    var count = 0
    while (position < normalized.length) {
        if (normalized[position].isWhitespace()) {
            position++
            continue
        }
        // Nejdelší shoda: „👨‍👩‍👧" nejsou tři emoji, ale jedno.
        val end = (minOf(normalized.length, position + CatalogEmoji.maxLength) downTo position + 1)
            .firstOrNull { normalized.substring(position, it) in CatalogEmoji.set } ?: return 0
        if (++count > MAX_LARGE_EMOJI) return count
        position = end
    }
    return count
}

private object CatalogEmoji {
    val set: Set<String> = EMOJI_GROUPS.flatMapTo(HashSet()) { group -> group.emojis.map { it.withoutEmojiModifiers() } }
    val maxLength: Int = set.maxOf { it.length }
}

/** Bez výběru varianty (U+FE0F) a odstínů pleti (U+1F3FB–U+1F3FF, v UTF-16 `D83C DFFB–DFFF`). */
private fun String.withoutEmojiModifiers(): String = buildString(length) {
    var i = 0
    val source = this@withoutEmojiModifiers
    while (i < source.length) {
        val c = source[i]
        when {
            c == '️' -> i++
            c == '\uD83C' && i + 1 < source.length && source[i + 1] in '\uDFFB'..'\uDFFF' -> i += 2
            else -> {
                append(c)
                i++
            }
        }
    }
}
