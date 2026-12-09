package eu.tintera.plume.ui.model

/**
 * Do kolika milisekund přehrávání vede „předchozí" na předchozí položku; později na začátek
 * hrající. Hodnota Media3 (`maxSeekToPreviousPosition`), kterou má telefon na Androidu
 * z `MediaSession` sám — iOS (ovládání na zamčené obrazovce) a televize (hudba i video) ji
 * dřív měly každá jako vlastní konstantu.
 */
const val MAX_SEEK_TO_PREVIOUS_MS = 3_000L

/**
 * Má „předchozí" vrátit hrající položku na začátek, místo skoku na předchozí? Ano, když hraje
 * déle než [MAX_SEEK_TO_PREVIOUS_MS], nebo když předchozí není ([hasPrevious]).
 */
fun restartsInsteadOfPrevious(positionMs: Long, hasPrevious: Boolean): Boolean =
    !hasPrevious || positionMs > MAX_SEEK_TO_PREVIOUS_MS
