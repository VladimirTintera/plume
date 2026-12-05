package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.foldDiacritics

// --- Účet ------------------------------------------------------------------------------------

internal fun payments(text: String): List<ContextFinding.Payment> {
    val accounts = (czechAccounts(text) + ibans(text)).distinctBy { it.iban }.take(MAX_ACCOUNTS)
    if (accounts.isEmpty()) return emptyList()
    // Částka a symbol patří k účtu, jen když je účet jediný — u dvou by se nevědělo, ke kterému.
    if (accounts.size > 1) return accounts
    val amount = amount(text)
    return listOf(
        accounts.single().copy(
            amount = amount?.first,
            currency = amount?.second,
            variableSymbol = variableSymbol(text),
        ),
    )
}

private fun czechAccounts(text: String): List<ContextFinding.Payment> = CZECH_ACCOUNT.findAll(text).mapNotNull { match ->
    val prefix = match.groupValues[1]
    val number = match.groupValues[2]
    val bank = match.groupValues[3]
    if (bank !in BANK_CODES || !mod11(prefix.padStart(6, '0')) || !mod11(number.padStart(10, '0'))) return@mapNotNull null
    // Číslo z jedné nenulové číslice by kontrolou prošlo, účet to ale není.
    if (number.count { it != '0' } < 2) return@mapNotNull null
    ContextFinding.Payment(
        iban = czechIban(prefix, number, bank),
        account = (if (prefix.isNotEmpty()) "$prefix-" else "") + "$number/$bank",
    )
}.toList()

private fun ibans(text: String): List<ContextFinding.Payment> = IBAN.findAll(text).mapNotNull { match ->
    val compact = match.value.filterNot { it.isWhitespace() }
    // Regulár může spolknout i slovo za IBANem („… 5399 PROSIM"); zkouší se postupně kratší.
    (compact.length downTo MIN_IBAN).firstNotNullOfOrNull { length ->
        compact.take(length).takeIf { ibanValid(it) }
    }?.let { iban -> ContextFinding.Payment(iban = iban, account = iban.chunked(4).joinToString(" ")) }
}.toList()

/** Vážený součet číslic českého účtu (vyhláška ČNB): musí být dělitelný jedenácti. */
private fun mod11(digits: String): Boolean {
    val weights = ACCOUNT_WEIGHTS.takeLast(digits.length)
    return digits.mapIndexed { index, digit -> digit.digitToInt() * weights[index] }.sum() % 11 == 0
}

/** České číslo účtu jako IBAN: `CZkk` + kód banky + předčíslí (6) + číslo (10). */
internal fun czechIban(prefix: String, number: String, bank: String): String {
    val bban = bank + prefix.padStart(6, '0') + number.padStart(10, '0')
    val check = 98 - mod97(bban + "CZ00")
    return "CZ" + check.toString().padStart(2, '0') + bban
}

internal fun ibanValid(iban: String): Boolean =
    iban.length in MIN_IBAN..MAX_IBAN && iban.all { it.isLetterOrDigit() } &&
        mod97(iban.drop(4) + iban.take(4)) == 1

/** Zbytek po dělení 97 čísla, kde písmena znamenají 10–35 (ISO 13616). */
private fun mod97(value: String): Int = value.fold(0) { rest, char ->
    val digits = if (char.isDigit()) char.digitToInt().toString() else (char.uppercaseChar() - 'A' + 10).toString()
    digits.fold(rest) { acc, digit -> (acc * 10 + digit.digitToInt()) % 97 }
}

/** Částka a měna, když je ve zprávě právě jedna. */
private fun amount(text: String): Pair<String, String>? {
    val found = buildSet {
        AMOUNT_AFTER.findAll(text).forEach { match ->
            val currency = if (match.groupValues[4].lowercase().let { it == "eur" || it == "€" }) "EUR" else "CZK"
            add(normalizeAmount(match.groupValues[1], match.groupValues[2].ifEmpty { match.groupValues[3] }) to currency)
        }
        EURO_BEFORE.findAll(text).forEach { match ->
            add(normalizeAmount(match.groupValues[1], match.groupValues[2].ifEmpty { match.groupValues[3] }) to "EUR")
        }
    }
    return found.singleOrNull()
}

private fun normalizeAmount(whole: String, fraction: String): String =
    whole.filter { it.isDigit() }.trimStart('0').ifEmpty { "0" } + "." + fraction.padEnd(2, '0')

private fun variableSymbol(text: String): String? =
    VARIABLE_SYMBOL.findAll(foldDiacritics(text).lowercase()).map { it.groupValues[1] }.distinct().singleOrNull()

/**
 * „1 250 Kč", „1.250,50 CZK", „250,- Kč", „30 EUR", „12.50 €". Tisíce mezerou nebo tečkou.
 * „Kč" je escapované (`\u010d`): je to data pro regulár, a kontrola textu v kódu
 * (`verifyNoHardcodedText`) diakritiku mimo komentáře nepustí — stejně jako u `SearchHighlight`.
 */
private val AMOUNT_AFTER = Regex(
    "(?<![\\d.,])(\\d{1,3}(?:[ \\u00A0.]\\d{3})+|\\d+)(?:,(\\d{1,2})|\\.(\\d{1,2}))?(?:,-|,–)?\\s?(K\u010d|Kc|CZK|korun\\p{L}*|EUR|€)(?![\\p{L}])",
    RegexOption.IGNORE_CASE,
)
private val EURO_BEFORE = Regex("€\\s?(\\d{1,3}(?:[ \\u00A0,]\\d{3})+|\\d+)(?:,(\\d{1,2})|\\.(\\d{1,2}))?(?![\\d])")

/** „VS: 123", „v. s. 123", „variabilní symbol 123" — v textu bez diakritiky a malými písmeny. */
private val VARIABLE_SYMBOL = Regex(
    "(?<![\\p{L}])(?:vs|v\\.\\s?s\\.|variabilni symbol|var\\.\\s?symbol|variable symbol)\\s*[:.=]?\\s*(\\d{1,10})(?!\\d)",
)
