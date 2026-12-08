package eu.tintera.plume.core.telegram

/**
 * Rozepsané slovo za spouštěcím znakem u kurzoru: `ahoj @ja|` → znak na pozici [start], dotaz
 * „ja". Totéž pro zmínku (`@`), hashtag (`#`) i textovou zkratku (`/`); napovězená položka
 * nahradí text od [start] po kurzor ([replaceTriggerWord]).
 */
data class TriggerWord(val start: Int, val query: String)

/**
 * [TriggerWord] u kurzoru, nebo `null`, když se u něj nic nepíše.
 *
 * Pravidla jsou pro všechny tři stejná, proto jedna funkce: [trigger] na začátku textu nebo po
 * mezeře / zalomení („jana@firma.cz", „C#" ani cesta „a/b" nic nespustí), mezi ním a kurzorem
 * jen písmena (i s diakritikou), číslice a podtržítko — po mezeře už uživatel píše větu dál.
 * Samotný spouštěcí znak je dotaz taky (prázdný), delší než [maxLength] už ne.
 */
fun triggerWordAt(text: String, cursor: Int, trigger: Char, maxLength: Int): TriggerWord? {
    if (cursor < 1 || cursor > text.length) return null
    var at = cursor - 1
    while (at >= 0 && text[at].isTriggerWordChar()) at--
    if (at < 0 || text[at] != trigger) return null
    if (at > 0 && !text[at - 1].isWhitespace()) return null
    val query = text.substring(at + 1, cursor)
    if (query.length > maxLength) return null
    return TriggerWord(at, query)
}

/**
 * Text pole po výběru z napovídání a kam patří kurzor: úsek od spouštěcího znaku po kurzor
 * nahradí [inserted].
 *
 * S [spaceAfter] přijde za vložený text mezera, ať se dá psát dál (zmínka, hashtag); mezera,
 * která za kurzorem už je, se nezdvojuje a kurzor skončí za ní. Zkratka mezeru nechce — bývá
 * to celá věta nebo adresa, ne slovo.
 */
fun replaceTriggerWord(
    text: String,
    cursor: Int,
    word: TriggerWord,
    inserted: String,
    spaceAfter: Boolean,
): Pair<String, Int> {
    val rest = text.substring(cursor)
    if (!spaceAfter) return text.substring(0, word.start) + inserted + rest to word.start + inserted.length
    val separator = if (rest.startsWith(" ")) "" else " "
    return text.substring(0, word.start) + inserted + separator + rest to word.start + inserted.length + 1
}

/** Znak slova za spouštěcím znakem: písmeno (i s diakritikou), číslice, podtržítko. */
fun Char.isTriggerWordChar(): Boolean = isLetterOrDigit() || this == '_'
