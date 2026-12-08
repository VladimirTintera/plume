plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // Kontroly zdrojáků na `check` (build-logic/).
    id("plume.source-checks")
}

/**
 * Notifikace o zprávách — logika společná pro klienty, kteří je mají (telefon, desktop, iOS
 * a hodinky; televize ne, a proto na modulu nezávisí). Pravidlo „platforma dodává jen UI"
 * (CLAUDE.md): stav notifikací po chatech a jejich pravidla (náhrada dočasné notifikace z pushe,
 * odložené rušení prázdné, ticho, strop řádků, vlastní odpověď, odhrnutí, zamčený chat), akce
 * z notifikace a postup odpovědi jsou tady jednou. Platforma jen kreslí (`NotificationSink`).
 *
 * - **commonMain** — pravidla nad doménou z `:client:core`, bez systému notifikací.
 * - **androidMain** — co mají telefon i hodinky na Androidu stejně: obnova řádků z lišty po
 *   pádu procesu a připsání řádku do notifikace z minulého běhu (`MessagingStyle`).
 */
kotlin {
    jvmToolchain(17)

    android {
        namespace = "eu.tintera.plume.notifications"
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
            // Doménové typy notifikací (ChatNotification, NotificationRepository…) jsou v API.
            api(projects.client.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kermit)
        }
        androidMain.dependencies {
            // NotificationCompat.MessagingStyle a IconCompat.
            implementation(libs.androidx.core.ktx)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
