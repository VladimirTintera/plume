package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.foldDiacritics

// --- Wi-Fi -----------------------------------------------------------------------------------

internal fun wifi(text: String): ContextFinding.Wifi? {
    WIFI_QR.find(text)?.let { match ->
        val fields = WIFI_FIELD.findAll(match.value.removePrefix("WIFI:")).associate { field ->
            field.groupValues[1].uppercase() to field.groupValues[2].replace(WIFI_UNESCAPE, "$1")
        }
        val ssid = fields["S"]
        val password = fields["P"]
        if (!ssid.isNullOrEmpty() && password != null && password.length in WPA_PASSWORD) {
            return ContextFinding.Wifi(ssid, password)
        }
    }
    val ssid = WIFI_NAME.findAll(text).map { quotedOrBare(it).trimEnd('.', ')', ':') }
        .firstOrNull { it.isNotEmpty() && foldDiacritics(it).lowercase() !in WIFI_NOT_A_NAME } ?: return null
    val password = WIFI_PASSWORD.findAll(text).map { quotedOrBare(it).trimEnd('.', ')') }
        .firstOrNull { it.length in WPA_PASSWORD && it != ssid } ?: return null
    return ContextFinding.Wifi(ssid, password)
}

/** Hodnota v uvozovkách („…", "…"), nebo bez nich do mezery, čárky či středníku. */
private fun quotedOrBare(match: MatchResult): String =
    match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()

// --- Kód rezervace ---------------------------------------------------------------------------

internal fun bookings(text: String): List<ContextFinding.Booking> {
    // Kód je ASCII, takže je v textu bez diakritiky stejný jako v původním (jako u [codes]).
    if ("telegram" in foldDiacritics(text).lowercase()) return emptyList()
    return BOOKING.findAll(foldDiacritics(text))
        .map { it.groupValues[1].trimEnd('.', '-') }
        .filter { value ->
            val alnum = value.filter { it.isLetterOrDigit() }
            if (alnum.all { it.isDigit() }) alnum.length in 6..12 else alnum.length in 5..16
        }
        .distinct()
        .take(MAX_BOOKINGS)
        .map { ContextFinding.Booking(it) }
        .toList()
}

// --- Kód ------------------------------------------------------------------------------------

internal fun codes(text: String, payments: List<ContextFinding.Payment>): List<ContextFinding.Code> {
    val folded = foldDiacritics(text)
    if ("telegram" in folded.lowercase()) return emptyList()
    val symbols = payments.mapNotNull { it.variableSymbol }.toSet()
    return CODE.findAll(folded)
        // Kód je jen z ASCII, takže je v textu bez diakritiky stejný jako v původním.
        .map { it.groupValues[1] }
        .filter { value ->
            val digitsOnly = value.all { it.isDigit() }
            (if (digitsOnly) value.length in 3..8 else value.length in 4..16 && value.any { it.isLetter() }) &&
                value !in symbols
        }
        .distinct()
        .take(MAX_CODES)
        .map { ContextFinding.Code(it) }
        .toList()
}

private val WPA_PASSWORD = 8..63

/** Zápis sítě z QR kódu; pole jsou `T:`, `S:`, `P:`, `H:` oddělená středníkem. */
private val WIFI_QR = Regex("WIFI:(?:[A-Za-z]:(?:\\\\.|[^;\\\\])*;)+;?")
private val WIFI_FIELD = Regex("([A-Za-z]):((?:\\\\.|[^;\\\\])*);")
private val WIFI_UNESCAPE = Regex("\\\\(.)")

/**
 * Název sítě: „Wi-Fi", „WLAN", „SSID", „síť" nebo „network", případně „se jmenuje / je / is",
 * a hodnota. Diakritika je ve třídách znaků escapovaná (`verifyNoHardcodedText`).
 */
private val WIFI_NAME = Regex(
    "(?<![\\p{L}])(?:wi-?fi|wlan|ssid|s[i\u00ed][t\u0165]|network)(?![\\p{L}])" +
        "(?:$WIFI_WORDS_COLON|(?:\\s+(?:se\\s+jmenuje|je|is|name|n[a\u00e1]zev))?\\s*[:=\\-\u2013]?)\\s*$WIFI_VALUE",
    RegexOption.IGNORE_CASE,
)

/** Heslo: „heslo", „password", „pass", „pw", „klíč", případně „k wifi / je / is", a hodnota. */
private val WIFI_PASSWORD = Regex(
    "(?<![\\p{L}])(?:heslo|hesla|password|passwd|pass|pw|kl[i\u00ed][c\u010d])(?![\\p{L}])" +
        "(?:\\s+(?:k|ke|do|na|pro|to|for)\\s+(?:wi-?fi|wlan|s[i\u00ed]ti|s[i\u00ed][t\u0165]))?" +
        "(?:$WIFI_WORDS_COLON|(?:\\s+(?:je|is))?\\s*[:=\\-\u2013]?)\\s*$WIFI_VALUE",
    RegexOption.IGNORE_CASE,
)

/** Slova, která za „wifi" stojí místo názvu („wifi heslo je…", „síť je dole"). */
private val WIFI_NOT_A_NAME = setOf("heslo", "hesla", "password", "pass", "pw", "klic", "je", "is", "k", "na", "nefunguje", "nejde")

/**
 * Kód rezervace: klíčové slovo („rezervace" ve všech tvarech, „booking", „reservation",
 * „confirmation", „PNR", „locator"), nejvýš tři slova („číslo vaší rezervace je") a kód z VELKÝCH
 * písmen a číslic. Velikost písmen ručně ve třídě znaků, ze stejného důvodu jako u [CODE].
 */
private val BOOKING = Regex(
    "(?<![\\p{L}])(?:[Rr]ezervac\\p{L}*|REZERVAC\\p{L}*|[Bb]ooking|BOOKING|[Rr]eservation|RESERVATION|" +
        "[Cc]onfirmation|CONFIRMATION|PNR|[Ll]ocator)(?![\\p{L}])" +
        "(?:\\s+[\\p{L}.]+){0,3}?\\s*[:#=\\-\u2013]?\\s*[\"\u201e]?([A-Z0-9][A-Z0-9.\\-]{4,15})(?![\\p{L}\\d])",
)

/**
 * Klíčové slovo, nejvýš tři slova mezi ním a kódem („slevový kód na první nákup: LETO20") a kód
 * z VELKÝCH písmen a číslic. Velikost písmen se hlídá ve třídě znaků, ne příznakem: s
 * `IGNORE_CASE` by kódem bylo i „na" a regulár by se k delší variantě už nevrátil (jako u Wi-Fi).
 * Hledá se v textu bez diakritiky, takže „kód" je „kod".
 */
private val CODE = Regex(
    "(?<![\\p{L}])(?:[Kk]od\\p{L}*|KOD\\p{L}*|[Cc]ode|CODE|[Vv]oucher\\p{L}*|[Pp]romo\\p{L}*|[Kk]upon\\p{L}*|[Cc]oupon|PIN|OTP)" +
        "(?![\\p{L}])(?:\\s+[\\p{L}]+){0,3}?\\s*[:=\\-\u2013]?\\s*[\"\u201e]?([A-Z0-9][A-Z0-9\\-]{2,15})(?![\\p{L}\\d\\-])",
)
