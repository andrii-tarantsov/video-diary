// Storage on the phone and the synchronisation with the server. Implements the contracts of :domain.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "dev.videodiary.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        // Addresses and public identifiers of the server project, from gradle.properties or the environment.
        // Without SERVER_URL the app works on the phone only.
        fun config(name: String) = (project.findProperty(name) as String?) ?: System.getenv(name) ?: ""
        listOf(
            "SERVER_URL", "FIREBASE_PROJECT_ID", "FIREBASE_APP_ID", "FIREBASE_API_KEY", "GOOGLE_WEB_CLIENT_ID",
            // Token for the local dev server (backend/src/test, DevServer.kt); replaces the Google sign-in.
            "DEV_TOKEN",
        ).forEach { buildConfigField("String", it, "\"${config(it)}\"") }
    }
    buildFeatures { buildConfig = true }
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":domain"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    // Local storage
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")

    // Synchronisation with the server
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    // Sign-in with Google through Identity Platform
    implementation("com.google.firebase:firebase-auth:24.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Speech to text on the phone (beta)
    implementation("com.google.mlkit:genai-speech-recognition:1.0.0-beta1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
