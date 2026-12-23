package com.muyun.miao.core.dev

import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** v0.1.93：工程硬约束——Android/Gradle 构建必须走 build.sh。 */
class BuildScriptGuardTest {
    @Test
    fun directGradleBuildCommandIsRejected() {
        val args = JSONObject().put("name", "android").put("command", "cd /root/workspace/代码/App && gradle assembleDebug --no-daemon")
        assertNotNull(BuildScriptGuard.rejectDirectGradle("env_call", args))
        val runArgs = JSONObject().put("command", "./gradlew build")
        assertNotNull(BuildScriptGuard.rejectDirectGradle("run", runArgs))
    }

    @Test
    fun buildScriptAndVersionProbeAreAllowed() {
        val script = JSONObject().put("name", "android").put("command", "sh /root/workspace/代码/App/android/build.sh")
        assertNull(BuildScriptGuard.rejectDirectGradle("env_call", script))
        val probe = JSONObject().put("command", "gradle --version")
        assertNull(BuildScriptGuard.rejectDirectGradle("env_call", probe))
        val read = JSONObject().put("path", "build.gradle")
        assertNull(BuildScriptGuard.rejectDirectGradle("read_file", read))
    }
}
