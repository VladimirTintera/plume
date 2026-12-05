package eu.tintera.plume.features.conversation

// --- Zásilka ---------------------------------------------------------------------------------

internal fun parcels(text: String): List<ContextFinding.Parcel> = buildList {
    S10.findAll(text).forEach { match ->
        val digits = match.groupValues[2]
        if (!s10Valid(digits)) return@forEach
        val country = match.groupValues[3]
        val carrier = if (country == "CZ") ParcelCarrier.CzechPost else ParcelCarrier.International
        add(ContextFinding.Parcel(carrier, match.value))
    }
    PACKETA.findAll(text).forEach { match ->
        add(ContextFinding.Parcel(ParcelCarrier.Packeta, "Z" + match.groupValues.drop(1).joinToString("")))
    }
    // PPL a DPD jsou holé číslice bez kontrolní číslice — jen se jménem dopravce poblíž.
    CARRIER_NUMBER.findAll(text).forEach { match ->
        val (carrier, name) = when (match.value.length) {
            PPL_DIGITS -> ParcelCarrier.Ppl to PPL
            DPD_DIGITS -> ParcelCarrier.Dpd to DPD
            else -> return@forEach
        }
        val near = name.findAll(text).any { word ->
            word.range.first - match.range.last <= CARRIER_WINDOW && match.range.first - word.range.last <= CARRIER_WINDOW
        }
        if (near) add(ContextFinding.Parcel(carrier, match.value))
    }
}.distinctBy { it.number }.take(MAX_PARCELS)

/** Kontrolní číslice S10 (UPU): váhy 8 6 4 2 3 5 9 7, 11 − zbytek; 10 → 0, 11 → 5. */
internal fun s10Valid(digits: String): Boolean {
    if (digits.length != 9) return false
    val sum = digits.take(8).mapIndexed { index, digit -> digit.digitToInt() * S10_WEIGHTS[index] }.sum()
    val check = when (val raw = 11 - sum % 11) {
        10 -> 0
        11 -> 5
        else -> raw
    }
    return digits.last().digitToInt() == check
}
