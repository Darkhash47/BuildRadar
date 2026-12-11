plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ua.buildradar"
    compileSdk = 35

    defaultConfig {
        applicationId = "ua.buildradar"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // Release key comes from GitHub secrets (see .github/workflows/build.yml).
    // Local builds without these variables fall back to the standard debug key.
    val releaseKeystore = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                // PKCS12 key uses the same password as the store
                val pass = System.getenv("KEYSTORE_PASSWORD").orEmpty().trim()
                storePassword = pass
                keyAlias = System.getenv("KEY_ALIAS").orEmpty().trim()
                keyPassword = pass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
