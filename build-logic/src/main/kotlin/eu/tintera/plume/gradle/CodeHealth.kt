package eu.tintera.plume.gradle

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.language.base.plugins.LifecycleBasePlugin

/**
 * Zdraví kódu napříč klientem (`plume.code-health`, kořenový projekt): velikost souborů, počet
 * parametrů funkce, zkopírovaný kód, dvojí komponenty a katalog sdílených komponent. Visí na `check`.
 * Pravidla projektu (design systém, texty, vrstvy) zůstávají v `plume.source-checks`; sem patří, co
 * měří, jestli kód nebobtná a neopakuje se.
 *
 * Proč: s každou úpravou soubory rostly (`TdlConversationRepository` 5 000 řádků, `AppShell`
 * přes 1 900 řádků za dva měsíce) a tentýž prvek vznikal znovu podle toho, kde se zrovna
 * vyvíjel — odznak nepřečtených byl v seznamu chatů, tématech, postranním panelu a přímých
 * zprávách čtyřikrát a každá kopie už vypadala jinak (jen jedna se přetáčela, jen jedna měla strop).
 * Proti tomu jdou dvě věci: kontroly, které růst a kopie zastaví, a katalog, který říká, co už
 * existuje (`docs/komponenty.md`), dřív než vznikne kopie.
 *
 * Na rozdíl od `plume.source-checks` (každý modul zvlášť) běží nad VŠEMI moduly klienta naráz:
 * kopie mezi `shared` a `tvApp` je pořád kopie. Bere produkční source sety (`main`, `*Main`),
 * testy ne.
 *
 * **Dnešní stav je v seznamech výjimek** (`config/code-health/`) a čísla v nich smějí jen klesat.
 * Nejdřív všechno uklidit by znamenalo kontroly nikdy nezapnout. Nový soubor, nová kopie
 * nebo nová dvojí komponenta kontrolou neprojde; soubor ze seznamu nesmí přerůst svou zapsanou
 * velikost. `./gradlew updateCodeHealth` po úklidu čísla sníží (nikdy nezvýší) a přegeneruje
 * katalog; s `-PacceptCodeHealth` zapíše dnešní stav tak, jak je — to je vědomé přijetí,
 * které se zdůvodní v PR (změna seznamu je v diffu vidět).
 */
class CodeHealthPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply(LifecycleBasePlugin::class.java)
        val sources = project.fileTree("client") {
            include("*/src/main/kotlin/**/*.kt", "*/src/*Main/kotlin/**/*.kt")
        }
        val config = project.layout.projectDirectory.dir("config/code-health")
        val catalog = project.layout.projectDirectory.file(CATALOG)

        // Souhrn kontrol zdrojáků pro build (`plume.verify-on-build`); moduly s `plume.source-checks`
        // a `plume.translations` se do něj zařadí samy (`addToVerifySources`).
        project.tasks.register(VERIFY_SOURCES) {
            group = LifecycleBasePlugin.VERIFICATION_GROUP
            description = "Kontroly zdrojáků, zdraví kódu a překladů — bez testů; závisí na nich build (plume.verify-on-build)."
        }

        fun <T : CodeHealthTask> register(name: String, type: Class<T>, check: Boolean = true, configure: T.() -> Unit = {}) {
            val task = project.tasks.register(name, type) {
                this.sources.from(sources)
                rootDirectory.set(project.layout.projectDirectory)
                baselines.from(config.asFileTree)
                if (check) recordPass(project.layout.buildDirectory.file("plume/verify/$name"))
                configure()
            }
            if (check) {
                project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) { dependsOn(task) }
                project.addToVerifySources(task)
            }
        }

        register("verifyFileSize", VerifyFileSize::class.java)
        register("verifyNoClones", VerifyNoClones::class.java)
        register("verifyComponentNames", VerifyComponentNames::class.java)
        register("verifyParameterCount", VerifyParameterCount::class.java)
        register("verifyFunctionLength", VerifyFunctionLength::class.java)
        register("verifyComponentCatalog", VerifyComponentCatalog::class.java) { this.catalog.from(catalog) }
        register("verifyVideoFeatures", VerifyVideoFeatures::class.java) {
            matrix.from(project.layout.projectDirectory.file(VideoFeatureMatrix.DOC))
        }
        register("verifyVideoLayering", VerifyVideoLayering::class.java)
        register("updateCodeHealth", UpdateCodeHealth::class.java, check = false) {
            accept.set(project.providers.gradleProperty("acceptCodeHealth").map { true }.orElse(false))
        }
    }

    internal companion object {
        const val CATALOG = "docs/komponenty.md"
    }
}

/** Základ úloh zdraví kódu: načtení zdrojáků a seznamů výjimek. */
abstract class CodeHealthTask : DefaultTask() {

    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val baselines: ConfigurableFileCollection

    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    init {
        group = LifecycleBasePlugin.VERIFICATION_GROUP
    }

    @get:Internal
    protected val root: File get() = rootDirectory.get().asFile

    internal fun readSources(): List<SourceFile> = sources.files
        .map { SourceFile(it.relativeTo(root).invariantSeparatorsPath, it.readLf()) }
        .sortedBy { it.path }

    /**
     * Text souboru s konci řádků LF. Checkout na Windows runneru má `core.autocrlf=true`, takže
     * zdrojáky i katalog přijdou s CRLF, kdežto katalog se generuje s LF — `verifyComponentCatalog`
     * pak v Desktop Release (Windows) padal, i když katalog odpovídal kódu.
     */
    protected fun File.readLf(): String = readText().replace("\r\n", "\n")

    internal fun baseline(name: String): Baseline = Baseline.read(File(root, "$BASELINE_DIR/$name"))

    /** Seznam výjimek s číslem na konci řádku (velikosti, kopie, délky funkcí): klíč → povolená hodnota. */
    internal fun limits(name: String): Map<String, Int> = baseline(name).numbers

    protected fun fail(message: String, offenders: List<String>) {
        check(offenders.isEmpty()) {
            "$message\n${offenders.joinToString("\n")}\n\n$HOW_TO_PROCEED"
        }
    }

    internal companion object {
        const val BASELINE_DIR = "config/code-health"
        const val FILE_SIZE = "file-size.txt"
        const val CLONES = "clones.txt"
        const val COMPONENT_NAMES = "component-names.txt"
        const val FUNCTION_LENGTH = "function-length.txt"

        /** Nový soubor smí mít nejvýš tolik řádků; větší soubory jsou ve [FILE_SIZE]. */
        const val MAX_FILE_LINES = 600

        const val HOW_TO_PROCEED =
            "Co s tím (viz „Velikost souborů a sdílený kód\" v CLAUDE.md): rozděl soubor / vytáhni sdílenou část " +
                "(katalog docs/komponenty.md říká, co už existuje). Je-li nález vědomě v pořádku, " +
                "./gradlew updateCodeHealth -PacceptCodeHealth ho zapíše do config/code-health/ a důvod patří do popisu PR."
    }
}

/**
 * Seznam výjimek: řádky slov oddělených mezerou, `#` uvozuje komentář. Číselné seznamy mají na
 * konci řádku povolenou hodnotu a před ní klíč (cesta, dvojice cest u kopií, cesta a jméno funkce).
 */
internal class Baseline(val rows: List<List<String>>) {
    /** Řádky podle prvního slova (dvojí komponenty: `modul:jméno` a soubory). */
    val entries: Map<String, List<String>> get() = rows.associate { it.first() to it.drop(1) }

    /** Číselný seznam: klíč (všechno před posledním slovem) → hodnota z konce řádku. */
    val numbers: Map<String, Int>
        get() = rows.mapNotNull { row ->
            val value = row.last().toIntOrNull() ?: return@mapNotNull null
            row.dropLast(1).joinToString(" ") to value
        }.toMap()

    companion object {
        fun read(file: File): Baseline {
            if (!file.exists()) return Baseline(emptyList())
            return Baseline(
                file.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { it.split(Regex("""\s+""")) },
            )
        }

        fun write(file: File, header: String, lines: List<String>) {
            file.parentFile.mkdirs()
            file.writeText(header.lines().joinToString("") { "# $it\n" } + lines.sorted().joinToString("") { "$it\n" })
        }
    }
}

/** Velikosti souborů a dvojí komponenty počítané stejně pro kontrolu i pro zápis výjimek. */
internal object CodeHealthAnalysis {

    fun fileSizes(files: List<SourceFile>): Map<String, Int> =
        files.associate { it.path to it.text.lines().size }
            .filterValues { it > CodeHealthTask.MAX_FILE_LINES }

    /**
     * Composable funkce téhož jména ve víc souborech jednoho modulu: klíč `modul:jméno`, hodnota
     * seřazené cesty.
     *
     * - `actual`/`expect` se nepočítá (tatáž funkce pro víc platforem), přetížení v jednom souboru
     *   taky ne. Platformní soubory jednoho základu (`VideoNoteCamera.kt`, `….android.kt`,
     *   `….ios.kt`) jsou jeden soubor: soukromý pomocník pro každou platformu zvlášť není kopie.
     * - Mezi moduly se nehlídá — `RollingNumber` v `core/ui` je vědomý obal téže komponenty
     *   z `ui-components` s barvami Material 3.
     * - [ROLE_NAMES] se nehlídají: soukromé `Content` a `Body` jsou role uvnitř souboru (tělo
     *   položky konverzace), ne komponenta, kterou by šlo sdílet.
     */
    fun duplicateComponents(files: List<SourceFile>): Map<String, List<String>> {
        val byModule = HashMap<Pair<String, String>, MutableMap<String, MutableSet<String>>>()
        files.forEach { file ->
            val module = file.path.split('/').take(2).joinToString("/")
            val unit = file.path
                .replace(Regex("""/src/\w+/kotlin/"""), "/src/*/kotlin/")
                .replace(Regex("""\.(android|ios|jvm|desktop|native|apple)\.kt$"""), ".kt")
            composableDeclarations(kotlinCodeOnly(file.text))
                .filterNot { it.platform || !it.name[0].isUpperCase() || it.name in ROLE_NAMES }
                .forEach { byModule.getOrPut(module to it.name) { sortedMapOf() }.getOrPut(unit) { sortedSetOf() } += file.path }
        }
        return byModule.filterValues { it.size > 1 }
            .entries.associate { (key, units) -> "${key.first}:${key.second}" to units.values.flatten().sorted() }
    }

    private val ROLE_NAMES = setOf("Content", "Body")
}

/**
 * Soubor nesmí přerůst [CodeHealthTask.MAX_FILE_LINES] řádků; soubor, který je větší už dnes,
 * nesmí přerůst velikost zapsanou ve výjimkách. Velký soubor se hůř čte (i agentovi, který si
 * ho musí načíst celý), hůř se v něm hledá, co už existuje, a nové věci se do něj přidávají
 * jen proto, že „tady se to dělá".
 */
abstract class VerifyFileSize : CodeHealthTask() {
    init {
        description = "Ověří, že soubory nepřerostou $MAX_FILE_LINES řádků ani velikost ze seznamu výjimek."
    }

    @TaskAction
    fun verify() {
        val allowed = limits(FILE_SIZE)
        val offenders = CodeHealthAnalysis.fileSizes(readSources()).mapNotNull { (path, lines) ->
            val limit = allowed[path]
            when {
                limit == null -> "$path: $lines řádků (nový soubor smí mít nejvýš $MAX_FILE_LINES)"
                lines > limit -> "$path: $lines řádků, dřív $limit — přidané řádky patří do nového souboru"
                else -> null
            }
        }
        fail("Soubor přerostl povolenou velikost:", offenders)
    }
}

/** Nový zkopírovaný kód (viz [CloneDetector]); kopie zapsané ve výjimkách nesmějí růst. */
abstract class VerifyNoClones : CodeHealthTask() {
    init {
        description = "Ověří, že nepřibyl zkopírovaný kód (stejná stavba po přejmenování, ${CloneDetector.MIN_TOKENS}+ tokenů)."
    }

    @TaskAction
    fun verify() {
        val allowedByPair = limits(CLONES)
        val report = CloneDetector.detect(readSources())
        val grown = report.coverage.filter { (pair, tokens) -> tokens > (allowedByPair[pair] ?: 0) }
        val offenders = report.clones
            .filter { CloneDetector.pairName(it.fileA, it.fileB) in grown }
            .map { clone ->
                val pair = CloneDetector.pairName(clone.fileA, clone.fileB)
                val before = allowedByPair[pair]?.let { ", u dvojice dřív $it tokenů kopií, teď ${grown[pair]}" } ?: ""
                "${clone.fileA}:${clone.linesA.first}-${clone.linesA.last} = " +
                    "${clone.fileB}:${clone.linesB.first}-${clone.linesB.last} (${clone.tokens} tokenů$before)"
            }
        fail("Zkopírovaný kód — stejná stavba na dvou místech; vytáhni společnou část:", offenders)
    }
}

/**
 * Composable téhož jména nesmí vzniknout ve dvou souborech jednoho modulu. Druhý `ConfirmDialog`
 * v `DevicesSettings` vedle `core/ui/ConfirmDialog.kt`, čtyři `LinkRow` a tři `InfoRow` byly
 * tentýž prvek napsaný znovu, protože autor o tom prvním nevěděl. Stejné jméno je nejlevnější
 * stopa: buď se použije existující komponenta, nebo dostane nová jméno, které říká, čím je jiná.
 */
abstract class VerifyComponentNames : CodeHealthTask() {
    init {
        description = "Ověří, že composable téhož jména není ve dvou souborech jednoho modulu."
    }

    @TaskAction
    fun verify() {
        val allowed = baseline(COMPONENT_NAMES).entries
        val offenders = CodeHealthAnalysis.duplicateComponents(readSources()).mapNotNull { (key, paths) ->
            val known = allowed[key].orEmpty().toSet()
            val extra = paths.filterNot { it in known }
            "$key je v ${paths.size} souborech: ${paths.joinToString(", ")}".takeIf { extra.isNotEmpty() }
        }
        fail("Composable téhož jména ve víc souborech — použij existující, nebo pojmenuj, čím je jiná:", offenders)
    }
}

/**
 * Katalog sdílených komponent (`docs/komponenty.md`) odpovídá kódu. Katalog je pro toho, kdo
 * píše obrazovku: než napíše vlastní odznak, řádek nebo dialog, podívá se, jestli už není.
 * Ručně psaný seznam by zastaral za týden, proto se generuje z KDoc a kontrola hlídá, že je
 * vygenerovaný znovu.
 */
abstract class VerifyComponentCatalog : CodeHealthTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalog: ConfigurableFileCollection

    init {
        description = "Ověří, že katalog komponent docs/komponenty.md odpovídá kódu."
    }

    @TaskAction
    fun verify() {
        val file = File(root, CodeHealthPlugin.CATALOG)
        val current = if (file.exists()) file.readLf() else ""
        check(current == ComponentCatalog.render(readSources())) {
            "${CodeHealthPlugin.CATALOG} neodpovídá komponentám v kódu (přibyla, zmizela nebo změnila KDoc). " +
                "Přegeneruj ho: ./gradlew updateCodeHealth"
        }
    }
}

/**
 * Přegeneruje katalog a utáhne seznamy výjimek: čísla jen sníží a vyhodí, co už neplatí.
 * S `-PacceptCodeHealth` zapíše seznamy podle dnešního kódu (i nové nálezy).
 */
abstract class UpdateCodeHealth : CodeHealthTask() {
    @get:Input
    abstract val accept: Property<Boolean>

    init {
        description = "Přegeneruje docs/komponenty.md a docs/video-funkce.md a utáhne seznamy výjimek v config/code-health/ (-PacceptCodeHealth přijme dnešní stav)."
        group = "plume"
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun update() {
        val files = readSources()
        val accepting = accept.get()
        File(root, CodeHealthPlugin.CATALOG).writeText(ComponentCatalog.render(files))
        val videoFeatures = VideoFeatureMatrix.analyse(files)
        check(videoFeatures.problems.isEmpty()) { "Tabulky funkcí videa:\n" + videoFeatures.problems.joinToString("\n") }
        File(root, VideoFeatureMatrix.DOC).writeText(videoFeatures.markdown)

        writeLimits(
            FILE_SIZE,
            "Soubory větší než $MAX_FILE_LINES řádků a jejich nejvyšší povolená velikost (verifyFileSize).\n" +
                "Čísla smějí jen klesat; po zmenšení souboru je sníží ./gradlew updateCodeHealth.",
            CodeHealthAnalysis.fileSizes(files),
        )
        writeLimits(
            CLONES,
            "Dvojice souborů se zkopírovaným kódem a kolik tokenů kopií v nich smí být (verifyNoClones).\n" +
                "Čísla smějí jen klesat; řádky zmizí, až se kopie vytáhne do společné funkce.",
            CloneDetector.detect(files).coverage,
        )
        writeLimits(
            FUNCTION_LENGTH,
            "Funkce delší než ${FunctionLength.MAX_LINES} řádků kódu: soubor, jméno a nejvyšší povolená délka " +
                "(verifyFunctionLength).\nČísla smějí jen klesat; po rozdělení funkce je sníží ./gradlew updateCodeHealth.",
            FunctionLength.longFunctions(files),
        )

        val names = CodeHealthAnalysis.duplicateComponents(files)
        val oldNames = baseline(COMPONENT_NAMES).entries
        Baseline.write(
            File(root, "$BASELINE_DIR/$COMPONENT_NAMES"),
            "Composable téhož jména ve víc souborech jednoho modulu (verifyComponentNames): modul:jméno a soubory.\n" +
                "Nový soubor do řádku nepřidávat; řádek zmizí, až zůstane jedna komponenta.",
            names.mapNotNull { (key, paths) ->
                val kept = if (accepting) paths else paths.filter { it in oldNames[key].orEmpty() }
                if (kept.size < 2) null else "$key ${kept.joinToString(" ")}"
            },
        )
    }

    /**
     * Zapíše číselný seznam: bez přijetí jen klíče, které v něm už byly, s menší z hodnot (staré,
     * dnešní); co pod hranici kleslo nebo zmizelo, vypadne. S přijetím dnešní stav, jak je.
     */
    private fun writeLimits(name: String, header: String, current: Map<String, Int>) {
        val old = limits(name)
        Baseline.write(
            File(root, "$BASELINE_DIR/$name"),
            header,
            current.mapNotNull { (key, value) ->
                val limit = if (accept.get()) value else old[key]?.let { minOf(it, value) } ?: return@mapNotNull null
                "$key $limit"
            },
        )
    }
}
