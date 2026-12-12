plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 compiles Kotlin itself; this only pins the Kotlin version,
    // which must match the Compose compiler plugin.
    alias(libs.plugins.kotlin.compose) apply false
}
