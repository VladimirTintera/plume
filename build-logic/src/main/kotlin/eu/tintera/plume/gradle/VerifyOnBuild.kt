package eu.tintera.plume.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin

/**
 * Kontroly zdrojáků při buildu (`plume.verify-on-build`, vstupní body a `shared` kvůli iOS):
 * APK, AAB, jar desktopu ani iOS framework nevznikne, dokud neprojde `:verifySources` —
 * kontroly zdraví kódu (`plume.code-health`), zdrojáků (`plume.source-checks`) a překladů
 * (`plume.translations`).
 *
 * Proč: kontroly visely jen na `check` a ten lokálně nikdo nepouštěl — před pushem se staví
 * nanejvýš `assembleDebug`, takže porušené pravidlo ohlásilo až CI na PR (a u PR jen
 * s dokumentací ani to ne, viz `build.yml`). Teď neprojde ani lokální build, takže se nic
 * nevalidního nedostane na zařízení, do PR ani do obchodu.
 *
 * **Visí na KONCI řetězu, ne na `preBuild`.** Závislost úlohy balení (`packageDebug`, `jar`,
 * `link…FrameworkIos…`) na kontrolách nechá Gradle pustit kontroly SOUBĚŽNĚ s překladem
 * (konfigurační keš paralelizuje i úlohy jednoho modulu), takže build neprodlouží. Na
 * `preBuild` by se na ně čekalo před prvním překladem. Naměřeno 2026-12-03 na Windows:
 * všech 86 kontrol ~15 s CPU, ~3 s na hodinách; inkrementální `assembleDebug` po změně
 * jednoho souboru ve `shared` 110–130 s s kontrolami i bez nich.
 *
 * **Kontroly jsou inkrementální** ([recordPass]): bez výstupu by je Gradle pouštěl při každém
 * buildu znovu, se značkou o projití jsou up-to-date, dokud se nezmění jejich vstupy, a jdou
 * z build cache (víc worktrees na téže revizi je nepočítá znovu).
 *
 * Jednorázově obejít jde Gradlem samotným: `-x verifySources`.
 */
class VerifyOnBuildPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.tasks.named { DELIVERABLES.matches(it) }.configureEach {
            dependsOn(":$VERIFY_SOURCES")
        }
    }

    internal companion object {
        /**
         * Úlohy, ze kterých vychází něco, co se instaluje nebo vydává. Ne `assemble…`: `installDebug`
         * (i Spustit v Android Studiu přes instalaci) jde přes `packageDebug`, ne přes `assembleDebug`.
         * - Android: APK (`packageDebug`, `packageRelease`) a AAB (`packageReleaseBundle`, …),
         * - desktop: `jar` (`run`, `package…` i `createDistributable` na něm stojí),
         * - iOS: link frameworku (`embedAndSignAppleFrameworkForXcode` z Xcode na něm stojí).
         */
        val DELIVERABLES = Regex("""package(Debug|Release)(Bundle)?|jar|link(Debug|Release)FrameworkIos\w+""")
    }
}

/** Souhrnná úloha všech kontrol zdrojáků v kořenovém projektu; registruje ji `plume.code-health`. */
internal const val VERIFY_SOURCES = "verifySources"

/**
 * Zařadí kontrolu do kořenového [VERIFY_SOURCES]. Sahá na úlohu jiného projektu — kořen se
 * konfiguruje před moduly, takže úloha už existuje; izolované projekty build nezapíná.
 */
internal fun Project.addToVerifySources(task: TaskProvider<out Task>) {
    rootProject.tasks.named(VERIFY_SOURCES) { dependsOn(task) }
}

/**
 * Dá kontrole výstup — prázdnou značku zapsanou až po projití — aby byla up-to-date, dokud se
 * nezmění vstupy, a šla z build cache. Kontrola bez výstupu běží vždycky znovu.
 */
internal fun Task.recordPass(marker: Provider<RegularFile>) {
    outputs.file(marker)
    outputs.cacheIf("Značka o projití kontroly; vstupy jsou zdrojáky a seznamy výjimek.") { true }
    doLast { marker.get().asFile.writeText("") }
}
