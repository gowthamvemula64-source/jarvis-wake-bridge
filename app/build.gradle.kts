plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "com.jarvis.wakebridge"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jarvis.wakebridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 28
        versionName = "28-test"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
dependencies {
    implementation("com.github.k2-fsa:sherpa-onnx:v1.13.5") {
        exclude(
            group = "com.github.k2-fsa.sherpa-onnx",
            module = "sherpa-onnx-jvm"
        )
    }
    }
