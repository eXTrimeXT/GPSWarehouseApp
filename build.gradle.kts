plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp)
//    alias(libs.plugins.hilt.android)
    // Версия kotlin
    kotlin("jvm") version "2.2.10"
}