package com.muyun.miao.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.2：报错一键修复入口（复制修复命令 / 去授权判定）。 */
class FixCommandTest {
    @Test fun extractsDeviceShellCommandFromApkError() {
        val msg = "APK 不存在或不可读：/data/app/com.x/base.apk。私有目录 APK 未能自动复制，请先执行：" +
            "device_shell command=\"mkdir -p /storage/emulated/0/Mychangwu/其他 && cp /data/app/com.x/base.apk /storage/emulated/0/Mychangwu/其他/\"，再传 /storage/emulated/0/Mychangwu/其他/base.apk"
        assertEquals(
            "device_shell command=\"mkdir -p /storage/emulated/0/Mychangwu/其他 && cp /data/app/com.x/base.apk /storage/emulated/0/Mychangwu/其他/\"",
            FixCommand.extractShellCommand(msg),
        )
    }

    @Test fun returnsNullWhenNoShellCommand() {
        assertNull(FixCommand.extractShellCommand("APK 不存在或不可读：应用/app-debug.apk。请用 list_files 确认路径"))
        assertNull(FixCommand.extractShellCommand(""))
    }

    @Test fun detectsPermissionFixHints() {
        assertTrue(FixCommand.needsPermissionAction("写入共享存储需要「所有文件访问权限」：请到 设置 → 设备控制与权限 授权后重试"))
        assertTrue(FixCommand.needsPermissionAction("未允许「安装未知应用」权限。请在系统设置 → 应用 → 沐云杪AI → 安装未知应用 中开启后重试"))
        assertFalse(FixCommand.needsPermissionAction("工具执行成功"))
        assertFalse(FixCommand.needsPermissionAction("网络连接超时"))
    }

    @Test fun detectsDeviceAndServiceErrorsForCheckEntry() {
        assertTrue(FixCommand.needsDeviceCheck("无障碍未开启，无法执行手势"))
        assertTrue(FixCommand.needsDeviceCheck("Shizuku 未授权，请先授权"))
        assertTrue(FixCommand.needsDeviceCheck("设备未连接，请检查无线调试"))
        assertFalse(FixCommand.needsDeviceCheck("APK 不存在或不可读：应用/app-debug.apk"))
        // 已给出复制命令时优先复制命令，不再重复给检查设备
        assertFalse(FixCommand.needsDeviceCheck("Shizuku 未授权。请先执行：device_shell command=\"echo hi\""))
    }
}
