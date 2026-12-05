package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.foldDiacritics

// --- Cizí měna -------------------------------------------------------------------------------

internal fun money(text: String, homeCurrency: String?): List<ContextFinding.Money> {
    val yen = yenSense(foldDiacritics(text).lowercase())
    val prefixed = MONEY_BEFORE.findAll(text).flatMap { match ->
        val amount = parseAmount(match.groupValues[2]) ?: return@flatMap emptySequence()
        moneyOf(match.value.trim(), amount, match.groupValues[1].trim(), yen)
    }
    val suffixed = MONEY_AFTER.findAll(text).flatMap { match ->
        val amount = parseAmount(match.groupValues[1]) ?: return@flatMap emptySequence()
        moneyOf(match.value.trim(), amount, match.groupValues[2], yen)
    }
    return (prefixed + suffixed + moneyInWords(text))
        .filter { it.currency != homeCurrency && it.amount > 0 }
        .distinctBy { it.currency to it.amount }
        .take(MAX_MONEY)
        .toList()
}

/**
 * Částka podle značky nebo kódu. `¥` rozhodne okolí zprávy ([yenSense]); když nerozhodne, jsou
 * to DVĚ možnosti — jen i jüan, obě s [ContextFinding.Money.assumed].
 */
private fun moneyOf(shown: String, amount: Double, unit: String, yen: Set<String>): Sequence<ContextFinding.Money> {
    if (unit == "\u00A5") {
        return yen.asSequence().map { ContextFinding.Money(shown, amount, it, assumed = yen.size > 1) }
    }
    val currency = CURRENCY_SYMBOLS[unit] ?: CURRENCY_WORDS[unit.lowercase()] ?: unit.takeIf { it in CURRENCY_CODES }
        ?: return emptySequence()
    return sequenceOf(ContextFinding.Money(shown, amount, currency))
}

/**
 * Jeny, nebo jüany? Podle zmínky o Japonsku, nebo o Číně, v textu bez diakritiky malými.
 * Bez zmínky (nebo s oběma) obojí.
 */
private fun yenSense(folded: String): Set<String> {
    val words = WORD.findAll(folded).map { it.value }.toList()
    val japan = words.any { word -> JAPAN_STEMS.any { word.startsWith(it) } }
    val china = words.any { word -> CHINA_STEMS.any { word.startsWith(it) } }
    return when {
        japan && !china -> setOf("JPY")
        china && !japan -> setOf("CNY")
        else -> linkedSetOf("JPY", "CNY")
    }
}

/**
 * „Pounds" jsou libry, nebo váha? Podle slov o penězích a o váze, v textu bez diakritiky malými.
 * Bez nich (nebo s oběma) obojí — sheet nabídne převod váhy i měny.
 */
internal enum class PoundSense { Money, Weight, Both }

internal fun poundSense(folded: String): PoundSense {
    val words = WORD.findAll(folded).map { it.value }.toList()
    val money = "\u00A3" in folded || words.any { word -> MONEY_CONTEXT_STEMS.any { word.startsWith(it) } }
    val weight = words.any { word -> WEIGHT_CONTEXT_STEMS.any { word.startsWith(it) } }
    return when {
        money && !weight -> PoundSense.Money
        weight && !money -> PoundSense.Weight
        else -> PoundSense.Both
    }
}

/**
 * Částka s měnou SLOVY: číslo a za ním nejvýš tři slova — řád („1,5 milionu dolarů"), přívlastek
 * („švédských korun", „kanadských dolarů") a měna. Hledá se v textu bez diakritiky malými, ven
 * jde úsek původního textu (délka se nemění).
 *
 * Vynechané je, co je dvojznačné: samotné „jen" (= pouze) a anglické „pounds" (spíš váha, převádí
 * se jako jednotka). Řád se musí počítat — bez něj by „1,5 milionu dolarů" bylo 1,50 USD.
 */
private fun moneyInWords(text: String): List<ContextFinding.Money> {
    val folded = foldDiacritics(text).lowercase()
    val pounds = poundSense(folded)
    return MONEY_WORDS.findAll(folded).mapNotNull { match ->
        val number = parseAmount(match.groupValues[1]) ?: return@mapNotNull null
        val words = WORD_WITH_DOT.findAll(match.groupValues[2]).toList()
        var index = 0
        val scale = words.getOrNull(index)?.let { scaleOf(it.value) }?.also { index++ } ?: 1.0
        var adjective: String? = null
        var currency = words.getOrNull(index)?.let { currencyWordOf(it.value) }
        if (currency == null) {
            adjective = words.getOrNull(index)?.value
            index++
            currency = words.getOrNull(index)?.let { currencyWordOf(it.value) } ?: return@mapNotNull null
        }
        val code = adjective?.let { adjectiveCurrency(currency, it) } ?: currency
        // Anglické „pounds" jsou peníze jen tam, kde zpráva o váze nemluví (viz [poundSense]).
        val englishPound = words[index].value.startsWith("pound")
        if (englishPound && pounds == PoundSense.Weight) return@mapNotNull null
        // Konec úseku = konec slova s měnou; slova jsou na konci nálezu, hned za číslem.
        val wordsStart = match.range.last + 1 - match.groupValues[2].length
        val end = wordsStart + words[index].range.last + 1
        ContextFinding.Money(
            text.substring(match.range.first, end).trim(),
            number * scale,
            code,
            assumed = englishPound && pounds == PoundSense.Both,
        )
    }.toList()
}

private fun scaleOf(word: String): Double? = when {
    word == "tis" || word == "tis." || word.startsWith("tisic") || word == "thousand" -> 1e3
    word == "mil" || word == "mil." || word.startsWith("milion") || word == "million" || word == "millions" -> 1e6
    word.startsWith("miliard") || word == "billion" || word == "billions" -> 1e9
    else -> null
}

/** Měna podle slova (bez diakritiky, malými). Česky podle začátku slova kvůli skloňování. */
private fun currencyWordOf(word: String): String? = CURRENCY_WORD_EXACT[word]
    ?: CURRENCY_WORD_STEMS.entries.firstOrNull { (stem, _) -> word.startsWith(stem) }?.value

/** Přívlastek, který z obecné měny dělá jinou: „kanadských dolarů" = CAD, „švédských korun" = SEK. */
private fun adjectiveCurrency(currency: String, adjective: String): String? = when (currency) {
    "USD" -> when {
        adjective.startsWith("kanad") || adjective.startsWith("canad") -> "CAD"
        adjective.startsWith("austral") -> "AUD"
        adjective.startsWith("novozeland") -> "NZD"
        adjective.startsWith("singapur") || adjective.startsWith("singapor") -> "SGD"
        adjective.startsWith("hongkong") -> "HKD"
        else -> null
    }
    "CZK" -> when {
        adjective.startsWith("svedsk") || adjective.startsWith("swedish") -> "SEK"
        adjective.startsWith("norsk") || adjective.startsWith("norwegian") -> "NOK"
        adjective.startsWith("dansk") || adjective.startsWith("danish") -> "DKK"
        adjective.startsWith("islandsk") || adjective.startsWith("icelandic") -> "ISK"
        else -> null
    }
    else -> null
}

/**
 * Číslo, jak ho píšou různé jazyky: „1 250,50", „1.250,50", „1,250.50", „12,5". Poslední
 * oddělovač s jednou nebo dvěma číslicemi za sebou je desetinný, ostatní oddělují tisíce
 * („1,250" je tisíc dvě stě padesát, ne jedna celá dvě).
 */
internal fun parseAmount(raw: String): Double? {
    val compact = raw.filterNot { it == ' ' || it == '\u00A0' || it == '\u202F' }
    val separator = maxOf(compact.lastIndexOf('.'), compact.lastIndexOf(','))
    val decimals = if (separator >= 0) compact.length - separator - 1 else 0
    val (whole, fraction) = if (separator >= 0 && decimals in 1..2) {
        compact.substring(0, separator).filter(Char::isDigit) to compact.substring(separator + 1)
    } else {
        compact.filter(Char::isDigit) to ""
    }
    if (whole.isEmpty()) return null
    return "$whole.${fraction.ifEmpty { "0" }}".toDoubleOrNull()
}

/** Značka před číslem: „€120", „$ 45", „£9.99". */
private val MONEY_BEFORE = Regex("(?<![\\p{L}\\d])(€|\\$|£|\u00A5|CN\u00A5|JP\u00A5|RMB\\s?)\\s?$MONEY_NUMBER(?![\\d])")

/**
 * Značka nebo kód za číslem: „120 €", „300 PLN", „2 500 Ft", „15 eur". Bez `IGNORE_CASE`:
 * „5 ft" jsou stopy, ne forinty, a kódy ISO se píšou velkými.
 */
private val MONEY_AFTER = Regex(
    "(?<![\\p{L}\\d.,])$MONEY_NUMBER\\s?(?:,-\\s?)?" +
        "(€|\\$|£|\u00A5|\u5143|\u5186|K\u010d|z\u0142|Ft|[Ee]ur[oa]?|EUR|[A-Z]{3})(?![\\p{L}])",
)

private val CURRENCY_SYMBOLS = mapOf(
    "€" to "EUR", "$" to "USD", "£" to "GBP", "K\u010d" to "CZK", "z\u0142" to "PLN", "Ft" to "HUF",
    // Jen jednoznačné značky: 元 je jüan, 円 jen, CN¥ / JP¥ / RMB podle předpony. Holé ¥ viz [yenSense].
    "\u5143" to "CNY", "\u5186" to "JPY", "CN\u00A5" to "CNY", "JP\u00A5" to "JPY", "RMB" to "CNY",
)

/** Zmínky o Japonsku a Číně pro `¥` (bez diakritiky, malými, začátek slova). */
private val JAPAN_STEMS = listOf("japon", "japan", "toki", "tokyo", "osak", "kjot", "kyoto", "jenu", "jeny", "yen")
private val CHINA_STEMS = listOf("cina", "ciny", "cine", "cinu", "cinsk", "china", "chines", "peking", "beijing", "sanghaj", "shanghai", "juan", "yuan", "rmb", "renminbi")

/** Slova o penězích a o váze, která rozhodnou, co jsou „pounds" (bez diakritiky, malými, začátek slova). */
private val MONEY_CONTEXT_STEMS = listOf(
    "cost", "price", "pay", "paid", "spent", "spend", "earn", "salary", "rent", "worth", "buy", "bought",
    "sell", "sold", "ticket", "fee", "budget", "cash", "owe", "charge", "bill", "sterling", "quid",
    "stoj", "cen", "zaplat", "plat", "kup", "prodal", "najem", "vydel", "dluz", "listek",
)
private val WEIGHT_CONTEXT_STEMS = listOf(
    "weigh", "weight", "heavy", "flour", "sugar", "butter", "meat", "lost", "gained", "gain", "lose",
    "vah", "vaz", "tezk", "hubn", "pribral", "zhubl", "mouk", "cukr", "maso",
)

private val CURRENCY_WORDS = mapOf("eur" to "EUR", "euro" to "EUR", "eura" to "EUR")

/** Číslo a za ním nejvýš tři slova (řád, přívlastek, měna) — v textu bez diakritiky malými. */
private val MONEY_WORDS = Regex("(?<![\\p{L}\\d.,])$MONEY_NUMBER((?:\\s+[\\p{L}.]+){1,3})")
private val WORD_WITH_DOT = Regex("[\\p{L}]+\\.?")

/** Měny slovy podle začátku slova (dolarů, liber, zlotých, forintů, franků…). */
private val CURRENCY_WORD_STEMS: Map<String, String> = linkedMapOf(
    "dolar" to "USD", "dollar" to "USD", "bucks" to "USD", "eur" to "EUR", "libr" to "GBP", "liber" to "GBP",
    "pound" to "GBP", "quid" to "GBP",
    "sterling" to "GBP", "frank" to "CHF", "franc" to "CHF", "zlot" to "PLN", "forint" to "HUF", "korun" to "CZK",
    "juan" to "CNY", "yuan" to "CNY", "rupi" to "INR", "rupee" to "INR", "baht" to "THB",
)

/** Krátká slova jen celými tvary: „jen" samo je „pouze", „lir" by chytilo i jiná slova. */
private val CURRENCY_WORD_EXACT: Map<String, String> = mapOf(
    "jenu" to "JPY", "jeny" to "JPY", "jenech" to "JPY", "yen" to "JPY",
    "lira" to "TRY", "lir" to "TRY", "liry" to "TRY", "lire" to "TRY", "lirach" to "TRY",
    "koruna" to "CZK", "koruny" to "CZK",
)

/**
 * Kódy, které se převádějí: měny z lístku ČNB. Kód mimo seznam („ABC") měnou není — tři velká
 * písmena za číslem bývají i zkratky („5 GB" ne, ale „10 SMS" ano).
 */
private val CURRENCY_CODES = setOf(
    "EUR", "USD", "GBP", "CHF", "PLN", "HUF", "CZK", "JPY", "CAD", "AUD", "SEK", "NOK", "DKK",
    "CNY", "TRY", "RON", "BGN", "ISK", "ILS", "INR", "KRW", "MXN", "NZD", "SGD", "ZAR", "THB",
    "BRL", "HKD", "IDR", "MYR", "PHP",
)
