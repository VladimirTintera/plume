package eu.tintera.plume.gradle

/** Zdroják pro kontroly zdraví kódu: cesta od kořene repa (s `/`) a text. */
internal class SourceFile(val path: String, val text: String)

/** Jedna kopie: úsek v [fileA] stejný jako úsek v [fileB] (může jít o tentýž soubor). */
internal class Clone(
    val fileA: String,
    val linesA: IntRange,
    val fileB: String,
    val linesB: IntRange,
    val tokens: Int,
)

/**
 * Výsledek hledání kopií: jednotlivé kopie a pro každou dvojici souborů, kolik tokenů v nich
 * je kopií té druhé ([coverage], klíč `cestaA cestaB` seřazený). Na pokrytí stojí seznam výjimek:
 * číslo se drží, i když se kopie v souboru posune nebo rozpadne na dvě, a vyroste, jen když
 * kopírovaného kódu přibude.
 */
internal class CloneReport(val clones: List<Clone>, val coverage: Map<String, Int>)

/**
 * Hledá zkopírovaný kód (klony typu 2): úseky, které mají stejnou stavbu i po přejmenování
 * proměnných a změně hodnot. Tak vzniká kopie „stejného prvku pro jinou obrazovku" — zkopírovat
 * a přepsat jména.
 *
 * - **Normalizace:** jména začínající malým písmenem (proměnné, parametry, vlastnosti) a čísla
 *   se nahradí zástupcem, klíčová slova a jména s velkým písmenem (typy, composable funkce)
 *   zůstávají. Kopie tedy musí volat tytéž komponenty; dvě obrazovky, které jen obě mají
 *   `Scaffold` se seznamem, za kopii nevyjdou. Komentáře, řetězce, `import` a `package` se
 *   nepočítají vůbec.
 * - **Práh [MIN_TOKENS]** je asi 10–15 řádků. Laděno na kódu z prosince 2026: menší práh
 *   vracel hlavně idiomatické kousky (`LaunchedEffect` se sběrem flow), větší míjel skutečné
 *   kopie typu „hashtagy vs. zmínky".
 * - **Periodický kód se nepočítá:** dvanáct přepínačů pod sebou je stejná stavba posunutá o jeden
 *   řádek; když se úsek překrývá sám se sebou, není to kopie, ale výčet. Úsek s méně než
 *   [MIN_DISTINCT] různými tokeny taky ne (výčty konstant, seznamy argumentů).
 *
 * Algoritmus: rolling hash přes okna [MIN_TOKENS] tokenů, okna se stejným hashem se porovnají
 * a shoda se roztáhne na obě strany. Celý klient (~2 mil. tokenů) projde za pár sekund.
 */
internal object CloneDetector {
    const val MIN_TOKENS = 100
    private const val MIN_DISTINCT = 12

    /** Okno, které se opakuje častěji, je šablona (`entry<…>` v navigaci), ne kopie k vytažení. */
    private const val MAX_OCCURRENCES = 50
    private const val INDEX_BITS = 24
    private const val BASE = 1_000_003L

    private val keywords = setOf(
        "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is",
        "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "val", "var",
        "when", "while", "by", "catch", "constructor", "get", "set", "init", "where", "finally", "abstract",
        "annotation", "companion", "const", "crossinline", "data", "enum", "inline", "inner", "internal",
        "lateinit", "noinline", "open", "operator", "out", "override", "private", "protected", "public",
        "reified", "sealed", "suspend", "tailrec", "vararg", "value", "it", "actual", "expect",
    )

    fun detect(files: List<SourceFile>): CloneReport {
        val tokens = Tokens()
        files.forEachIndexed { index, file -> tokens.add(index, file.text) }
        val n = tokens.size
        require(n < (1 shl INDEX_BITS)) { "Příliš mnoho tokenů pro hledání kopií ($n)" }
        val codes = tokens.codes
        val fileOf = tokens.files
        if (n < MIN_TOKENS) return CloneReport(emptyList(), emptyMap())

        // Hash okna v horních bitech, index začátku ve spodních: seřazením padnou stejná okna k sobě.
        var power = 1L
        repeat(MIN_TOKENS) { power *= BASE }
        val windows = LongArray(n)
        var count = 0
        var hash = 0L
        for (i in 0 until n) {
            hash = hash * BASE + codes[i]
            if (i >= MIN_TOKENS) hash -= codes[i - MIN_TOKENS] * power
            val start = i - MIN_TOKENS + 1
            if (start >= 0 && fileOf[start] == fileOf[i]) {
                windows[count++] = ((hash ushr INDEX_BITS) shl INDEX_BITS) or start.toLong()
            }
        }
        val sorted = windows.copyOf(count).also { it.sort() }

        val seen = HashSet<Long>()
        val found = mutableListOf<IntArray>() // a, b, length
        var runStart = 0
        while (runStart < count) {
            val key = sorted[runStart] ushr INDEX_BITS
            var runEnd = runStart + 1
            while (runEnd < count && sorted[runEnd] ushr INDEX_BITS == key) runEnd++
            if (runEnd - runStart in 2..MAX_OCCURRENCES) {
                for (x in runStart until runEnd) for (y in x + 1 until runEnd) {
                    val a0 = (sorted[x] and ((1L shl INDEX_BITS) - 1)).toInt()
                    val b0 = (sorted[y] and ((1L shl INDEX_BITS) - 1)).toInt()
                    if (pairKey(a0, b0) in seen || !equalRange(codes, a0, b0, MIN_TOKENS)) continue
                    var a = a0
                    var b = b0
                    while (a > 0 && codes[a - 1] == codes[b - 1] && fileOf[a - 1] == fileOf[a] && fileOf[b - 1] == fileOf[b]) {
                        a--; b--
                    }
                    var length = b0 - b + MIN_TOKENS
                    while (b + length < n && codes[a + length] == codes[b + length] &&
                        fileOf[a + length] == fileOf[a] && fileOf[b + length] == fileOf[b]
                    ) length++
                    for (k in 0..length - MIN_TOKENS) seen += pairKey(a + k, b + k)
                    val periodic = fileOf[a] == fileOf[b] && b < a + length
                    if (!periodic && distinct(codes, a, length) >= MIN_DISTINCT) found += intArrayOf(a, b, length)
                }
            }
            runStart = runEnd
        }

        val clones = found.map { (a, b, length) ->
            Clone(
                fileA = files[fileOf[a]].path,
                linesA = tokens.lines[a]..tokens.lines[a + length - 1],
                fileB = files[fileOf[b]].path,
                linesB = tokens.lines[b]..tokens.lines[b + length - 1],
                tokens = length,
            )
        }
        val intervals = HashMap<String, MutableMap<Int, MutableList<IntRange>>>()
        found.forEach { (a, b, length) ->
            val key = pairName(files[fileOf[a]].path, files[fileOf[b]].path)
            val byFile = intervals.getOrPut(key) { HashMap() }
            byFile.getOrPut(fileOf[a]) { mutableListOf() } += a until a + length
            byFile.getOrPut(fileOf[b]) { mutableListOf() } += b until b + length
        }
        val coverage = intervals.mapValues { (_, byFile) -> byFile.values.sumOf { unionLength(it) } }
        return CloneReport(outermost(clones).sortedWith(compareBy({ it.fileA }, { it.linesA.first })), coverage)
    }

    /**
     * Jen kopie, které neleží celé uvnitř jiné kopie téže dvojice souborů. Opakující se řádky
     * (dvanáct přepínačů) se mezi dvěma soubory potkají na mnoha posunech a hláška by vypsala
     * desítky překrývajících se úseků místo jednoho.
     */
    private fun outermost(clones: List<Clone>): List<Clone> {
        val kept = mutableListOf<Clone>()
        clones.sortedByDescending { it.tokens }.forEach { clone ->
            val inside = kept.any { other ->
                val straight = other.fileA == clone.fileA && other.fileB == clone.fileB &&
                    clone.linesA within other.linesA && clone.linesB within other.linesB
                val swapped = other.fileA == clone.fileB && other.fileB == clone.fileA &&
                    clone.linesA within other.linesB && clone.linesB within other.linesA
                straight || swapped
            }
            if (!inside) kept += clone
        }
        return kept
    }

    private infix fun IntRange.within(other: IntRange): Boolean = first >= other.first && last <= other.last

    /** Klíč dvojice souborů pro seznam výjimek: obě cesty seřazené, oddělené mezerou. */
    fun pairName(a: String, b: String): String = if (a <= b) "$a $b" else "$b $a"

    private fun pairKey(a: Int, b: Int): Long = (a.toLong() shl 32) or b.toLong()

    private fun equalRange(codes: IntArray, a: Int, b: Int, length: Int): Boolean {
        for (k in 0 until length) if (codes[a + k] != codes[b + k]) return false
        return true
    }

    private fun distinct(codes: IntArray, start: Int, length: Int): Int {
        val set = HashSet<Int>()
        for (k in start until start + length) {
            set += codes[k]
            if (set.size >= MIN_DISTINCT) break
        }
        return set.size
    }

    private fun unionLength(ranges: List<IntRange>): Int {
        var total = 0
        var end = Int.MIN_VALUE
        ranges.sortedBy { it.first }.forEach { range ->
            val from = maxOf(range.first, end)
            if (range.last + 1 > from) total += range.last + 1 - from
            end = maxOf(end, range.last + 1)
        }
        return total
    }

    /** Tokeny všech souborů za sebou: kód po normalizaci, soubor a řádek. */
    private class Tokens {
        private val interned = HashMap<String, Int>()
        var codes = IntArray(1 shl 20)
        var files = IntArray(1 shl 20)
        var lines = IntArray(1 shl 20)
        var size = 0

        private val identifier = code("<i>")
        private val number = code("<n>")

        fun add(file: Int, source: String) {
            val text = kotlinCodeOnly(source).lines().joinToString("\n") { line ->
                val trimmed = line.trimStart()
                if (trimmed.startsWith("import ") || trimmed.startsWith("package ")) "" else line
            }
            var line = 1
            var i = 0
            while (i < text.length) {
                val char = text[i]
                when {
                    char == '\n' -> { line++; i++ }
                    char.isWhitespace() -> i++
                    char.isLetter() || char == '_' || char == '`' -> {
                        val end = if (char == '`') {
                            text.indexOf('`', i + 1).let { if (it < 0) text.length else it + 1 }
                        } else {
                            var j = i + 1
                            while (j < text.length && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                            j
                        }
                        val word = text.substring(i, end)
                        val normalized = when {
                            word in keywords || word[0].isUpperCase() -> code(word)
                            else -> identifier
                        }
                        push(normalized, file, line)
                        i = end
                    }
                    char.isDigit() -> {
                        var j = i + 1
                        while (j < text.length && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                        push(number, file, line)
                        i = j
                    }
                    else -> { push(code(char.toString()), file, line); i++ }
                }
            }
        }

        private fun code(token: String): Int = interned.getOrPut(token) { interned.size + 1 }

        private fun push(code: Int, file: Int, line: Int) {
            if (size == codes.size) {
                codes = codes.copyOf(size * 2)
                files = files.copyOf(size * 2)
                lines = lines.copyOf(size * 2)
            }
            codes[size] = code
            files[size] = file
            lines[size] = line
            size++
        }
    }
}
