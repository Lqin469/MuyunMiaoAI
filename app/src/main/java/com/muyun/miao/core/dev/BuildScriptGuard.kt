package com.muyun.miao.core.dev

import org.json.JSONObject

/**
 * v0.1.93：工程硬约束守卫——Android/Gradle 构建必须走项目内 build.sh，
 * 禁止 Agent 自行拼接 gradle/gradlew 构建命令（统一脚本才能保证 ARM aapt2、build-tools 覆盖与可复现）。
 */
object BuildScriptGuard {
    private val DIRECT_GRADLE_BUILD = Regex(
        "(?i)(^|[;&|]\\s*)(\\./)?(gradlew|gradle)\\b[^\\n]*(\\bassemble\\w*|\\bbuild\\b|\\binstallDebug\\b|\\banaloPublish\\b|\\btest\\b|\\bclean\\b)",
    )

    /** 若命令直接调用 Gradle 构建则返回拒绝提示，否则 null。 */
    fun rejectDirectGradle(tool: String, args: JSONObject): String? {
        if (tool !in setOf("env_call", "run", "device_shell")) return null
        val command = args.optString("command").ifBlank { args.optString("cmd") }.trim()
        if (command.isBlank()) return null
        if (command.contains("build.sh", ignoreCase = true)) return null
        if (command.contains("gradle --version", ignoreCase = true) ||
            command.contains("gradle -v", ignoreCase = true) ||
            command.contains("gradle --help", ignoreCase = true)
        ) return null
        if (!DIRECT_GRADLE_BUILD.containsMatchIn(command)) return null
        return "禁止直接拼接 Gradle 构建命令（工程硬约束）：请先把构建步骤写入项目内 build.sh（例如 应用/<项目>/build.sh 或 代码/<项目>/android/build.sh），" +
            "再通过 env_call name=android command=\"sh /root/workspace/代码/<项目>/android/build.sh\" 执行；" +
            "脚本内需先校验 aapt2/zipalign 可执行并产出 app-debug.apk。需要探测版本可用 gradle --version。"
    }

    /** 提供给 build.sh 的固定模板（供模型/文档参考）。 */
    fun buildScriptTemplate(project: String): String = """
        |#!/system/bin/sh
        |# 固定构建入口（必须经 env_call name=android 在 Alpine 容器内执行）
        |set -e
        |SDK=/root/android/sdk
        |BT=${'$'}(ls -d ${'$'}SDK/build-tools/* 2>/dev/null | sort -V | tail -n 1)
        |[ -x "${'$'}BT/aapt2" ] || { echo "BUILD_FAILED: aapt2 不可执行（需要 ARM build-tools，先 env_install env=android）"; exit 3; }
        |cd /root/workspace/代码/${'$'}{project} 2>/dev/null || true
        |gradle assembleDebug --no-daemon --console=plain 2>&1 | tail -n 120
        |test -f app/build/outputs/apk/debug/app-debug.apk
        |cp app/build/outputs/apk/debug/app-debug.apk ./app-debug.apk
        |echo "BUILD SUCCESSFUL"
    """.trimMargin()
}
