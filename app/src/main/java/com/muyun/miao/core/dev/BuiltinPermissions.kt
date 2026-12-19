package com.muyun.miao.core.dev

import android.content.Context
import com.muyun.miao.core.device.PhoneControl

/** 设备权限快照：用于设备控制设置页与工作台展示直连工具所需权限状态（v0.1.54 起不再服务 MCP 内置工具）。 */
data class BuiltinPermissionSnapshot(
    val allFiles: Boolean = false,
    val accessibility: Boolean = false,
    val root: Boolean = false,
    val shizuku: Boolean = false,
)

/** 采集当前设备权限状态：所有文件访问 / 无障碍 / Root / Shizuku。 */
object BuiltinPermissions {
    fun snapshot(context: Context, detectRoot: Boolean = false): BuiltinPermissionSnapshot {
        val app = context.applicationContext
        return BuiltinPermissionSnapshot(
            allFiles = runCatching { PhoneControl.hasAllFilesAccess(app) }.getOrDefault(false),
            accessibility = runCatching { PhoneControl.accessibilityEnabled(app) }.getOrDefault(false),
            shizuku = runCatching { PhoneControl.hasShizukuAccess() }.getOrDefault(false),
            root = if (detectRoot) runCatching { PhoneControl.hasRoot() }.getOrDefault(false) else false,
        )
    }
}
