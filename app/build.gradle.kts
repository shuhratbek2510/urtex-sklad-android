plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Imzo kaliti GitHub Secrets'dan keladi (KEYSTORE_B64, KEYSTORE_PASS).
// Kalit bo'lmasa, APK oddiy debug kalit bilan imzolanadi.
val ksFile = rootProject.file("release.jks")
val ksPass = System.getenv("KEYSTORE_PASS")
val hasKey = ksFile.exists() && !ksPass.isNullOrEmpty()

android {
    namespace = "uz.urtex.sklad"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.urtex.sklad"
        minSdk = 24
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    signingConfigs {
        if (hasKey) {
            create("release") {
                storeFile = ksFile
                storePassword = ksPass
                keyAlias = "urtex"
                keyPassword = ksPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasKey) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
}
