package com.muyun.miao.core.device

import android.content.Context

/**
 * 统一系统命令执行（v0.1.55，参考 Aiqyll RootTool / ShizukuTool 与 dsh-Go AndroidShell 的设计）：
 * - 自动模式：有 Root 先用 Root，没有 Root 再用 Shizuku；
 * - 显式模式：root 只用 Root；shizuku 只用 Shizuku；accessibility 不执行 shell；
 * - 每次执行都做真实权限校验，未授权时返回可操作的授权提示，不伪造结果。
 */
object PrivilegedShell {
    data class Result(val ok: Boolean, val output: String, val backend: String)

    fun run(
        @Suppress("UNUSED_PARAMETER") context: Context,
        command: String,
        mode: String = "auto",
        timeoutMs: Long = 30_000L,
        onOutput: (String) -> Unit = {},
    ): Result {
        val cmd = command.trim()
        if (cmd.isBlank()) return Result(false, "缺少 command 参数（要执行的 shell 命令）", "none")
        val m = mode.trim().lowercase().ifBlank { "auto" }
        if (m == "accessibility") {
            return Result(false, "当前权限模式为「无障碍」：不执行 Shell 命令。请在 设置 → 设备控制与权限 切换为「自动」「Root」或「Shizuku」。", "none")
        }
        val rootReady = runCatching { PhoneControl.hasRoot() }.getOrDefault(false)
        val shizukuReady = runCatching { ShizukuSupport.hasPermission() }.getOrDefault(false)

        if (m == "root" || (m == "auto" && rootReady)) {
            if (!rootReady) {
                return Result(false, "未获得 Root 权限：设备未 root 或 su 未授权。请到 设置 → 设备控制与权限 检测并授权 Root，或改用 Shizuku。", "root")
            }
            val r = PhoneControl.runRootShell(cmd, timeoutMs, onOutput)
            return Result(r.ok, r.output, "root")
        }
        if (m == "shizuku" || m == "auto") {
            if (!shizukuReady) {
                val why = when {
                    m == "shizuku" -> "未获得 Shizuku 授权：请安装并启动 Shizuku，然后在 设置 → 设备控制与权限 点「授权」并在弹窗中允许。"
                    rootReady -> "Root 与 Shizuku 均执行失败：请重新授权 Root 或 Shizuku。"
                    else -> "未获得 Root 或 Shizuku 权限：自动模式下有 Root 先用 Root，否则需要 Shizuku 已授权；请到 设置 → 设备控制与权限 完成授权后重试。"
                }
                return Result(false, why, "shizuku")
            }
            val r = ShizukuSupport.runShell(cmd, timeoutMs, onOutput)
            return Result(r.ok, r.output, "shizuku")
        }
        return Result(false, "不支持的权限模式：$m（可用 auto / root / shizuku / accessibility）", "none")
    }

    fun backendLabel(backend: String): String = when (backend) {
        "root" -> "Root"
        "shizuku" -> "Shizuku"
        else -> "未执行"
    }
}
