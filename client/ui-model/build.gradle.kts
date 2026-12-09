plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Pravidla UI bez UI: z doménových typů (`:client:core`) spočítá, co se má ukázat — iniciály,
 * barva avataru, později stav doručení, délky, popisy zpráv. Bere ho telefon, televize, hodinky,
 * dlaždice i widget, takže se pravidlo píše jednou a všude platí stejně
 * (docs/navrh-sdilene-ui.md).
 *
 * - **Žádné Compose**, ani runtime: čisté funkce, testy na JVM běží za pár sekund.
 * - **Do `core` to nepatří**: `core` je vrstva kolem TDLib, tohle je prezentace.
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.ui.model"
        // Minor verze SDK: Compose 1.13 chce kompilovat proti 37.1+ (kontrola AAR metadat).
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Bez tohohle se commonTest na JVM vůbec nespustí.
        withHostTest {}
    }

    iosArm64()
    iosSimulatorArm64()
    jvm()

    sourceSets {
        commonMain.dependencies {
            // Doménové typy (ChatKind…). `api`: jsou v API pravidel.
            api(projects.client.core)
            // Atomický součet po účtech (`UnreadTotals`), čekání na bota (`BotCallbacks`); bez Compose.
            implementation(libs.kotlinx.coroutines.core)
            // Záznam selhání hledání chatů (`ChatSearch`).
            implementation(libs.kermit)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            // Testovací zprávy (testMessage).
            implementation(projects.client.coreTesting)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
