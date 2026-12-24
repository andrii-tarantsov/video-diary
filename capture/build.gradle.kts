// The camera. Knows nothing about the screens, the database or the server.
plugins {
    id("com.android.library")
}

android {
    namespace = "dev.videodiary.capture"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    // The noise reduction is a C library (src/main/cpp).
    ndkVersion = "30.0.16248370"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.4.5"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    // 1.8 for the audio processor of the recorder, which feeds the recognizer during a recording.
    val cameraxVersion = "1.8.0-alpha01"
    api("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-video:$cameraxVersion")
    api("androidx.lifecycle:lifecycle-common:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}
