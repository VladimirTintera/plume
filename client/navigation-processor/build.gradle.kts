plugins {
    alias(libs.plugins.kotlinJvm)
}

/**
 * Procesor KSP pro `@ShellEntry` (`ShellEntryProcessor`): z obrazovek ve `features` vygeneruje
 * `entry` shellu a registraci serializerů jejich rout. Běží jen při překladu `:client:shared`
 * (`kspCommonMainMetadata`), do aplikace se nebalí.
 */
kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.ksp.api)
}
