plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.babuai.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.babuai.app"
        minSdk = 23
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 2
        versionName = "1.1"
        buildConfigField("String", "BABU_BACKEND_URL", "\"https://babu-nexa-ai-api.onrender.com/api/chat\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures { buildConfig = true }
}
dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
if (!releaseKeystorePath.isNullOrBlank()) {
    android.signingConfigs.create("release") {
        storeFile = file(releaseKeystorePath)
        storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
        keyAlias = System.getenv("ANDROID_KEY_ALIAS")
        keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    }
    android.buildTypes.getByName("release").signingConfig = android.signingConfigs.getByName("release")
}
