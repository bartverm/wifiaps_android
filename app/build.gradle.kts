plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.wifiaps"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.wifiaps"
        minSdk = 29
        targetSdk = 35
        versionCode = 2
        versionName = "0.2"
    }

    // Release key: WIFIAPS_KEYSTORE, WIFIAPS_KEYSTORE_PASSWORD and WIFIAPS_KEY_ALIAS in ~/.gradle/gradle.properties
    // (never in this repo). Without them a release build is signed with the debug key, so a clone still builds.
    val keystore = providers.gradleProperty("WIFIAPS_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = providers.gradleProperty("WIFIAPS_KEYSTORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("WIFIAPS_KEY_ALIAS").getOrElse("wifiaps")
            keyPassword = storePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug").also {
                logger.warn("wifiaps: no WIFIAPS_KEYSTORE set, signing the release build with the debug key")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // oui.bin is gzipped already; it is named .bin because the build unpacks .gz assets
    androidResources { noCompress += "bin" }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    testImplementation("junit:junit:4.13.2")
}
