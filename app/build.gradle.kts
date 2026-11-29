plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ricklou.easycopy"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ricklou.easycopy"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "1.15"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // No signing keystore is bundled. To sign a release, provide your own keystore
            // through a signingConfig (for example, read from environment variables or gradle.properties).
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // 按 ABI 分包输出：arm(armeabi-v7a) / arm64(arm64-v8a) / x64(x86_64) / universal
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = true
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

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
