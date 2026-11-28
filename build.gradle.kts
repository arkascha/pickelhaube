// Top-level build file. Module specific configuration lives in app/build.gradle.kts (the Android app)
// and shared/build.gradle.kts (the code for Android and iOS).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}
