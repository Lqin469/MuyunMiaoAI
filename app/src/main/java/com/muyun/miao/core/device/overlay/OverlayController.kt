package com.muyun.miao.core.device.overlay

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.muyun.miao.core.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 悬浮窗服务启停的唯一收口。
 *
 * 为什么要有这一层：启动条件有三条（总开关、悬浮窗权限、服务是否已在跑），
 * 而调它的一方有两处（任务开始的 ViewModel、设置页改开关）。两处各写一遍 Intent +
 * 权限判断，迟早出现"设置里关了但 ViewModel 又给拉起来"的矛盾。
 *
 * 只在**用户于本 App 内发起任务**这条路径上启动（Android 12+ 后台启动前台服务会抛异常，
 * 服务里自启也可能被系统拒绝并计入滥用）；其余时机一律不主动拉起。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/domain/OverlayController.kt
 * Modified: 去掉 Hilt 注解与 @ApplicationContext，由 MiaoServices 构造单例；其余逻辑照搬。
 */
class OverlayController(
    private val context: Context,
    private val settings: OverlaySettingsRepository,
    private val feed: OverlayFeed
) {
    private companion object {
        const val TAG = "OverlayController"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 任务开始处调用：条件不满足就静默跳过（没有权限时不该打扰用户，设置页会引导）。 */
    fun start() {
        scope.launch {
            if (!settings.enabledFlow.first()) return@launch
            if (!hasOverlayPermission(context)) return@launch
            if (AgentOverlayService.isRunning) return@launch
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AgentOverlayService::class.java)
                )
            }.onFailure { FileLogger.w(TAG, "启动悬浮窗服务失败: ${it.message}") }
        }
    }

    fun stop() {
        runCatching { context.stopService(Intent(context, AgentOverlayService::class.java)) }
        feed.clear()
    }

    /** 设置变更后同步：关了要立刻停，开了且已授权才起。 */
    fun syncFromSettings(enabled: Boolean) {
        if (enabled) start() else stop()
    }
}
