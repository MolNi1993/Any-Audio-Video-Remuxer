import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signing key of the GitHub edition (never part of the source code):
// file "github-signing.properties" in the project folder with storeFile, storePassword, keyAlias, keyPassword.
val githubSigning = Properties().apply {
    val f = rootProject.file("github-signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "de.streamschnitt.app"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "3.0"
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        if (githubSigning.getProperty("storeFile") != null) create("github") {
            storeFile = rootProject.file(githubSigning.getProperty("storeFile"))
            storePassword = githubSigning.getProperty("storePassword")
            keyAlias = githubSigning.getProperty("keyAlias")
            keyPassword = githubSigning.getProperty("keyPassword")
        }
    }
    flavorDimensions += "edition"
    productFlavors {
        create("github") {
            dimension = "edition"
            applicationId = "app.avremuxer"
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
            buildConfigField("boolean", "FIRST_START_LANGUAGE_PICKER", "true")
            signingConfig = signingConfigs.findByName("github") ?: signingConfigs.getByName("debug")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging {
        jniLibs.useLegacyPackaging = false
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.9")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
