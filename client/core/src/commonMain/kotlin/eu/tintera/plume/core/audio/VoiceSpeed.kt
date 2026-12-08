package eu.tintera.plume.core.audio

/**
 * Rychlost přehrávání hlasovky i videa — telefon, desktop, iOS i televize. Tři hodnoty, ne
 * posuvník — mezi 1,25 a 1,3 nikdo nerozhoduje a ťuknutí na čip (OK na tlačítku Rychlost) musí
 * vždycky někam dojít. Televize měla dřív vlastních pět stupňů (i 1,25× a 0,75×) a po zavření
 * přehrávače začínala znovu od 1×.
 */
enum class VoiceSpeed(val rate: Float) {
    Normal(1f),
    Fast(1.5f),
    Double(2f),
    ;

    /** Další v pořadí; za poslední se vrací na začátek — čip je přepínač, ne nabídka. */
    fun next(): VoiceSpeed = entries[(ordinal + 1) % entries.size]

    companion object {
        /** Uložená hodnota ([name]) zpátky; neznámá nebo chybějící je [Normal]. */
        fun of(name: String?): VoiceSpeed = entries.firstOrNull { it.name == name } ?: Normal
    }
}
