plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Komponenty, které vypadají a chovají se stejně na telefonu, desktopu, iOS, televizi
 * i hodinkách: avatar a jeho tvar podle druhu chatu, později lem příběhů, vlnovka, odznaky
 * (docs/navrh-sdilene-ui.md).
 *
 * - **Jen Compose foundation, žádná Material knihovna ani Coil.** Barvy a písmo berou
 *   z `:client:ui-tokens`, obrázky přes [eu.tintera.plume.ui.components.FileImageLoader], který
 *   každá aplikace dodá po svém (telefon Coilem, televize a hodinky dekódováním bitmapy
 *   z `androidMain`). Import z material3 se tu nepřeloží — hranici hlídá kompilátor.
 * - **Samolepky `.tgs` přes Compottie** ([eu.tintera.plume.ui.components.TgsSticker]): Compottie
 *   stojí jen na foundation, takže hranici bez Material neporuší.
 * - **Tvary M3 Expressive přes `graphics-shapes`**, ne `MaterialShapes`: hodinky by jinak táhly
 *   celou material3 kvůli dvěma tvarům. Že se shodují s originálem, hlídá test v `shared`.
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.ui.components"
        // Minor verze SDK: Compose 1.13 chce kompilovat proti 37.1+ (kontrola AAR metadat).
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Bez tohohle se commonTest na JVM vůbec nespustí.
        withHostTest {}
        androidResources {
            // Vektorové podklady pod iniciály (avatar_mask_<druh>) pro dlaždici hodinek a widget:
            // ProtoLayout obarví jen prostředky Androidu, ne bitmapy.
            enable = true
        }
    }

    iosArm64()
    iosSimulatorArm64()
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.resources)
            // `api`: PlumeColors a pravidla (ChatKind, AvatarTone) jsou v API komponent.
            api(projects.client.uiTokens)
            api(projects.client.uiModel)
            // Ikona Uložených zpráv v `Res`.
            implementation(projects.client.resources)
            // `api`: RoundedPolygon je v API tvarů (dlaždice a widget z něj kreslí bitmapu).
            api(libs.androidx.graphics.shapes)
            implementation(libs.kotlinx.coroutines.core)
            // Samolepky `.tgs` (TgsSticker): Lottie a gzip. Lite = bez JavaScriptového enginu pro
            // výrazy; samolepky Telegramu výrazy nepoužívají (oficiální rlottie je ani neumí).
            implementation(libs.compottie.lite)
            implementation(libs.okio)
            implementation(libs.kermit)
        }
        // Kodér QR kódu (`encodeQrCode`); na iOS je CoreImage.
        androidMain.dependencies {
            implementation(libs.zxing.core)
        }
        jvmMain.dependencies {
            implementation(libs.zxing.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

// Prostředky jsou v :client:resources; vlastní `Res` by se srazila s tou odtamtud.
compose.resources {
    generateResClass = never
}
