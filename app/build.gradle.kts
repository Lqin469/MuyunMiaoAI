// ============================================================
// app/build.gradle.kts — 全新单模块 Compose 应用（MVP）
// ============================================================

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.muyun.miao"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.muyun.miao"
        minSdk = 26
        targetSdk = 36
        versionCode = 54
        versionName = "0.1.53"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }

    // PRoot 二进制需解压到 nativeLibraryDir 才能被 exec（真实 Linux 环境基础）
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // Go 构建的 LOCAmcp 可执行文件以 .so 随包，禁止 NDK strip 破坏
            keepDebugSymbols += "**/liblocamcp.so"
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
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.shizuku.aidl)
    implementation(libs.shizuku.shared)
}
