package com.muyun.miao.core.dev

import android.content.Context
import com.muyun.miao.core.device.MiaoAccessibilityService
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.ShizukuSupport

/**
 * 设备权限快照（v0.1.55 真实获取校验）：
 * - accessibility = 系统设置里已开启 **且** 无障碍服务实例已连接；
 * - shizuku = 服务运行（binder 存活）+ 已获得授权；
 * - root = su 探测成功且返回 uid=0。
 */
data class BuiltinPermissionSnapshot(
    val allFiles: Boolean = false,
    val accessibility: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val root: Boolean = false,
    val shizuku: Boolean = false,
    val shizukuInstalled: Boolean = false,
    val shizukuReady: Boolean = false,
)

/** 采集当前设备权限状态（真实探测；设置页/开机引导页/工作台共用）。 */
object BuiltinPermissions {
    fun snapshot(context: Context, detectRoot: Boolean = false): BuiltinPermissionSnapshot {
        val app = context.applicationContext
        val a11yEnabled = runCatching { PhoneControl.accessibilityEnabled(app) }.getOrDefault(false)
        return BuiltinPermissionSnapshot(
            allFiles = runCatching { PhoneControl.hasAllFilesAccess(app) }.getOrDefault(false),
            accessibilityEnabled = a11yEnabled,
            accessibility = a11yEnabled && MiaoAccessibilityService.isConnected(),
            shizukuInstalled = runCatching { PhoneControl.isShizukuInstalled(app) }.getOrDefault(false),
            shizukuReady = runCatching { ShizukuSupport.isReady() }.getOrDefault(false),
            shizuku = runCatching { PhoneControl.hasShizukuAccess() }.getOrDefault(false),
            root = if (detectRoot) runCatching { PhoneControl.hasRoot() }.getOrDefault(false) else false,
        )
    }
}
