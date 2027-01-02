package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** v0.5.4：内置环境手机端适配 —— 移除手机容器无法使用的 adb 依赖/别名，保留可用环境。 */
class EnvMobileAdaptTest {
    @Test fun adb_alias_removed_but_gradle_still_maps_to_android_env() {
        assertNull(DevEnvironment.aliasEnvKey("adb"))
        assertEquals("android", DevEnvironment.aliasEnvKey("gradle"))
        assertEquals("android", DevEnvironment.aliasEnvKey("sdkmanager"))
        assertEquals("reverse", DevEnvironment.aliasEnvKey("jadx"))
        assertEquals("quick", DevEnvironment.aliasEnvKey("python"))
        assertEquals("compile", DevEnvironment.aliasEnvKey("javac"))
    }

    @Test fun android_env_no_longer_requires_or_lists_adb() {
        val android = DevEnvironment.builtin("android")!!
        assertFalse("verifyCommand 不应再要求 adb", android.verifyCommand.contains("adb"))
        assertFalse("tools 不应再列出 adb", android.tools.any { it.contains("adb", ignoreCase = true) })
        assertFalse("安装脚本不应再要求 platform-tools", android.installCommand.contains("platform-tools"))
        assertFalse(android.desc.contains("platform-tools"))
    }
}
