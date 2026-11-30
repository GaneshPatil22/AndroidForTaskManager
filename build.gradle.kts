plugins {
    alias(libs.plugins.android.application) apply false
    // Declared here so AGP's built-in Kotlin resolves to the same version.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.openapi.generator) apply false
}
