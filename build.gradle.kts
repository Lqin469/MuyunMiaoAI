// ============================================================
// build.gradle.kts（根）— 只声明插件版本，不写业务
// ============================================================

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
