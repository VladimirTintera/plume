package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.telegram.MessageEntity
import eu.tintera.plume.core.telegram.MessageEntityType
import eu.tintera.plume.core.ui.foldDiacritics

// --- Adresa ----------------------------------------------------------------------------------

/**
 * Adresy ze zprávy. Hledá se v textu bez diakritiky ([foldDiacritics] délku ani velikost písmen
 * nemění), takže klíčová slova jdou psát bez háčků; vrací se ale úsek PŮVODNÍHO textu.
 */
internal fun addresses(text: String): List<ContextFinding.Address> {
    val folded = foldDiacritics(text)
    // Jednoslovná ulice: se znakem ulice (koncovka, klíčové slovo, předložka) je „silná",
    // jen s PSČ „slabá" — tu přebije dvouslovná ulice, které je kusem („Karla [Englise 3, …]").
    val czech = CZECH_ADDRESS.findAll(folded).mapNotNull { match ->
        val hasPostal = match.groups[POSTAL_GROUP] != null
        val keyword = match.groups[KEYWORD_GROUP] != null || match.groups[PREPOSITION_GROUP] != null
        val street = match.groups[STREET_GROUP]?.value.orEmpty().lowercase()
        val strong = keyword || STREET_SUFFIXES.any { street.endsWith(it) }
        match.takeIf { strong || hasPostal }?.let { it to strong }
    }.toList()
    // Dvouslovná ulice („Karla Englise 3") jen s PSČ a se jménem ve 2. pádě vpředu; silná
    // jednoslovná adresa ve stejném místě („Sraz Vinohradska 12, …") má přednost.
    val twoWords = CZECH_ADDRESS_TWO_WORDS.findAll(folded).filter { match ->
        val first = match.groups[FIRST_WORD_GROUP]?.value.orEmpty().lowercase()
        (first.endsWith('.') || first.last() in GENITIVE_ENDINGS) &&
            czech.none { (single, strong) -> strong && single.range.overlaps(match.range) }
    }.toList()
    val singles = czech.filter { (single, strong) -> strong || twoWords.none { it.range.overlaps(single.range) } }
        .map { it.first }
    val english = ENGLISH_ADDRESS.findAll(folded)
    return (singles + twoWords + english)
        .map { ContextFinding.Address(text.substring(it.range).trimEnd(',', '.', ' ')) }
        .distinctBy { it.text }
        .take(MAX_ADDRESSES)
        .toList()
}

// --- Kontakt ---------------------------------------------------------------------------------

/** Telefon nebo e-mail ve zprávě: kde začíná a jak ho psal pisatel. */
private class Reachable(val start: Int, val value: String, val isPhone: Boolean)

/**
 * Kontakty ze zprávy. Jeden telefon a nejvýš jeden e-mail jsou JEDEN kontakt (vizitka „Jan Novák,
 * 602 123 456, jan@firma.cz"); víc telefonů je víc kontaktů, každý se jménem u sebe.
 */
internal fun contacts(
    text: String,
    entities: List<MessageEntity>,
    payments: List<ContextFinding.Payment>,
): List<ContextFinding.Contact> {
    // Číslo účtu i variabilní symbol mívají devět číslic jako telefon.
    val accountDigits = payments.flatMap { listOfNotNull(it.iban.filter(Char::isDigit), it.variableSymbol) }
    val found = buildList {
        entities.forEach { entity ->
            val url = (entity.type as? MessageEntityType.Link)?.url ?: return@forEach
            val start = entity.offset.coerceIn(0, text.length)
            when {
                url.startsWith("tel:") -> add(Reachable(start, url.removePrefix("tel:"), isPhone = true))
                url.startsWith("mailto:") -> add(Reachable(start, url.removePrefix("mailto:"), isPhone = false))
            }
        }
        // Kde Telegram číslo nevyznačil (odesílaná zpráva, starší klient), poslouží regulár.
        PHONE.findAll(text).forEach { add(Reachable(it.range.first, it.value, isPhone = true)) }
        EMAIL.findAll(text).forEach { add(Reachable(it.range.first, it.value, isPhone = false)) }
    }
        .filterNot { it.isPhone && accountDigits.any { account -> it.value.filter(Char::isDigit) in account } }
        .filter { !it.isPhone || it.value.count(Char::isDigit) in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS }
        .distinctBy { if (it.isPhone) it.value.filter(Char::isDigit).takeLast(9) else it.value.lowercase() }
        .sortedBy { it.start }

    val phones = found.filter { it.isPhone }
    val emails = found.filterNot { it.isPhone }
    if (phones.size <= 1 && emails.size <= 1) {
        val first = phones.firstOrNull() ?: emails.firstOrNull() ?: return emptyList()
        return listOf(ContextFinding.Contact(nameBefore(text, first.start), phones.firstOrNull()?.value, emails.firstOrNull()?.value))
    }
    return found.take(MAX_CONTACTS).map {
        ContextFinding.Contact(nameBefore(text, it.start), phone = it.value.takeIf { _ -> it.isPhone }, email = it.value.takeUnless { _ -> it.isPhone })
    }
}

/**
 * Jméno těsně před číslem, jen v jasné stavbě: dvě slova velkým písmenem a za nimi oddělovač
 * nebo „tel." („Jan Novák: 602…", „Jan Novák, tel. 602…", „Jan Novák (602…"). Bez oddělovače
 * by se jménem stalo „Zavolej Petrovi 602…".
 */
private fun nameBefore(text: String, start: Int): String? =
    NAME_BEFORE.find(text.substring(0, start))?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }

/**
 * Česká adresa: [klíčové slovo] [předložka] Ulice číslo, [PSČ] Město. Ulice je JEDNO slovo
 * velkým písmenem (s předložkou nebo klíčovým slovem před ním) — víc slov by spolklo i slovo
 * před ulicí („Sraz Vinohradska 12"). Víceslovné ulice („Karla Englise 3") tak nenajde; radši nic.
 */
private val CZECH_ADDRESS = Regex(
    "(?<![\\p{L}\\d])" +
        // Velikost písmen ručně, ne `(?i:…)`: vložené příznaky regexů nejsou na všech platformách stejné.
        "(?<keyword>(?:[Uu]l\\.|[Uu]lice|[Nn]am\\.|[Nn]amesti|[Tt]r\\.|[Tt]rida|[Nn]abr\\.|[Nn]abrezi)\\s+)?" +
        "(?<preposition>(?:[Nn]a|[Nn]ad|[Pp]od|[Uu]|[Vv]|[Vv]e|[Zz]a|[Pp]red|[Kk])\\s+)?" +
        "(?<street>$CAP_WORD)\\s+\\d{1,5}(?:/\\d{1,5})?[a-zA-Z]?,\\s*" +
        "(?:(?<postal>\\d{3}\\s?\\d{2})\\s+)?$CITY",
)

/**
 * Česká adresa s DVOUSLOVNOU ulicí („Karla Englise 3, 150 00 Praha 5", „Kpt. Jarose 7, 602 00
 * Brno"). Jen s PSČ — bez něj by dvě slova velkým písmenem před číslem byla skoro cokoli —
 * a první slovo musí vypadat jako jméno ve 2. pádě nebo zkratka s tečkou (viz [addresses]).
 * Tři a víc slov („Dr. Zikmunda Wintra") se nehledá: spolklo by i slovo před ulicí.
 */
private val CZECH_ADDRESS_TWO_WORDS = Regex(
    "(?<![\\p{L}\\d.])" +
        "(?<first>$CAP_WORD|\\p{Lu}\\p{Ll}{1,3}\\.)\\s+$CAP_WORD\\s+\\d{1,5}(?:/\\d{1,5})?[a-zA-Z]?,\\s*" +
        "\\d{3}\\s?\\d{2}\\s+$CITY",
)

private const val FIRST_WORD_GROUP = "first"

private fun IntRange.overlaps(other: IntRange): Boolean = first <= other.last && other.first <= last

/** Koncovky jména ve 2. pádě, kterým začíná víceslovná ulice (Karla, Boženy, Marie, Jiri…). */
private val GENITIVE_ENDINGS = setOf('a', 'y', 'e', 'i')

private const val KEYWORD_GROUP = "keyword"
private const val PREPOSITION_GROUP = "preposition"
private const val STREET_GROUP = "street"
private const val POSTAL_GROUP = "postal"

/** Koncovky, podle kterých slovo vypadá jako název ulice (Vinohradska, Palackeho, Karlova…). */
private val STREET_SUFFIXES = listOf("ska", "cka", "ova", "ovo", "ni", "eho", "ych", "ich", "ske", "strasse")

/** Anglická adresa: číslo, jedno až tři slova a druh ulice („221B Baker Street, London"). */
private val ENGLISH_ADDRESS = Regex(
    "(?<![\\p{L}\\d])\\d{1,5}[A-Za-z]?\\s+(?:\\p{Lu}[\\p{L}'\\-]*\\s+){1,3}" +
        "(?:Street|St|Road|Rd|Avenue|Ave|Lane|Ln|Boulevard|Blvd|Drive|Square|Sq|Place|Way|Court|Terrace|Crescent|Close)\\.?" +
        "(?![\\p{L}])(?:,\\s*$CAP_WORD(?:\\s$CAP_WORD)?)?",
)

/** Mezinárodní číslo („+420 602 123 456") nebo české devítimístné („602 123 456", začíná 2–9). */
private val PHONE = Regex(
    // Písmeno těsně u čísla znamená kód (zásilka „RR223456785CZ"), ne telefon.
    "(?<![\\p{L}\\d+/\\-])(?:\\+\\d{1,3}(?:[ \\u00A0-]?\\d{2,4}){2,5}|[2-9]\\d{2}[ \\u00A0]?\\d{3}[ \\u00A0]?\\d{3})(?![\\p{L}\\d/])",
)

private val EMAIL = Regex("(?<![\\w.+-])[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+(?![\\w-])")

/** Dvě slova jména a za nimi oddělovač nebo „tel." — na KONCI textu před číslem. */
private val NAME_BEFORE = Regex(
    "(\\p{Lu}\\p{Ll}+)\\s+(\\p{Lu}\\p{Ll}+)\\s*(?:[,:(\\-\\u2013]\\s*(?:(?:tel|mob|mobil|telefon|phone)\\.?:?\\s*)?|(?:tel|mob|mobil|telefon|phone)\\.?:?\\s*)$",
)
