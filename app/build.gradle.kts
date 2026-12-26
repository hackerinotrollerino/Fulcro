import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firma fuori da git: keystore.properties (ignorato) oppure variabili d'ambiente FULCRO_*.
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    listOf("storeFile", "storePassword", "keyAlias", "keyPassword").forEach { key ->
        System.getenv("FULCRO_" + key.uppercase())?.takeIf { it.isNotEmpty() }?.let { setProperty(key, it) }
    }
}

android {
    namespace = "io.github.hackerinotrollerino.fulcro"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.hackerinotrollerino.fulcro"
        minSdk = 31
        targetSdk = 36
        versionCode = providers.gradleProperty("fulcro.codice").get().toInt()
        versionName = providers.gradleProperty("fulcro.versione").get()
        // I Pixel sono arm64: le altre architetture solo appesantirebbero l'APK. L'emulatore del PC è x86_64, e si aggiunge
        // nella versione di prova o con -Pfulcro.emulatore.
        ndk {
            abiFilters += "arm64-v8a"
            if (providers.gradleProperty("fulcro.emulatore").isPresent) abiFilters += "x86_64"
        }
    }

    signingConfigs {
        if (!signing.isEmpty) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { ndk { abiFilters += "x86_64" } }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (!signing.isEmpty) signingConfig = signingConfigs.getByName("release")
            vcsInfo.include = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions { unitTests.isReturnDefaultValues = true }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    implementation(project(":updates"))
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("androidx.wear:wear-remote-interactions:1.2.0")
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    // I componenti Expressive sono pubblici dalla 1.5: la versione del BOM e' ancora la 1.4.
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.google.android.filament:filament-android:1.82.0")
    implementation("com.google.android.filament:gltfio-android:1.82.0")
    implementation("com.google.android.filament:filament-utils-android:1.82.0")

    testImplementation("junit:junit:4.13.2")
}
