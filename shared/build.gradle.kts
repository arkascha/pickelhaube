import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// The iOS targets are built on a Mac (Xcode is needed to link them). Elsewhere they are left out,
// so that building the Android app – on Linux, or by F-Droid – needs no Kotlin/Native toolchain;
// -Ppickelhaube.ios=true adds them anyway (Kotlin/Native compiles them there, it just cannot link).
val withIos = providers.gradleProperty("pickelhaube.ios").map { it.toBoolean() }
    .getOrElse(System.getProperty("os.name").startsWith("Mac"))

kotlin {
    android {
        namespace = "org.rustygnome.pickelhaube.shared"
        compileSdk = 37
        minSdk = 26
        withHostTest { }
        // Compose resources (texts, mascot) reach the app as Android assets.
        androidResources { enable = true }
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    if (withIos) {
        val xcf = XCFramework("Shared")
        listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
            target.binaries.framework {
                baseName = "Shared"
                isStatic = true
                xcf.add(this)
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            // IOException for all platforms (on Android the same as java.io.IOException).
            api(libs.kotlinx.io.core)
            implementation(libs.kotlinx.atomicfu)
            implementation(libs.kotlinx.datetime)
            // The app module's own Compose code (widgets' setup, Android's settings) uses them too.
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.ui.backhandler)
            api(libs.cmp.material3)
            api(libs.cmp.material.icons.core)
            api(libs.cmp.components.resources)
            api(libs.cmp.lifecycle.viewmodel.compose)
            api(libs.cmp.lifecycle.runtime.compose)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.okhttp)
            implementation(libs.androidx.core.ktx)
            implementation(libs.kotlinx.coroutines.android)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            // XmlPullParser implementation for parser tests (Android's own is only a stub on the JVM).
            implementation(libs.kxml2)
            // org.json implementation for the settings file tests (Android's own is only a stub on the JVM).
            implementation(libs.org.json)
        }
    }
}

compose.resources {
    // Res is used by the Android app as well (widgets, tests).
    publicResClass = true
    packageOfResClass = "org.rustygnome.pickelhaube.resources"
}
