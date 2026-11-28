plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Barvy, paleta a písmo Plume bez Material knihovny (docs/navrh-sdilene-ui.md).
 *
 * Telefon má material3, televize tv-material a hodinky wear-compose-material3 — tři různé
 * `MaterialTheme`. Sdílená komponenta proto nesmí sahat na žádný z nich: čte [PlumeColors]
 * a písma odsud a každá aplikace je naplní ze svého tématu (telefon u každého
 * `MaterialExpressiveTheme`, televize a hodinky v kořeni).
 *
 * - **Jen Compose UI a runtime**, žádná Material knihovna — hlídá to kompilátor, tady není.
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.ui.tokens"
        // Minor verze SDK: Compose 1.13 chce kompilovat proti 37.1+ (kontrola AAR metadat).
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
    }

    iosArm64()
    iosSimulatorArm64()
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            // `api`: Color, FontFamily a TextStyle jsou v API tokenů.
            api(libs.compose.ui)
            // `api`: pružiny PlumeMotion (FiniteAnimationSpec) jsou v API tokenů.
            api(libs.compose.animation)
            implementation(libs.compose.resources)
            // Fonty (Figtree, Bricolage Grotesque) v `Res`.
            implementation(projects.client.resources)
            // Paleta ze seed barvy (`plumeDynamicScheme`). `api`: DynamicScheme je v API a každá
            // platforma z něj skládá své schéma. Jen utilities, ne material-kolor (ten stojí na
            // material3, kterou hodinky nemají).
            api(libs.materialkolor.utilities)
        }
    }
}

// Prostředky jsou v :client:resources; vlastní `Res` by se srazila s tou odtamtud.
compose.resources {
    generateResClass = never
}
