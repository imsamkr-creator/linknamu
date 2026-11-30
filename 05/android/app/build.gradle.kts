plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.timevoice.poc"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.timevoice.poc"
        minSdk = 26
        // 35 이상이어야 Android 15의 BOOT_COMPLETED FGS 제한이 적용된다 (PoC 항목 f)
        targetSdk = 35
        versionCode = 1
        versionName = "0.1-poc"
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media:media:1.7.0")
}
