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
        versionCode = 100
        versionName = "0.1.99"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        // v0.1.60：版本号收口到 BuildConfig.VERSION_NAME，避免各协议 UA/版本号散落不一致
        buildConfig = true
    }

    // PRoot 二进制需解压到 nativeLibraryDir 才能被 exec（真实 Linux 环境基础）
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // v0.1.78：单测 worker 显式指定 UTF-8（中文路径下 ClassNotFoundException 的根因是 gradle.properties 里
    // daemon 的 -Dfile.encoding=UTF-8 与 java 启动器读取 @argfile 的本地编码不一致，已在 gradle.properties 修正）
    testOptions {
        unitTests.all { test ->
            test.jvmArgs("-Dfile.encoding=UTF-8")
        }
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
    implementation(libs.mlkit.text.chinese)
    implementation(libs.rhino)
    // v0.1.95：内置本地语音识别（Vosk 离线中文小模型 + JNA，不接入任何云端语音识别服务）
    implementation(files("libs/vosk-android-0.3.47.aar"))
    implementation(files("libs/jna-5.13.0.aar"))
    // v0.1.60：纯逻辑单元测试（工具解析 / 协议解码 / 路径防护）；org.json 随仓库存放 app/testLibs，离线可用
    testImplementation("junit:junit:4.13.2")
    testImplementation(files("testLibs/json-20240303.jar"))
}
