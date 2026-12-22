plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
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

        fun config(name: String) = (project.findProperty(name) as String?) ?: System.getenv(name) ?: ""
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
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":design"))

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

    // Video playback
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Video frame previews in the list
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    testImplementation("junit:junit:4.13.2")

    // Smoke test on an emulator
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
