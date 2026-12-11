plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.composeCompiler)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Přehrávání videa společné pro všechny klienty (telefon, desktop, iOS, televize): rozhraní, která
 * platformy implementují, a logika, která platí vždycky — výběr kvality, co a jak načíst do
 * přehrávače (soubor, stream, čekání na celý soubor, výměna kvality), kdy a jak ukládat pozici
 * pro Rozkoukaná videa, storyboard a kapitoly. Platformy si přidávají jen UI a vlastní přehrávač
 * (`VideoSink`). Viz docs/poznatky/prohlizec-medii.md, „Modul :client:video".
 *
 * - **Žádné UI.** Jen Compose runtime: stav načítání je snímkový stav (`mutableStateOf`), aby ho
 *   obrazovky četly přímo, bez převádění.
 * - **Do `core` to nepatří**: `core` je vrstva kolem TDLib. Z ní zůstává jen to, co potřebuje
 *   sama — `StreamingSource` a `PartialFileDataSource` (berou je i přehrávače zvuku) a model
 *   `VideoPosition` (synchronizace mezi zařízeními).
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.video"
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
            // Doménové typy (FileState, VideoQuality, MessageMedia.Video…) a StreamingSource. `api`:
            // jsou v API modulu.
            api(projects.client.core)
            // Pravidla zpráv bez Compose (popisek alba v Rozkoukaných videích, `albumPrimary`).
            implementation(projects.client.uiModel)
            implementation(libs.compose.runtime)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            // Načtení souboru a streamu do ExoPlayeru (telefon na Androidu i televize).
            implementation(libs.media3.exoplayer)
        }
        commonTest.dependencies {
            implementation(projects.client.coreTesting)
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
