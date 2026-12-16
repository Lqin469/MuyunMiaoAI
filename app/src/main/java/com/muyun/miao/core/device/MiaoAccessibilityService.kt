package com.muyun.miao.core.device

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * 无障碍服务（参考 Aiqyll 无障碍能力接入）：
 * 提供全局动作（返回 / 主页 / 最近任务 / 通知栏），供「手机控制」在无 Root/Shizuku 时执行基础手机操作。
 * 需用户在系统无障碍设置中手动开启。
 */
class MiaoAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MiaoAccessibilityService? = null
            private set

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

        fun perform(action: Int): Boolean = instance?.performGlobalAction(action) ?: false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
}
