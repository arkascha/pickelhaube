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
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.material.icons.core)
            implementation(libs.cmp.components.resources)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
