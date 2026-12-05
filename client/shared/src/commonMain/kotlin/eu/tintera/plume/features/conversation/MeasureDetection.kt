package eu.tintera.plume.features.conversation

import eu.tintera.plume.core.ui.foldDiacritics

// --- Jednotky --------------------------------------------------------------------------------

/**
 * Jednotka, kterou umíme převést, a kam: imperiální na metrickou a naopak. [symbol] je, jak se
 * píše za číslo (mezinárodní značky se nepřekládají), [target] cílová jednotka.
 */
enum class MeasureUnit(val symbol: String, val metric: Boolean, private val toTarget: (Double) -> Double, private val targetName: String) {
    Mile("mi", false, { it * 1.609344 }, "Kilometer"),
    MilesPerHour("mph", false, { it * 1.609344 }, "KilometersPerHour"),
    Foot("ft", false, { it * 0.3048 }, "Meter"),
    Inch("in", false, { it * 2.54 }, "Centimeter"),
    Yard("yd", false, { it * 0.9144 }, "Meter"),
    Pound("lb", false, { it * 0.45359237 }, "Kilogram"),
    Ounce("oz", false, { it * 28.349523125 }, "Gram"),
    Gallon("gal", false, { it * 3.785411784 }, "Liter"),
    FluidOunce("fl oz", false, { it * 29.5735295625 }, "Milliliter"),
    Fahrenheit("\u00B0F", false, { (it - 32) * 5 / 9 }, "Celsius"),
    Kilometer("km", true, { it / 1.609344 }, "Mile"),
    KilometersPerHour("km/h", true, { it / 1.609344 }, "MilesPerHour"),
    Meter("m", true, { it / 0.3048 }, "Foot"),
    Centimeter("cm", true, { it / 2.54 }, "Inch"),
    Kilogram("kg", true, { it / 0.45359237 }, "Pound"),
    Gram("g", true, { it / 28.349523125 }, "Ounce"),
    Liter("l", true, { it / 3.785411784 }, "Gallon"),
    Milliliter("ml", true, { it / 29.5735295625 }, "FluidOunce"),
    Celsius("\u00B0C", true, { it * 9 / 5 + 32 }, "Fahrenheit"),
    ;

    /** Kam se převádí. Jménem, protože enum se v konstruktoru na pozdější hodnoty odkázat nemůže. */
    val target: MeasureUnit get() = valueOf(targetName)

    fun convert(value: Double): Double = toTarget(value)
}

internal fun measures(text: String, metric: Boolean): List<ContextFinding.Measure> =
    MEASURE.findAll(text).mapNotNull { match ->
        val unit = unitOf(match.groupValues[3]) ?: return@mapNotNull null
        // Převádí se jen to, co uživatel nepoužívá: Čech nepotřebuje přepočítat kilometry.
        if (unit.metric == metric) return@mapNotNull null
        // „Pounds" ve zprávě o penězích nejsou váha (viz [poundSense]); zkratka „lb" váha je vždy.
        if (unit == MeasureUnit.Pound && match.groupValues[3].lowercase().startsWith("pound") &&
            poundSense(foldDiacritics(text).lowercase()) == PoundSense.Money
        ) {
            return@mapNotNull null
        }
        val number = parseAmount(match.groupValues[2]) ?: return@mapNotNull null
        val value = if (match.groupValues[1].isNotEmpty()) -number else number
        // Záporná čísla dávají smysl jen u teploty („-5 °F").
        if (value < 0 && unit != MeasureUnit.Fahrenheit && unit != MeasureUnit.Celsius) return@mapNotNull null
        ContextFinding.Measure(match.value.trim(), value, unit)
    }.distinctBy { it.unit to it.value }.take(MAX_MEASURES).toList()

/**
 * Číslo (i záporné, kvůli teplotě) a jednotka. Delší jednotky v alternaci napřed, aby „mi"
 * nevyhrálo nad „miles" a „m" nad „mph". Bez `IGNORE_CASE`: „5 G" je síť, ne gramy. Anglické „in"
 * schválně chybí — „2 in 1" palce nejsou; palce jen celým slovem („inch", „palců").
 */
private val MEASURE = Regex(
    "(?<![\\p{L}\\d.,])(-|\u2212)?$MONEY_NUMBER\\s?" +
        "(km/h|kmh|mph|\u00B0\\s?F|\u00B0\\s?C|\u2109|\u2103|miles|mile|mi|feet|foot|ft|inches|inch|palc\\p{L}*|palec|" +
        "yards|yard|yd|pounds|pound|lbs|lb|ounces|ounce|fl\\.?\\s?oz|oz|gallons|gallon|gal|" +
        "km|cm|kg|ml|m|g|l|L|litr\\p{L}*|liters|litres|liter|litre)(?![\\p{L}\\d/])",
)

/**
 * Zápis jednotky ve zprávě → jednotka. Mezery a tečky se zahodí („fl. oz", „° F"), pak se hledá
 * přesně (velké „L" pro litr) a malými; české tvary podle začátku („palců", „litrů").
 */
private fun unitOf(raw: String): MeasureUnit? {
    val key = raw.replace(" ", "").replace(".", "")
    return UNIT_WORDS[key] ?: UNIT_WORDS[key.lowercase()] ?: when {
        key.lowercase().startsWith("palc") -> MeasureUnit.Inch
        key.lowercase().startsWith("litr") -> MeasureUnit.Liter
        else -> null
    }
}
