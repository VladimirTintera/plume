plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Hovory — funkce, kterou mají jen telefon, desktop a iOS (televize a hodinky ne, a proto na
 * modulu nezávisí). Pravidlo „funkce, kterou nemají všichni klienti, je vlastní modul nad `core`"
 * (CLAUDE.md, docs/poznatky/hovory.md, „Modul :client:calls").
 *
 * - **TDLib část zůstává v `core`** (`CallRepository`, `TdlCallRepository`, historie): TDLib smí
 *   importovat jen `:client:core`. `core` ji ale sám nezakládá — zaregistruje ji tenhle modul
 *   ([eu.tintera.plume.core.calls.callsAccountModule]), takže televize a hodinky hovory nemají ani
 *   v Koinu.
 * - **Tady**: média přes ntgcalls (Android, desktop), Telecom, vyzvánění a zvukové cesty, video
 *   hovoru, sdílení obrazovky, požadavky a deník hovoru. Co stojí na věcech `:client:shared`
 *   (povolení mikrofonu a kamery, obraz v obraze, služba s notifikací, macOS pomocníci), zůstalo tam.
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.calls"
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
            // CallRepository, ActiveCall, CallMedia… jsou v API modulu.
            api(projects.client.core)
            implementation(projects.client.resources)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kermit)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.okio)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            // ntgcalls (hovory 1:1 i živé vysílání) a Telecom (systémová integrace hovoru).
            implementation(libs.ntgcalls)
            implementation(libs.androidx.core.telecom)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.activity.compose)
        }
        jvmMain.dependencies {
            // C API ntgcalls (`NtgNative`); nativní knihovnu do resources stahuje :client:shared.
            implementation(libs.jna)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// Prostředky má jen :client:resources (jedna `Res` pro celý klient).
compose.resources {
    generateResClass = never
}
