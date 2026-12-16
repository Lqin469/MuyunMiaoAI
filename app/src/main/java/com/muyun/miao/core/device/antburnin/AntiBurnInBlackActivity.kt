package com.muyun.miao.core.device.antburnin

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.muyun.miao.core.device.MiaoServices
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 「任务运行时黑屏」的全屏黑屏页。
 *
 * 相比悬浮窗，Activity 能真正隐藏状态栏/导航栏，视觉与系统息屏一致；tap 任意位置关闭并恢复
 * 原来的界面。Activity 只负责视觉层，AI 任务仍在 MainActivity 的 ViewModel/后台进程里继续。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/presentation/AntiBurnInBlackActivity.kt
 * Modified: 去掉 Hilt 注入改为 MiaoServices 单例，其余逻辑照搬。
 */
class AntiBurnInBlackActivity : ComponentActivity() {

    private val taskRuntimeState: TaskRuntimeState
        get() = MiaoServices.taskRuntimeState
    private val settingsRepository: AntiBurnInSettingsRepository
        get() = MiaoServices.antiBurnInSettings
    private val blackState: AntiBurnInBlackState
        get() = MiaoServices.antiBurnInBlackState

    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = dismissBlack(userInitiated = true)
        })

        lifecycleScope.launch {
            combine(
                settingsRepository.modeFlow,
                taskRuntimeState.running
            ) { mode, running -> mode to running }.collect { (mode, running) ->
                if (mode != AntiBurnInSettingsRepository.MODE_TASK_BLACK || !running) {
                    dismissBlack(userInitiated = false)
                }
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            dismissBlack(userInitiated = true)
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun dismissBlack(userInitiated: Boolean) {
        if (finished) return
        finished = true
        if (userInitiated) blackState.dismissedForTask = true
        finish()
        overridePendingTransition(0, 0)
    }
}
