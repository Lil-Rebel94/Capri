plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "dev.capri.companion"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.capri.companion"
        manifestPlaceholders["appLabel"] = "Capri"
        minSdk = 28
        targetSdk = 35
        versionCode = providers.gradleProperty("capriVersionCode").orNull?.toInt() ?: 1
        versionName = "0.1.0"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
            }
        }
    }
    buildTypes {
        getByName("debug") {
            // Keep the already-installed first prototype intact. Preview builds
            // install side-by-side, while the cached debug key keeps later previews
            // updateable without uninstalling or losing app-private data.
            applicationIdSuffix = ".preview"
            manifestPlaceholders["appLabel"] = "Capri"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}
dependencies {
    implementation("androidx.biometric:biometric:1.1.0")
    // Pinned upstream Android AAR; Gradle dependency verification pins its SHA-256.
    implementation("com.k2fsa:sherpa-onnx:2.0.1@aar")
    testImplementation("junit:junit:4.13.2")
    // Android's built-in org.json is a stub in local JVM tests; use a real implementation.
    testImplementation("org.json:json:20240303")
}
