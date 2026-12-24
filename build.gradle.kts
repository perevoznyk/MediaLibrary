buildscript {
    dependencies {
        // Android's built-in Kotlin uses this version instead of the older one it ships with,
        // so that it matches the Compose and serialization compiler plugins below.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    // AGP 9 has built-in Kotlin support, so there is no Kotlin Android plugin.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}
