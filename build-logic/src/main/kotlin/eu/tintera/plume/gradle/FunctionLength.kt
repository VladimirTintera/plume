package eu.tintera.plume.gradle

import org.gradle.api.tasks.TaskAction

/** Funkce v souboru: jméno, řádek deklarace a počet řádků s kódem. */
internal class FunctionSpan(val name: String, val line: Int, val lines: Int)

/**
 * Délka funkcí: řádky s kódem od `fun` po konec těla. Komentáře a prázdné řádky se nepočítají —
 * vysvětlující komentáře uvnitř funkce jsou v projektu žádoucí a délku, kterou je třeba číst
 * jako kód, nezvětšují.
 *
 * - **Tělo v bloku** (`{ … }`) končí párovou závorkou.
 * - **Tělo výrazem** (`= when (x) { … }`, `= Column { … }`) končí koncem řádku mimo závorky,
 *   pokud další řádek nepokračuje (`.`, `?:`, operátor) a tenhle nekončí operátorem nebo čárkou.
 * - Funkce bez těla (rozhraní, `abstract`, `expect`) se nepočítá. Lokální funkce se počítá
 *   zvlášť a zároveň i v té, která ji obsahuje.
 */
internal object FunctionLength {
    /** Práh pro novou funkci; delší dnešní funkce jsou ve výjimkách. */
    const val MAX_LINES = 100

    private val declaration = Regex("""\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(""")

    fun spans(source: String): List<FunctionSpan> {
        val code = kotlinCodeOnly(source)
        return declaration.findAll(code).mapNotNull { match ->
            val end = bodyEnd(code, argumentsEnd(code, match.range.last)) ?: return@mapNotNull null
            val lines = code.substring(match.range.first, end).lineSequence().count { it.isNotBlank() }
            FunctionSpan(match.groupValues[1], lineOf(code, match.range.first), lines)
        }.toList()
    }

    /**
     * Dlouhé funkce: klíč `cesta jméno` → nejdelší funkce toho jména v souboru (přetížení
     * a stejně pojmenované lokální funkce sdílejí řádek výjimek).
     */
    fun longFunctions(files: List<SourceFile>): Map<String, Int> {
        val result = HashMap<String, Int>()
        files.forEach { file ->
            spans(file.text).filter { it.lines > MAX_LINES }.forEach { span ->
                result.merge("${file.path} ${span.name}", span.lines, ::maxOf)
            }
        }
        return result
    }

    /** Konec těla funkce, jejíž parametry končí před [afterParameters]; `null`, když tělo nemá. */
    private fun bodyEnd(code: String, afterParameters: Int): Int? {
        var i = afterParameters
        var depth = 0
        while (i < code.length) {
            val char = code[i]
            when {
                char == '(' -> depth++
                char == ')' -> depth--
                depth == 0 && char == '{' -> return blockEnd(code, i)
                depth == 0 && char == '=' && code.getOrNull(i + 1) != '=' -> return expressionEnd(code, i + 1)
                depth == 0 && char == '\n' -> {
                    // Návratový typ nebo `where` na dalším řádku; jinak funkce tělo nemá.
                    val next = code.indexOfFirst(i) { !it.isWhitespace() }
                    if (next < 0) return null
                    if (code[next] !in "{=:" && !code.startsWith("where", next)) return null
                    i = next
                    continue
                }
            }
            i++
        }
        return null
    }

    private fun blockEnd(code: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < code.length) {
            when (code[i]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (--depth == 0) return i + 1
            }
            i++
        }
        return code.length
    }

    private fun expressionEnd(code: String, start: Int): Int {
        var depth = 0
        var seen = false
        var i = start
        while (i < code.length) {
            val char = code[i]
            when {
                char == '(' || char == '[' || char == '{' -> depth++
                char == ')' || char == ']' || char == '}' -> depth--
                char == '\n' && depth == 0 && seen -> {
                    val next = code.indexOfFirst(i) { !it.isWhitespace() }
                    val last = code.substring(start, i).trimEnd().lastOrNull()
                    val continues = (next >= 0 && code[next] in ".?:+-*/&|") || (last != null && last in "=+-*/&|,(.:")
                    if (!continues) return i
                }
            }
            if (!char.isWhitespace()) seen = true
            i++
        }
        return code.length
    }

    private inline fun String.indexOfFirst(from: Int, predicate: (Char) -> Boolean): Int {
        for (index in from until length) if (predicate(this[index])) return index
        return -1
    }
}

/**
 * Funkce nemá víc než [FunctionLength.MAX_LINES] řádků kódu; dnešní delší funkce nesmějí
 * přerůst délku zapsanou ve výjimkách.
 *
 * Dlouhá funkce je totéž co dlouhý soubor v menším: `shellEntryProvider` v `AppShell` má přes
 * 1 400 řádků, protože každá obrazovka přidá svůj `entry<…>`, a `MessageInput` s `VideoPage`
 * po 780. Composable funkce navíc platí za délku i za běhu — `ConversationScreen` kdysi
 * přetekl registry dexu a otevření chatu padalo (CLAUDE.md, Gotchas). Práh je vyšší než
 * obvyklých 60, protože obrazovka v Compose je deklarace stromu a kratší by ji trhala na
 * kousky, které samostatně nedávají smysl.
 */
abstract class VerifyFunctionLength : CodeHealthTask() {
    init {
        description = "Ověří, že funkce nemají víc než ${FunctionLength.MAX_LINES} řádků kódu ani nepřerostou délku ze seznamu výjimek."
    }

    @TaskAction
    fun verify() {
        val allowed = limits(FUNCTION_LENGTH)
        val offenders = readSources().flatMap { file ->
            FunctionLength.spans(file.text).mapNotNull { span ->
                val limit = allowed["${file.path} ${span.name}"]
                when {
                    span.lines <= (limit ?: FunctionLength.MAX_LINES) -> null
                    limit == null -> "${file.path}:${span.line}: ${span.name} má ${span.lines} řádků kódu " +
                        "(nová funkce nejvýš ${FunctionLength.MAX_LINES})"
                    else -> "${file.path}:${span.line}: ${span.name} má ${span.lines} řádků kódu, dřív $limit"
                }
            }
        }
        fail("Funkce je příliš dlouhá — vytáhni ucelenou část (blok obrazovky, krok výpočtu) do vlastní funkce:", offenders)
    }
}
