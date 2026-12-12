package eu.tintera.plume.gradle

import java.io.File
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/*
 * Vynucení přehrávače videa (krok 8 návrhu docs/navrh-video-prehravac.md): matice funkcí po
 * platformách a hranice enginu. Patří do zdraví kódu, ne do kontrol po modulech, protože
 * se dívá přes víc modulů naráz (seznam funkcí v :client:video, tabulky v :client:shared
 * a :client:tvApp; engine v :client:video, ale desktopový zatím ve shared).
 */

/**
 * Matice funkcí videa `docs/video-funkce.md`, vygenerovaná z `enum class VideoFeature`
 * a z tabulek platforem (úplné `when` v [PLATFORMS]).
 *
 * Proč generovaná: funkce, které měla jen jedna platforma (kapitoly a fronta na televizi,
 * reklamy a obraz v obraze na telefonu), se o sobě nedozvěděly a rozdíl nikdo nezapsal.
 * Úplné `when` bez `else` donutí každou platformu o nové funkci rozhodnout (chyba překladu);
 * matice z toho udělá přehled, který nelže, protože se z kódu jen čte.
 *
 * Řádek tabulky musí být `VideoFeature.X -> VideoSupport.Y`, u `NotYet` a `NotApplicable`
 * s komentářem důvodu na konci (`// …`). Tabulka víc platforem (telefon, iOS a desktop sdílejí
 * prohlížeč) smí místo hodnoty otevřít `when (platform) {` s řádky `PhonePlatform.A, … -> …`.
 * Jiný tvar (i `else`) je chyba: kontrola by ho jinak tiše vynechala.
 */
internal object VideoFeatureMatrix {
    const val DOC = "docs/video-funkce.md"
    private const val FEATURES = "client/video/src/commonMain/kotlin/eu/tintera/plume/video/VideoFeature.kt"

    /** Sloupec matice; [key] je hodnota `PhonePlatform` ve vnořeném `when` (televize ho nemá). */
    private class Platform(val name: String, val key: String?)

    /** Soubor s tabulkou a platformy, za které rozhoduje. */
    private class Table(val path: String, val platforms: List<Platform>)

    private val TABLES = listOf(
        Table(
            "client/shared/src/commonMain/kotlin/eu/tintera/plume/features/media/PlatformVideoSupport.kt",
            listOf(Platform("Android", "Android"), Platform("iOS", "Ios"), Platform("Desktop", "Desktop")),
        ),
        Table("client/tvApp/src/main/kotlin/eu/tintera/plume/tv/TvVideoSupport.kt", listOf(Platform("TV", null))),
    )
    private val PLATFORMS = TABLES.flatMap { it.platforms }

    private class Feature(val name: String, val summary: String)

    private class Cell(val support: String, val reason: String?)

    /** Výsledek: hotový text matice, nebo seznam chyb (pak se matice nezapíše). */
    class Result(val markdown: String, val problems: List<String>)

    private val entry = Regex("""/\*\*\s*(.+?)\s*\*/\s*\n\s*(\w+),""")
    private val row = Regex("""^\s*VideoFeature\.(\w+)\s*->\s*(.*)$""")
    private val value = Regex("""^VideoSupport\.(Yes|NotYet|NotApplicable)\s*(?://\s*(.*?))?\s*$""")
    private val platformRow = Regex("""^\s*(PhonePlatform\.\w+(?:\s*,\s*PhonePlatform\.\w+)*)\s*->\s*(.*)$""")

    fun analyse(files: List<SourceFile>): Result {
        val byPath = files.associateBy { it.path }
        val problems = mutableListOf<String>()
        val features = byPath[FEATURES]?.let(::features).orEmpty()
        if (features.isEmpty()) problems += "$FEATURES: nenašel jsem žádnou funkci (řádek „/** popis */“ a pod ním „Jméno,“)"
        val known = features.map { it.name }.toSet()
        val tables = HashMap<Platform, Map<String, Cell>>()
        TABLES.forEach { table ->
            val file = byPath[table.path]
            if (file == null) {
                problems += "${table.path}: tabulka funkcí videa chybí"
                return@forEach
            }
            val cells = cells(file, table, known, problems)
            table.platforms.forEach { platform ->
                tables[platform] = cells[platform].orEmpty()
                (known - cells[platform].orEmpty().keys).forEach {
                    problems += "${table.path}: ${platform.name} nemá řádek VideoFeature.$it"
                }
            }
        }
        return Result(render(features, tables), problems)
    }

    private fun features(file: SourceFile): List<Feature> {
        val body = file.text.substringAfter("enum class VideoFeature {", "").substringBefore("\n}")
        return entry.findAll(body).map { Feature(it.groupValues[2], it.groupValues[1]) }.toList()
    }

    /** Buňky tabulky po platformách; co nejde přečíst, skončí v [problems]. */
    private fun cells(file: SourceFile, table: Table, known: Set<String>, problems: MutableList<String>): Map<Platform, Map<String, Cell>> {
        val cells = table.platforms.associateWith { linkedMapOf<String, Cell>() }
        val lines = file.text.lines()
        var index = 0
        while (index < lines.size) {
            val match = row.matchEntire(lines[index++]) ?: continue
            val where = "${file.path}:$index"
            val feature = match.groupValues[1]
            val rest = match.groupValues[2].trim()
            if (feature !in known) {
                problems += "$where: neznámá funkce $feature"
                continue
            }
            if (rest != "when (platform) {" || table.platforms.any { it.key == null }) {
                cell(rest, where, problems)?.let { cell -> cells.values.forEach { it[feature] = cell } }
                continue
            }
            while (index < lines.size && lines[index].trim() != "}") {
                val line = lines[index++]
                val inner = platformRow.matchEntire(line)
                if (inner == null) {
                    problems += "${file.path}:$index: řádek není „PhonePlatform.A, PhonePlatform.B -> VideoSupport.Y // důvod“"
                    continue
                }
                val cell = cell(inner.groupValues[2].trim(), "${file.path}:$index", problems) ?: continue
                inner.groupValues[1].split(',').map { it.trim().removePrefix("PhonePlatform.") }.forEach { key ->
                    val platform = table.platforms.firstOrNull { it.key == key }
                    if (platform == null) problems += "${file.path}:$index: neznámá platforma $key" else cells.getValue(platform)[feature] = cell
                }
            }
            index++
        }
        return cells
    }

    private fun cell(text: String, where: String, problems: MutableList<String>): Cell? {
        val match = value.matchEntire(text)
        val reason = match?.groupValues?.get(2)?.takeIf { it.isNotBlank() }
        return when {
            match == null -> null.also { problems += "$where: řádek není „VideoFeature.X -> VideoSupport.Y // důvod“" }
            match.groupValues[1] != "Yes" && reason == null ->
                null.also { problems += "$where: u ${match.groupValues[1]} chybí důvod v komentáři na konci řádku" }
            else -> Cell(match.groupValues[1], reason)
        }
    }

    private fun render(features: List<Feature>, tables: Map<Platform, Map<String, Cell>>): String = buildString {
        appendLine("# Funkce přehrávače videa")
        appendLine()
        appendLine("<!-- Generuje ./gradlew updateCodeHealth z VideoFeature a tabulek platforem; ručně neupravovat. -->")
        appendLine()
        appendLine("Co z funkcí přehrávače má která platforma. Seznam funkcí je `VideoFeature` v `:client:video`,")
        appendLine("každá platforma o každé rozhodne úplným `when` (prohlížeč `phoneVideoSupport`, televize")
        appendLine("`tvVideoSupport`), takže nová funkce se bez rozhodnutí nepřeloží. Hlídá `verifyVideoFeatures`.")
        appendLine()
        appendLine("✅ je · ⏳ zatím chybí (dluh) · — vědomě není")
        appendLine()
        appendLine("| Funkce | " + PLATFORMS.joinToString(" | ") { it.name } + " |")
        appendLine("|---|" + PLATFORMS.joinToString("") { ":-:|" })
        features.forEach { feature ->
            val cells = PLATFORMS.joinToString(" | ") { symbol(tables[it]?.get(feature.name)) }
            appendLine("| **${feature.name}** — ${feature.summary} | $cells |")
        }
        section("Zatím chybí", "NotYet", features, tables)
        section("Vědomě není", "NotApplicable", features, tables)
    }

    private fun StringBuilder.section(title: String, support: String, features: List<Feature>, tables: Map<Platform, Map<String, Cell>>) {
        val lines = features.flatMap { feature ->
            PLATFORMS.mapNotNull { platform ->
                val cell = tables[platform]?.get(feature.name)?.takeIf { it.support == support } ?: return@mapNotNull null
                "- **${feature.name}**, ${platform.name}: ${cell.reason}"
            }
        }
        if (lines.isEmpty()) return
        appendLine()
        appendLine("## $title")
        appendLine()
        lines.forEach(::appendLine)
    }

    private fun symbol(cell: Cell?): String = when (cell?.support) {
        "Yes" -> "✅"
        "NotYet" -> "⏳"
        "NotApplicable" -> "—"
        else -> "?"
    }
}

/** Matice `docs/video-funkce.md` odpovídá kódu a tabulky platforem mají čitelný tvar ([VideoFeatureMatrix]). */
abstract class VerifyVideoFeatures : CodeHealthTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val matrix: ConfigurableFileCollection

    init {
        description = "Ověří, že ${VideoFeatureMatrix.DOC} odpovídá VideoFeature a tabulkám platforem."
    }

    @TaskAction
    fun verify() {
        val result = VideoFeatureMatrix.analyse(readSources())
        check(result.problems.isEmpty()) { "Tabulky funkcí videa:\n" + result.problems.joinToString("\n") }
        val file = File(root, VideoFeatureMatrix.DOC)
        check(file.exists() && file.readLf() == result.markdown) {
            "${VideoFeatureMatrix.DOC} neodpovídá funkcím videa v kódu. Přegeneruj ho: ./gradlew updateCodeHealth"
        }
    }
}

/**
 * Hranice enginu videa: knihovny přehrávání (`androidx.media3`, AVFoundation / AVKit, FFmpeg) jen
 * tam, kde je to engine nebo jiné médium než přehrávač ([MEDIA_ALLOWED]), a UI přehrávače
 * ([PLAYER_UI]) engine neovládá samo — jde přes akce `VideoSession`.
 *
 * Proč: dokud UI volalo engine samo (ztlumení po každém načtení, posun, rychlost), měla každá
 * platforma vlastní verzi téhož pravidla a rozcházely se. Nový soubor s media3 nebo AVFoundation
 * mimo seznam je buď engine na špatném místě, nebo nové médium — pak patří do seznamu s důvodem.
 *
 * Pravidlo z návrhu „žádné `LaunchedEffect` s `delay` v UI přehrávače“ se nevynucuje: zbylé
 * prodlevy jen drží chvíli vidět nápovědu (zámek, skok, hlasitost, jas), časování přehrávání
 * (schování ovládání, odpočet, nápověda pokračování) už je v `:client:video`.
 */
abstract class VerifyVideoLayering : CodeHealthTask() {
    init {
        description = "Ověří, že knihovny přehrávání jsou jen v enginech a UI přehrávače neovládá engine samo."
    }

    @TaskAction
    fun verify() {
        val offenders = readSources().flatMap { file ->
            val code = kotlinCodeOnly(file.text)
            val imports = if (MEDIA_ALLOWED.any { file.path.startsWith(it) }) {
                emptyList()
            } else {
                mediaImport.findAll(file.text).map {
                    "${file.path}:${lineOf(file.text, it.range.first)}: ${it.value.trim()} mimo engine videa"
                }.toList()
            }
            val calls = if (PLAYER_UI.any { file.path.startsWith(it) }) {
                engineCall.findAll(code).map {
                    "${file.path}:${lineOf(code, it.range.first)}: ${it.value} — UI přehrávače jde přes VideoSession.dispatch"
                }.toList()
            } else {
                emptyList()
            }
            imports + calls
        }
        check(offenders.isEmpty()) {
            "Hranice enginu videa (viz „Prohlížeč médií a média“ v docs/poznatky/prohlizec-medii.md):\n" +
                offenders.joinToString("\n")
        }
    }

    private companion object {
        val mediaImport = Regex("""(?m)^import (androidx\.media3|platform\.AVFoundation|platform\.AVKit|org\.bytedeco)\.\S+""")
        val engineCall = Regex("""\b(?:videoEngine|engine)\??\.(?:play|pause|seekTo|setSpeed|setMuted|setScrubbing|load|unload)\(""")

        const val SHARED = "client/shared/src"
        const val TV = "client/tvApp/src/main/kotlin/eu/tintera/plume/tv"

        /** UI přehrávače: prohlížeč médií na telefonu a přehrávač na televizi. */
        val PLAYER_UI = listOf("$SHARED/commonMain/kotlin/eu/tintera/plume/features/media/", "$TV/VideoPlayer")

        val MEDIA_ALLOWED = listOf(
            // Enginy videa a jejich zdroje dat.
            "client/video/src/androidMain/",
            "client/core/src/androidMain/kotlin/eu/tintera/plume/core/video/",
            "$SHARED/androidMain/kotlin/eu/tintera/plume/core/video/",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/video/",
            // Odchylka: FFmpeg engine desktopu patří do :client:video, zatím je ve shared.
            "$SHARED/jvmMain/kotlin/eu/tintera/plume/core/video/",
            // Obraz videa na televizi (PlayerView) a snímek pod přetáčením.
            "$TV/VideoPlayerScreen.kt",
            "$TV/ScrubThumbnail.kt",
            // Jiná média než přehrávač videa: zvuk, kamera, kolečka, příběhy, video v profilu, výběr příloh.
            "$SHARED/androidMain/kotlin/eu/tintera/plume/core/audio/",
            "$SHARED/jvmMain/kotlin/eu/tintera/plume/core/audio/",
            "$SHARED/androidMain/kotlin/eu/tintera/plume/core/camera/",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/camera/",
            "$SHARED/androidMain/kotlin/eu/tintera/plume/core/ui/ProfileVideo.",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/ui/ProfileVideo.",
            "$SHARED/androidMain/kotlin/eu/tintera/plume/core/ui/StoryVideo.",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/ui/StoryVideo.",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/ui/SquareVideoComposition.",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/ui/AttachmentPicker.",
            "$SHARED/iosMain/kotlin/eu/tintera/plume/core/ui/QrScanner.",
            "$TV/AudioPlayer.kt",
            "$TV/Stories.kt",
            "$TV/VideoNotes.kt",
        )
    }
}
