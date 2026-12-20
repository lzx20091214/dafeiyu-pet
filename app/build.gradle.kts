plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dafeiyu.pet"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.dafeiyu.pet"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.2"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    // 只留真机用的两种 ABI，APK 从 124MB 降到 ~78MB
    // （模拟器要跑的话把 x86_64 加回来）
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // 模型是二进制，别让 aapt 压缩（否则运行时要先解压，慢还占空间）
    androidResources {
        noCompress += listOf("onnx", "bin", "txt")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 网络
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Sherpa-ONNX：KWS 唤醒 + 离线 ASR（JitPack 官方 aar，内含四种 ABI 的 .so）
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.8")
}
