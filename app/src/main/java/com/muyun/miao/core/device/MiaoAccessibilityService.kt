package com.muyun.miao.core.device

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * 无障碍服务（参考 Aiqyll 无障碍能力接入）：
 * 用于检测无障碍服务是否已开启（内置屏幕输入能力的权限来源）；具体输入/全局操作由内置逆向与系统能力工具执行。
 */
class MiaoAccessibilityService : AccessibilityService() {

    companion object {
        /** 当前无障碍服务是否已在系统设置中启用。 */
        fun isEnabled(context: Context): Boolean = runCatching {
            val expected = ComponentName(context, MiaoAccessibilityService::class.java)
            val raw = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            raw.split(':').any { item ->
                ComponentName.unflattenFromString(item)?.let { it == expected } ?: false
            }
        }.getOrDefault(false)

    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
}
