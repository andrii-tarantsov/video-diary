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
    // This module only puts the layers together.
    implementation(project(":ui"))
    implementation(project(":data"))

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Preview pictures are taken from video files
    implementation("io.coil-kt:coil:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    // Smoke test on an emulator
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
