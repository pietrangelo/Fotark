plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

android {
    namespace = "dev.fotark.esperimenti"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.fotark.esperimenti"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "m0-1"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    // Chiave pubblica di sola prova: serve a poter aggiornare l'app senza disinstallarla.
    // Non va mai usata per Fotark.
    signingConfigs.getByName("debug") {
        storeFile = file("solo-prova.keystore")
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
    }

    externalNativeBuild { cmake { path = file("src/main/c/CMakeLists.txt") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
