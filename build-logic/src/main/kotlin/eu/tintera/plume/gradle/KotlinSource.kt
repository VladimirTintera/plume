package eu.tintera.plume.gradle

/*
 * Čtení zdrojáků Kotlinu pro kontroly: text bez komentářů a řetězců, deklarace composable funkcí
 * a jejich KDoc. Sdílí ho kontroly v SourceChecks.kt i CodeHealth.kt — dřív měla každá kontrola
 * vlastní kopii odstraňování komentářů a ty se rozcházely (jedna řetězce mazala, druhá ne).
 */

/** Text bez komentářů a obsahu řetězců; délka i konce řádků zůstávají, aby seděla čísla řádků. */
internal fun kotlinCodeOnly(text: String): String {
    val out = StringBuilder(text.length)
    var i = 0
    var blockDepth = 0
    while (i < text.length) {
        val char = text[i]
        val next = text.getOrNull(i + 1)
        when {
            // Blokové komentáře se v Kotlinu vnořují.
            blockDepth > 0 && char == '*' && next == '/' -> { blockDepth--; out.append("  "); i += 2 }
            char == '/' && next == '*' -> { blockDepth++; out.append("  "); i += 2 }
            blockDepth > 0 -> { out.append(if (char == '\n') '\n' else ' '); i++ }
            char == '/' && next == '/' -> {
                while (i < text.length && text[i] != '\n') { out.append(' '); i++ }
            }
            text.startsWith("\"\"\"", i) -> {
                val end = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
                text.substring(i, end).forEach { out.append(if (it == '\n') '\n' else ' ') }
                i = end
            }
            char == '"' || char == '\'' -> {
                var j = i + 1
                while (j < text.length && text[j] != char && text[j] != '\n') j += if (text[j] == '\\') 2 else 1
                val end = minOf(j + 1, text.length)
                repeat(end - i) { out.append(' ') }
                i = end
            }
            else -> { out.append(char); i++ }
        }
    }
    return out.toString()
}

/** Konec argumentů volání: index za párovou závorkou k té, která končí na [openParen]. */
internal fun argumentsEnd(text: String, openParen: Int): Int {
    var depth = 1
    var end = openParen + 1
    while (depth > 0 && end < text.length) {
        when (text[end]) {
            '(' -> depth++
            ')' -> depth--
        }
        end++
    }
    return end
}

internal fun lineOf(text: String, index: Int): Int = text.substring(0, index).count { it == '\n' } + 1

/** Deklarace `@Composable fun jméno(` nebo `fun Modifier.jméno(` v souboru. */
internal data class FunctionDeclaration(
    val name: String,
    /** Index `@Composable` v textu (v textu z [kotlinCodeOnly] i v původním, délka se nemění). */
    val offset: Int,
    val line: Int,
    val private: Boolean,
    /** `actual` / `expect`: tatáž funkce pro víc platforem, ne kopie. */
    val platform: Boolean,
    /** `actual`: platformní provedení — do katalogu jde jen `expect`. */
    val actual: Boolean,
)

private val composableDeclaration = Regex(
    """@Composable\s+((?:@[\w.]+(?:\([^()]*\))?\s+)*)((?:[a-z]+\s+)*)fun\s+(?:<[^>]*>\s*)?(?:(?!Modifier\.)[\w.]+\.)?([A-Za-z]\w*)\s*\(""",
)

private val modifierDeclaration = Regex(
    """^[ \t]*((?:@[\w.]+(?:\([^()]*\))?\s+)*)((?:[a-z]+\s+)*)fun\s+(?:<[^>]*>\s*)?Modifier\.(\w+)\s*\(""",
    RegexOption.MULTILINE,
)

/**
 * Composable funkce v [code] (text z [kotlinCodeOnly], aby se nepočítaly ukázky v komentářích),
 * včetně `remember…`. Rozšíření `Modifier` vrací [modifierDeclarations], i když jsou composable.
 */
internal fun composableDeclarations(code: String): List<FunctionDeclaration> = declarations(composableDeclaration, code)

/** Rozšíření `fun Modifier.jméno(` v [code] (`contextClickable`, `groupRow`…). */
internal fun modifierDeclarations(code: String): List<FunctionDeclaration> = declarations(modifierDeclaration, code)

private fun declarations(pattern: Regex, code: String): List<FunctionDeclaration> =
    pattern.findAll(code).map { match ->
        val modifiers = match.groupValues[2].split(Regex("""\s+"""))
        FunctionDeclaration(
            name = match.groupValues[3],
            offset = match.range.first + match.value.indexOfFirst { !it.isWhitespace() },
            line = code.substring(0, match.range.first).count { it == '\n' } + 1,
            private = "private" in modifiers,
            platform = "actual" in modifiers || "expect" in modifiers,
            actual = "actual" in modifiers,
        )
    }.toList()

/**
 * První odstavec KDoc nad deklarací na [offset] v původním textu [source]; `null`, když KDoc
 * chybí. Anotace mezi KDoc a `@Composable` (`@OptIn`) se přeskočí.
 */
internal fun kdocSummary(source: String, offset: Int): String? {
    val before = source.substring(0, offset).lines().dropLast(1).asReversed()
    var index = 0
    while (index < before.size && before[index].trim().let { it.isEmpty() || it.startsWith("@") }) index++
    if (index >= before.size || !before[index].trim().endsWith("*/")) return null
    val comment = mutableListOf<String>()
    while (index < before.size) {
        val line = before[index].trim()
        comment += line
        if (line.startsWith("/**") || line.startsWith("/*")) break
        index++
    }
    val text = comment.asReversed().map { it.removePrefix("/**").removeSuffix("*/").trim().removePrefix("*").trim() }
    val paragraph = text.dropWhile { it.isEmpty() }.takeWhile { it.isNotEmpty() && !it.startsWith("@") }
        .joinToString(" ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    return paragraph.takeIf { it.isNotEmpty() }
}
