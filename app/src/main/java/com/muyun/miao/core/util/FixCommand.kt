package com.muyun.miao.core.util

/**
 * v0.4.2：从工具报错文本中提取可执行的修复入口（纯逻辑可单测）。
 * - [extractShellCommand]：提取 APK 私有目录等场景给出的 `device_shell command="..."` 片段，供一键复制；
 * - [needsPermissionAction]：识别共享存储 / 安装未知应用 / 无障碍等权限缺失提示，引导去系统授权页。
 */
object FixCommand {
    private val shellCmd = Regex("device_shell\\s+command\\s*=\\s*\"[^\"]+\"")

    fun extractShellCommand(text: String): String? {
        if (text.isBlank()) return null
        return shellCmd.find(text)?.value?.trim()?.takeIf { it.isNotBlank() }
    }

    /** v0.4.4：设备链路/服务类报错（无障碍、Shizuku、root、设备离线）→ 提供「检查设备」入口。 */
    fun needsDeviceCheck(text: String): Boolean {
        if (text.isBlank()) return false
        if (extractShellCommand(text) != null) return false
        return listOf(
            "无障碍未开启", "无障碍服务", "无障碍未授权", "无障碍已关闭",
            "Shizuku", "shizuku", "设备未连接", "设备离线", "设备已断开",
            "root 未授权", "Root 未授权", "未获得 root", "未获得 Root",
        ).any { text.contains(it) }
    }

    fun needsPermissionAction(text: String): Boolean {
        if (text.isBlank()) return false
        return listOf(
            "所有文件访问权限",
            "安装未知应用",
            "未授予",
            "缺少「",
            "请到 设置 →",
            "请到「设置",
            "无障碍未开启",
        ).any { text.contains(it) }
    }
}
