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
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "BABU_BACKEND_URL", "\" \"")
    }
    buildFeatures { buildConfig = true }
}
