plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "dev.videodiary"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.videodiary"
        minSdk = 26
        targetSdk = 35
        // Build number from GitHub Actions. Installing over an older build also requires
        // both builds to be signed with the same key (see signingConfigs below).
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.1.0"

        // Addresses and public identifiers of the server project, from gradle.properties or the environment.
        // Without SERVER_URL the app works on the phone only.
        fun config(name: String) = (project.findProperty(name) as String?) ?: System.getenv(name) ?: ""
        listOf(
            "SERVER_URL", "FIREBASE_PROJECT_ID", "FIREBASE_APP_ID", "FIREBASE_API_KEY", "GOOGLE_WEB_CLIENT_ID",
            // Token for the local dev server (backend/src/test, DevServer.kt); replaces the Google sign-in.
            "DEV_TOKEN",
        ).forEach { buildConfigField("String", it, "\"${config(it)}\"") }
        manifestPlaceholders["cleartext"] = config("DEV_TOKEN").isNotEmpty()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // A permanent key, if provided by the environment; otherwise the default debug key is used.
    val keystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    if (!keystorePath.isNullOrEmpty()) {
        val password = System.getenv("SIGNING_STORE_PASSWORD")
        val permanent = signingConfigs.create("permanent") {
            storeFile = file(keystorePath)
            storePassword = password
            keyAlias = "videodiary"
            keyPassword = password
        }
        buildTypes.getByName("debug").signingConfig = permanent
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Camera and video recording
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-video:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Local storage
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Video playback
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Video frame previews in the list
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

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

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")

    // Smoke test on an emulator
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
