package eu.tintera.plume.gradle

import org.gradle.api.tasks.TaskAction

/**
 * Funkce nemá víc než [MAX_PARAMETERS] parametrů; co jde nad to, patří do skupin (pravidlo
 * „Parametry funkce se nepřidávají donekonečna" v CLAUDE.md).
 *
 * `MessageInput` dorostl na 79 parametrů, `VideoPage` na 38, `ViewerContent` na 33 — každý
 * přidal „jen jeden" a nikdo si toho nevšiml, dokud se to nemuselo uklízet naráz (#1069). Práh
 * je o kus nad tím, co mají komponenty M3 (`OutlinedTextField` a obal `FormTextField` kolem
 * něj 19), takže obal komponenty projde a seznam callbacků obrazovky ne.
 *
 * Počítají se parametry deklarace, ne volání: komentáře (KDoc u parametru bývá s čárkami)
 * a řetězce se před počítáním vymažou, čárka uvnitř typu (`Map<Int, String>`, `(Int, Int) -> Unit`)
 * ani výchozí hodnoty (`{ _, _ -> }`) se nepočítá.
 *
 * Dřív v `plume.source-checks`, který si zapíná každý modul sám — televize, hodinky a vstupní
 * body ho neměly a funkce s třiceti parametry by tam prošla. Tady běží nad celým klientem vedle
 * ostatních měřítek velikosti. Seznam výjimek nemá: hranici dnes nepřekračuje nic.
 */
abstract class VerifyParameterCount : CodeHealthTask() {
    init {
        description = "Ověří, že žádná funkce nemá víc než $MAX_PARAMETERS parametrů."
    }

    private val declaration = Regex("""\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(""")

    @TaskAction
    fun verify() {
        val offenders = readSources().flatMap { file ->
            val text = kotlinCodeOnly(file.text)
            declaration.findAll(text).mapNotNull { match ->
                val open = match.range.last
                val count = parameterCount(text.substring(open + 1, argumentsEnd(text, open) - 1))
                "${file.path}:${lineOf(text, match.range.first)}: ${match.groupValues[1]} má $count parametrů"
                    .takeIf { count > MAX_PARAMETERS }
            }.toList()
        }
        // Bez [fail]: jeho rada o -PacceptCodeHealth by tu lhala, výjimky se pro parametry nezapisují.
        check(offenders.isEmpty()) {
            "Funkce má víc než $MAX_PARAMETERS parametrů: související seskup do data class (stav se svými callbacky, " +
                "vzor ConversationNavigation; viz „Parametry funkce se nepřidávají donekonečna\" v CLAUDE.md):\n" +
                offenders.joinToString("\n")
        }
    }

    /** Počet parametrů v textu mezi závorkami: čárky na nejvyšší úrovni, bez čárky za posledním. */
    private fun parameterCount(parameters: String): Int {
        var depth = 0
        var count = 0
        var pending = false
        parameters.forEachIndexed { index, char ->
            when {
                char == '(' || char == '[' || char == '{' -> depth++
                char == ')' || char == ']' || char == '}' -> depth--
                // Typový argument (`List<`) začíná hned za jménem; `a < b` ve výchozí hodnotě ne.
                char == '<' && index > 0 && parameters[index - 1].isLetterOrDigit() -> depth++
                // `->` šipku funkčního typu nezavírá.
                char == '>' && parameters.getOrNull(index - 1) != '-' && depth > 0 -> depth--
                char == ',' && depth == 0 -> {
                    if (pending) count++
                    pending = false
                    return@forEachIndexed
                }
            }
            if (!char.isWhitespace()) pending = true
        }
        return if (pending) count + 1 else count
    }

    private companion object {
        const val MAX_PARAMETERS = 20
    }
}
