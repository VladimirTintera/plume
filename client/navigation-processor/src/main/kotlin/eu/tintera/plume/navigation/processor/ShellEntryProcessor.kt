package eu.tintera.plume.navigation.processor

import com.google.devtools.ksp.KspExperimental
import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.validate

/**
 * Z funkcí s `@ShellEntry` vygeneruje `entry` pro `NavDisplay` a registraci serializerů jejich
 * rout — obrazovka tak leží v balíčku své funkce a `AppShell` ji nevyjmenovává. Viz KDoc anotace
 * (`core/navigation/ShellEntry.kt`) a „Obrazovky přes @ShellEntry" v `docs/poznatky/navigace.md`.
 *
 * Generuje `actual` k ručně psaným `expect` ve společném kódu, pro každou platformu zvlášť
 * (KSP nad `commonMain` v projektu nejde, viz `client/shared/build.gradle.kts`):
 * - `app/shell`: ke každé `internal expect fun EntryProviderScope<NavKey>.<x>Entries(scope: S)`
 *   tělo s `entry` všech obrazovek na přijímači `S`. Volá obrazovky z `features`, takže do
 *   `core` nesmí.
 * - `core/navigation`: `registerShellEntryRoutes()` pro `NavSavedStateConfiguration`. Ten je
 *   v `core` a na `app` sáhnout nesmí (`verifyCoreLayering`).
 *
 * Cíle se hledají podle `expect`, ne podle obrazovek: `actual` vznikne i prázdný, takže chybějící
 * pár se ozve jako chyba procesoru, ne jako „expected has no actual" bez souvislosti.
 *
 * Chyby hlásí jako chyby překladu s místem v kódu: funkce bez přijímače nebo `@Composable`,
 * parametr, který není `@Serializable` podtyp `Route`, dvě obrazovky pro tutéž routu a routa
 * bez obrazovky. Poslední je náhrada za ruční seznam serializerů v `NavSavedStateConfiguration`:
 * routa bez řádku tam projde buildem a shodí aplikaci až při uložení zásobníku, routa bez
 * obrazovky teď neprojde překladem.
 */
class ShellEntryProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : SymbolProcessor {

    private var generated = false

    override fun process(resolver: Resolver): List<KSAnnotated> {
        if (generated) return emptyList()
        val symbols = resolver.getSymbolsWithAnnotation(SHELL_ENTRY).toList()
        val deferred = symbols.filterNot { it.validate() }
        if (deferred.isNotEmpty()) return deferred

        val targets = expectedEntries(resolver)
        val entries = symbols.mapNotNull(::entryOf).filter { entry ->
            (entry.receiverName in targets).also { found ->
                if (!found) {
                    logger.error(
                        "@ShellEntry: pro přijímač ${entry.receiverName} chybí v $SHELL_PACKAGE " +
                            "`internal expect fun EntryProviderScope<NavKey>.…Entries(scope: ${entry.receiverName.substringAfterLast('.')})`",
                        entry.function,
                    )
                }
            }
        }
        entries.groupBy { it.routeName }.filterValues { it.size > 1 }.forEach { (route, duplicates) ->
            duplicates.forEach {
                logger.error("@ShellEntry: routa $route má víc obrazovek (${duplicates.joinToString { d -> d.functionName }})", it.function)
            }
        }
        val routes = routesOf(resolver)
        val covered = entries.map { it.routeName }.toSet()
        routes.filter { it.qualifiedName?.asString() !in covered }.forEach { route ->
            logger.error(
                "Routa ${route.qualifiedName?.asString()} nemá obrazovku s @ShellEntry: NavDisplay by ji neuměl ukázat " +
                    "a uložení zásobníku by s ní spadlo (serializer registruje jen vygenerovaný kód)",
                route,
            )
        }
        generated = true
        // Vstupy výstupu: obrazovky, `expect`, ke kterým se píše `actual`, a routy (kontrola úplnosti).
        val files = (
            entries.mapNotNull { it.function.containingFile } +
                targets.values.mapNotNull { it.containingFile } +
                routes.mapNotNull { it.containingFile }
            ).distinct()
        writeEntries(targets, entries, files)
        writeRoutes(entries, files)
        return emptyList()
    }

    /**
     * `expect fun …Entries(scope: S)` v balíčku shellu: přijímač `S` → funkce. Přes
     * `getDeclarationsFromPackage`, ne `getAllFiles`: při inkrementálním překladu dostane procesor
     * jen změněné soubory a nezměněné `expect` by v nich nebyly — procesor pak hlásil, že chybí.
     */
    @OptIn(KspExperimental::class)
    private fun expectedEntries(resolver: Resolver): Map<String, KSFunctionDeclaration> =
        resolver.getDeclarationsFromPackage(SHELL_PACKAGE)
            .filterIsInstance<KSFunctionDeclaration>()
            .filter { it.isExpect && it.simpleName.asString().endsWith("Entries") }
            .mapNotNull { function ->
                val scope = function.parameters.singleOrNull()?.type?.resolve()?.declaration?.qualifiedName?.asString()
                scope?.let { it to function }
            }
            .toMap()

    /**
     * Všechny routy, které se dají uložit se zásobníkem: `@Serializable` třídy a objekty v balíčku
     * navigace (i vnořené), které jsou podtypem [ROUTE]. Rozhraní (`AccountRoute`, `SheetRoute`…)
     * se nepočítají, obrazovku mají jejich podtypy.
     */
    @OptIn(KspExperimental::class)
    private fun routesOf(resolver: Resolver): List<KSClassDeclaration> {
        fun KSClassDeclaration.withNested(): Sequence<KSClassDeclaration> =
            sequenceOf(this) + declarations.filterIsInstance<KSClassDeclaration>().flatMap { it.withNested() }
        return resolver.getDeclarationsFromPackage(NAVIGATION_PACKAGE)
            .filterIsInstance<KSClassDeclaration>()
            .flatMap { it.withNested() }
            .filter { it.classKind == ClassKind.CLASS || it.classKind == ClassKind.OBJECT }
            .filter { Modifier.ABSTRACT !in it.modifiers && Modifier.SEALED !in it.modifiers }
            .filter { route -> route.annotations.any { it.shortName.asString() == "Serializable" } }
            .filter { route -> route.getAllSuperTypes().any { it.declaration.qualifiedName?.asString() == ROUTE } }
            .toList()
    }

    private class Entry(
        val function: KSFunctionDeclaration,
        val functionName: String,
        val receiverName: String,
        val routeName: String,
        val pane: String,
        val ownSurface: Boolean,
        val headerOutside: Boolean,
        val kind: String,
        val scene: String,
        val sheet: Boolean,
        val width: String,
        val backLeavesScene: Boolean,
    )

    private fun entryOf(symbol: KSAnnotated): Entry? {
        val function = symbol as? KSFunctionDeclaration
        if (function == null) {
            logger.error("@ShellEntry patří na funkci", symbol)
            return null
        }
        val name = function.qualifiedName?.asString() ?: return null
        val receiver = function.extensionReceiver?.resolve()?.declaration?.qualifiedName?.asString()
        if (receiver == null) {
            logger.error("@ShellEntry: $name potřebuje přijímač, který dává zásobník (např. ChatsEntryScope.${function.simpleName.asString()})", function)
            return null
        }
        if (function.annotations.none { it.shortName.asString() == "Composable" }) {
            logger.error("@ShellEntry: $name musí být @Composable", function)
            return null
        }
        val route = function.parameters.singleOrNull()?.type?.resolve()?.declaration as? KSClassDeclaration
        if (route == null || route.getAllSuperTypes().none { it.declaration.qualifiedName?.asString() == ROUTE }) {
            logger.error("@ShellEntry: $name má mít jediný parametr, a to routu (podtyp $ROUTE)", function)
            return null
        }
        if (route.annotations.none { it.shortName.asString() == "Serializable" }) {
            logger.error("@ShellEntry: routa ${route.qualifiedName?.asString()} musí být @Serializable (ukládá se se zásobníkem)", route)
            return null
        }
        val annotation = function.annotations.first { it.shortName.asString() == "ShellEntry" }
        fun argument(key: String) = annotation.arguments.firstOrNull { it.name?.asString() == key }?.value
        return Entry(
            function = function,
            functionName = name,
            receiverName = receiver,
            routeName = route.qualifiedName!!.asString(),
            pane = enumName(argument("pane")) ?: "None",
            ownSurface = argument("ownSurface") as? Boolean ?: false,
            headerOutside = argument("headerOutside") as? Boolean ?: false,
            kind = enumName(argument("kind")) ?: "Other",
            scene = enumName(argument("scene")) ?: "Main",
            sheet = argument("sheet") as? Boolean ?: false,
            width = enumName(argument("width")) ?: "Default",
            backLeavesScene = argument("backLeavesScene") as? Boolean ?: false,
        )
    }

    /** Hodnota enumu v argumentu anotace: KSP ji dává jako typ, deklaraci, nebo text podle verze. */
    private fun enumName(value: Any?): String? = when (value) {
        null -> null
        is KSType -> value.declaration.simpleName.asString()
        is KSClassDeclaration -> value.simpleName.asString()
        else -> value.toString().substringAfterLast('.')
    }

    private fun writeEntries(targets: Map<String, KSFunctionDeclaration>, entries: List<Entry>, files: List<KSFile>) {
        val aliases = entries.map { it.functionName }.sorted().mapIndexed { index, name -> name to "shellEntry$index" }.toMap()
        val text = buildString {
            appendLine(HEADER)
            appendLine("package $SHELL_PACKAGE")
            appendLine()
            appendLine("import androidx.navigation3.runtime.EntryProviderScope")
            appendLine("import androidx.navigation3.runtime.NavKey")
            appendLine("import $NAVIGATION_PACKAGE.EntryKind")
            appendLine("import $NAVIGATION_PACKAGE.EntryPane")
            appendLine("import $NAVIGATION_PACKAGE.EntryScene")
            appendLine("import $NAVIGATION_PACKAGE.EntryWidth")
            // Aliasy: dvě obrazovky téhož jména v různých balíčcích by se při importu srazily.
            aliases.toSortedMap().forEach { (function, alias) -> appendLine("import $function as $alias") }
            val byReceiver = entries.groupBy { it.receiverName }
            targets.toSortedMap().forEach { (receiver, function) ->
                appendLine()
                appendLine("/** Obrazovky s `@ShellEntry` na přijímači [$receiver]. */")
                appendLine("internal actual fun EntryProviderScope<NavKey>.${function.simpleName.asString()}(scope: $receiver) {")
                byReceiver[receiver].orEmpty().sortedBy { it.routeName }.forEach { entry ->
                    appendLine("    entry<${entry.routeName}>(")
                    appendLine(
                        "        metadata = { route -> shellEntryMetadata(route, EntryPane.${entry.pane}, " +
                            "ownSurface = ${entry.ownSurface}, headerOutside = ${entry.headerOutside}, kind = EntryKind.${entry.kind}, " +
                            "scene = EntryScene.${entry.scene}, sheet = ${entry.sheet}, width = EntryWidth.${entry.width}, " +
                            "backLeavesScene = ${entry.backLeavesScene}) },",
                    )
                    appendLine("    ) { route -> scope.${aliases.getValue(entry.functionName)}(route) }")
                }
                appendLine("}")
            }
        }
        write(SHELL_PACKAGE, "GeneratedShellEntries", text, files)
    }

    private fun writeRoutes(entries: List<Entry>, files: List<KSFile>) {
        val text = buildString {
            appendLine(HEADER)
            appendLine("package $NAVIGATION_PACKAGE")
            appendLine()
            appendLine("import androidx.navigation3.runtime.NavKey")
            appendLine("import kotlinx.serialization.modules.PolymorphicModuleBuilder")
            appendLine()
            appendLine("/** Serializery rout obrazovek s `@ShellEntry`; ručně se do `NavSavedStateConfiguration` nepíšou. */")
            appendLine("internal actual fun PolymorphicModuleBuilder<NavKey>.registerShellEntryRoutes() {")
            entries.map { it.routeName }.distinct().sorted().forEach { route ->
                appendLine("    subclass($route::class, $route.serializer())")
            }
            appendLine("}")
        }
        write(NAVIGATION_PACKAGE, "GeneratedShellEntryRoutes", text, files)
    }

    private fun write(packageName: String, fileName: String, text: String, files: List<KSFile>) {
        codeGenerator.createNewFile(Dependencies(aggregating = true, *files.toTypedArray()), packageName, fileName)
            .use { it.write(text.toByteArray()) }
    }

    private companion object {
        const val NAVIGATION_PACKAGE = "eu.tintera.plume.core.navigation"
        const val SHELL_PACKAGE = "eu.tintera.plume.app.shell"
        const val SHELL_ENTRY = "$NAVIGATION_PACKAGE.ShellEntry"
        const val ROUTE = "$NAVIGATION_PACKAGE.Route"
        const val HEADER = "// Vygeneroval :client:navigation-processor z @ShellEntry, neupravovat."
    }
}

class ShellEntryProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        ShellEntryProcessor(environment.codeGenerator, environment.logger)
}
