package eu.tintera.plume.ui.model

/**
 * Název souboru, když o videu něco říká, jinak `null`. Telegram ho u videí většinou nenese,
 * a když ano, bývá vygenerovaný fotoaparátem nebo aplikací (`video.mp4`,
 * `VID_20261129_183512.mp4`, `WhatsApp Video 2026-11-29 at 18.35.12.mp4`, hash) — takový by
 * místo popisku jen překážel. Přípona se odřízne. Ukazuje ho přehrávač místo chybějícího
 * popisku ([videoCaption], [videoTitle]).
 */
fun meaningfulFileName(fileName: String?): String? {
    // Přípon může být víc (Pixel: `PXL_…TS.mp4`); odřízne se každá krátká s písmenem, čas
    // ve jméně („18.35.12") zůstane.
    var base = fileName?.trim().orEmpty()
    while (true) {
        val extension = base.substringAfterLast('.', missingDelimiterValue = "")
        if (extension.length !in 1..4 || extension.none { it.isLetter() } || !extension.all { it.isLetterOrDigit() }) break
        base = base.dropLast(extension.length + 1).trim()
    }
    if (base.isEmpty()) return null
    val rest = GENERATED_PREFIX.replace(base, "")
    // Po odříznutí běžné předpony fotoaparátu nebo aplikace zbyla jen čísla a oddělovače.
    if (rest.none { it.isLetter() }) return null
    // Hash nebo UUID: jen šestnáctkové znaky, dlouhé.
    if (base.length >= 16 && base.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' || it == '-' || it == '_' }) return null
    return base
}

/** Předpony vygenerovaných jmen (fotoaparáty, záznam obrazovky, messengery) i s „at" za datem. */
private val GENERATED_PREFIX = Regex(
    "^(?:vid|img|mov|pxl|dsc|dji|gopr|gx|mvi|clip|video|movie|file|document|untitled|telegram|" +
        "screen[ _-]?recording|screen[ _-]?record|screenrecorder|screen|record|whatsapp video|signal)" +
        "(?:[ _-]?\\d|$|[ _-])|\\bat\\b",
    RegexOption.IGNORE_CASE,
)

/**
 * Název videa v ovládání přehrávače (`VideoFeature.Title`; telefon, desktop i televize):
 * celý popisek, a když chybí, [meaningfulFileName]; prázdný = název se neukazuje.
 */
fun videoCaption(caption: String, fileName: String?): String = caption.ifBlank { meaningfulFileName(fileName).orEmpty() }

/**
 * Název videa jedním řádkem, jak ho ukazuje systémové ovládání (notifikace na telefonu, karta
 * „Právě hraje" na televizi): první neprázdný řádek popisku, bez popisku [meaningfulFileName],
 * jinak `null` (platforma doplní obecné „Video", nebo nechá název prázdný).
 */
fun videoTitle(caption: String, fileName: String?): String? =
    caption.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: meaningfulFileName(fileName)
