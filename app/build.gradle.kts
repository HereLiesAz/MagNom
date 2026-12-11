@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

// Single source of truth for the app version.
val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
// version.properties carries two spellings of the same numbers (versionMajor/... and
// major/...); accept either so a bot rewriting one set can't break the build.
fun versionPart(canonical: String, legacy: String): Int =
    ((versionProps[canonical] ?: versionProps[legacy]) as String).trim().toInt()

val versionMajor = versionPart("versionMajor", "major")
val versionMinor = versionPart("versionMinor", "minor")
val versionPatch = versionPart("versionPatch", "patch")

// CI passes -PversionBuild=<commit count>; local builds fall back to the file's value.
val versionBuild = (providers.gradleProperty("versionBuild").orNull ?: versionProps["versionBuild"] as String?)
    ?.trim()?.toIntOrNull()?.coerceIn(0, 9_999) ?: 0

// Marketing version (also the desktop package version, which jpackage requires as X.Y.Z).
val appVersionName = "$versionMajor.$versionMinor.$versionPatch"
// What the APK reports: the release file name's 1.3.0.N.
val apkVersionName = if (versionBuild > 0) "$appVersionName.$versionBuild" else appVersionName
// Rises with every CI build, so successive debug APKs install over each other.
val appVersionCode = (versionMajor * 10_000 + versionMinor * 100 + versionPatch) * 10_000 + versionBuild

kotlin {
    jvmToolchain(21)

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    sourceSets {
        val desktopMain by getting

        // Shared JVM code for Android + desktop (java.io / javax.crypto backup engine).
        val jvmShared by creating { dependsOn(commonMain.get()) }
        androidMain.get().dependsOn(jvmShared)
        desktopMain.dependsOn(jvmShared)

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.aznavrail.cmp)
        }

        androidMain.dependencies {
            implementation("com.github.HereLiesAz.AzNavRail:aznavrail-updates-compat:7052fedf07d3235b74c4848ab5284031393c6d5b")
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.biometric)
            implementation(libs.androidx.security.crypto)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.koin.android)
            implementation(libs.usb.serial)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(compose.uiTest)
        }

        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(compose.desktop.uiTestJUnit4)
            }
        }
    }
}

android {
    namespace = "com.hereliesaz.magnom"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.hereliesaz.magnom"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = apkVersionName
        buildConfigField("boolean", "PUBLISHED_GITHUB_BUILD", (versionBuild > 0 && providers.gradleProperty("versionBuild").isPresent && providers.environmentVariable("GITHUB_EVENT_NAME").orNull == "push" && providers.environmentVariable("GITHUB_REF").orNull == "refs/heads/main").toString())
    }

    buildFeatures { buildConfig = true }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/versions/9/previous-compilation-data.bin"
        )
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.hereliesaz.magnom.resources"
    generateResClass = always
}

compose.desktop {
    application {
        mainClass = "com.hereliesaz.magnom.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "MagNom"
            packageVersion = appVersionName
        }
    }
}
