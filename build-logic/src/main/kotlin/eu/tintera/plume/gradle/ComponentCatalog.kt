package eu.tintera.plume.gradle

/**
 * Generuje `docs/komponenty.md`: sdílené composable funkce (i `remember…`) a rozšíření `Modifier`
 * s prvním odstavcem KDoc, po souborech — napřed komponenty, pak pomocníci.
 *
 * Bere jen balíčky, které jsou sdílené z definice — `core/ui` a `core/adaptive` v `:client:shared`
 * (telefon, desktop, iOS) a `:client:ui-components` (všechny klienty včetně TV a hodinek) — a jen
 * `commonMain`: platformní `actual` je táž komponenta. Soukromé funkce do katalogu nepatří, ty
 * zvenku použít nejde.
 */
internal object ComponentCatalog {

    private class Section(val title: String, val prefix: String, val note: String)

    private val sections = listOf(
        Section(
            "core/ui — telefon, desktop, iOS",
            "client/shared/src/commonMain/kotlin/eu/tintera/plume/core/ui/",
            "Komponenty nad Material 3 pro `:client:shared`.",
        ),
        Section(
            "core/adaptive — panely a rozvržení",
            "client/shared/src/commonMain/kotlin/eu/tintera/plume/core/adaptive/",
            "Scény panelů, hlavičky, šířky a místo pro tlačítka okna.",
        ),
        Section(
            "ui-components — všechny klienty",
            "client/ui-components/src/commonMain/kotlin/eu/tintera/plume/ui/components/",
            "Jen nad Compose foundation, bere je telefon, TV i hodinky (barvy z `LocalPlumeColors`).",
        ),
    )

    private const val MAX_SUMMARY = 240

    fun render(files: List<SourceFile>): String = buildString {
        appendLine("# Katalog sdílených komponent")
        appendLine()
        appendLine("<!-- Generuje ./gradlew updateCodeHealth z KDoc, ručně neupravovat (hlídá verifyComponentCatalog). -->")
        appendLine()
        appendLine("Než napíšeš vlastní řádek, odznak, dialog nebo pole, najdi ho tady. Popis je první")
        appendLine("odstavec KDoc; komponenta bez popisu ho potřebuje doplnit. Pravidla, kdy co použít,")
        appendLine("jsou v CLAUDE.md („Material 3 / vzhled\") a v `docs/poznatky/sdilene-ui.md`.")
        sections.forEach { section ->
            val entries = files.filter { it.path.startsWith(section.prefix) }.mapNotNull { file ->
                val code = kotlinCodeOnly(file.text)
                val components = (
                    composableDeclarations(code).map { it to it.name } +
                        modifierDeclarations(code).map { it to "Modifier.${it.name}" }
                    )
                    .filter { (declaration, _) -> !declaration.private && !declaration.actual }
                    .groupBy({ it.second }, { it.first })
                    .map { (name, overloads) ->
                        name to overloads.firstNotNullOfOrNull { kdocSummary(file.text, it.offset) }
                    }
                    .sortedWith(compareBy({ it.first.startsWith("Modifier.") || it.first[0].isLowerCase() }, { it.first }))
                if (components.isEmpty()) null else file.path.removePrefix(section.prefix) to components
            }
            if (entries.isEmpty()) return@forEach
            appendLine()
            appendLine("## ${section.title}")
            appendLine()
            appendLine(section.note)
            entries.forEach { (file, components) ->
                appendLine()
                appendLine("### $file")
                appendLine()
                components.forEach { (name, summary) ->
                    appendLine(if (summary == null) "- `$name`" else "- `$name` — ${shorten(summary)}")
                }
            }
        }
    }

    private fun shorten(text: String): String {
        if (text.length <= MAX_SUMMARY) return text
        val cut = text.lastIndexOf(' ', MAX_SUMMARY).takeIf { it > 0 } ?: MAX_SUMMARY
        return text.substring(0, cut).trimEnd(',', ';', ':') + "…"
    }
}
