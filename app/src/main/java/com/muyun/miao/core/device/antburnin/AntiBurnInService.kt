package com.muyun.miao.core.device.antburnin

import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.muyun.miao.MainActivity
import com.muyun.miao.R
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** 扫描线颜色（红 / 绿 / 蓝 / 黄 / 青 / 品红），每完成一次扫描轮换一个。 */
private val LINE_COLORS = intArrayOf(
    0xFFFF0000.toInt(),
    0xFF00FF00.toInt(),
    0xFF0000FF.toInt(),
    0xFFFFFF00.toInt(),
    0xFF00FFFF.toInt(),
    0xFFFF00FF.toInt()
)

/**
 * 「防烧屏」前台服务，按模式与任务运行状态控制悬浮窗：
 *
 * - [AntiBurnInSettingsRepository.MODE_ALWAYS]：进 App 即显示扫描线；
 * - [AntiBurnInSettingsRepository.MODE_TASK]：仅 AI 任务运行时显示扫描线；
 * - [AntiBurnInSettingsRepository.MODE_TASK_BLACK]：任务运行时全屏黑屏（点击一下屏幕临时点亮，
 *   任务结束自动移除）。
 *
 * 模式与参数变化实时生效（无需重启开关）。悬浮窗为 TYPE_APPLICATION_OVERLAY（需
 * SYSTEM_ALERT_WINDOW 权限）。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/domain/service/AntiBurnInService.kt
 * Modified: 去掉 Hilt 注入改为 MiaoServices 单例；通知小图标换为应用自有图标；其余逻辑照搬。
 */
class AntiBurnInService : Service() {

    private val settingsRepository: AntiBurnInSettingsRepository
        get() = MiaoServices.antiBurnInSettings
    private val taskRuntimeState: TaskRuntimeState
        get() = MiaoServices.taskRuntimeState
    private val blackState: AntiBurnInBlackState
        get() = MiaoServices.antiBurnInBlackState

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var lineView: LineView? = null
    private var blackView: View? = null
    private var scanThread: Thread? = null


    @Volatile
    private var scanning = false

    @Volatile
    private var lineHeight = AntiBurnInSettingsRepository.DEFAULT_LINE_HEIGHT

    @Volatile
    private var interval = AntiBurnInSettingsRepository.DEFAULT_INTERVAL

    @Volatile
    private var speed = AntiBurnInSettingsRepository.DEFAULT_SPEED

    override fun onCreate() {
        super.onCreate()
        FileLogger.i(TAG, "Service created")
        serviceScope.launch {
            settingsRepository.lineHeightFlow.collectLatest { lineHeight = it }
        }
        serviceScope.launch {
            settingsRepository.intervalFlow.collectLatest { interval = it }
        }
        serviceScope.launch {
            settingsRepository.speedFlow.collectLatest { speed = it }
        }
        serviceScope.launch {
            combine(settingsRepository.modeFlow, taskRuntimeState.running) { mode, running ->
                mode to running
            }.collectLatest { (mode, running) ->
                applyState(mode, running)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        if (!Settings.canDrawOverlays(this)) {
            FileLogger.w(TAG, "Overlay permission missing, stopping service")
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // 用户从最近任务划掉 App 后保持防烧屏运行：重启服务自身（服务仍在运行时的重复调用是幂等的）。
        // Android 12+ 对后台启动前台服务有限制，失败仅记录日志，不让进程崩溃。
        val restartIntent = Intent(this, AntiBurnInService::class.java)
        runCatching { startForegroundService(restartIntent) }
            .onFailure { FileLogger.w(TAG, "restart after task removal failed", it) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopScan()
        removeLineOverlay()
        removeBlackOverlay()
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
        FileLogger.i(TAG, "Service destroyed")
    }

    /** 根据模式与任务运行状态切换扫描线 / 黑屏层。 */
    private fun applyState(mode: Int, running: Boolean) {
        if (mode != AntiBurnInSettingsRepository.MODE_TASK_BLACK) {
            blackState.dismissedForTask = false
        }
        when (mode) {
            AntiBurnInSettingsRepository.MODE_ALWAYS -> {
                removeBlackOverlay()
                if (lineView == null) addLineOverlay()
                startScan()
            }
            AntiBurnInSettingsRepository.MODE_TASK -> {
                removeBlackOverlay()
                if (running) {
                    if (lineView == null) addLineOverlay()
                    startScan()
                } else {
                    stopScan()
                    removeLineOverlay()
                }
            }
            AntiBurnInSettingsRepository.MODE_TASK_BLACK -> {
                stopScan()
                removeLineOverlay()
                if (running && !blackState.dismissedForTask) {
                    removeBlackOverlay()
                    if (!launchBlackActivity()) {
                        if (blackView == null) addBlackOverlay()
                    }
                } else {
                    removeBlackOverlay()
                }
                if (!running) blackState.dismissedForTask = false
            }
            else -> {
                stopScan()
                removeLineOverlay()
                removeBlackOverlay()
            }
        }
    }

    /** 添加全屏扫描线悬浮窗并启动扫描线程。 */
    private fun addLineOverlay() {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = LineView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WINDOW_FLAGS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess {
                lineView = view
                startScan()
            }
            .onFailure {
                FileLogger.e(TAG, "add overlay view failed", it)
            }
    }

    private fun removeLineOverlay() {
        val view = lineView ?: return
        lineView = null
        runCatching {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        }.onFailure { FileLogger.w(TAG, "remove overlay view failed", it) }
    }

    /**
     * 添加全屏纯黑悬浮窗：不透明覆盖整个屏幕，可触摸（点一下临时移除点亮屏幕），
     * 不抢输入焦点。
     */
    private fun addBlackOverlay() {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = View(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    blackState.dismissedForTask = true
                    removeBlackOverlay()
                }
                true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            BLACK_WINDOW_FLAGS,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess { blackView = view }
            .onFailure {
                FileLogger.e(TAG, "add black overlay failed", it)
                blackView = null
            }
    }

    private fun removeBlackOverlay() {
        val view = blackView ?: return
        blackView = null
        runCatching {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(view)
        }.onFailure { FileLogger.w(TAG, "remove black overlay failed", it) }
    }

    /** 启动全屏黑屏 Activity；后台启动被 ROM 拦截时返回 false，回退悬浮窗。 */
    private fun launchBlackActivity(): Boolean {
        val intent = Intent(this, AntiBurnInBlackActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        val options = ActivityOptions.makeBasic()
            .setLaunchDisplayId(Display.DEFAULT_DISPLAY)
            .toBundle()
        return runCatching { startActivity(intent, options); true }
            .onFailure { FileLogger.w(TAG, "launch black activity failed", it) }
            .getOrDefault(false)
    }

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
    }

    /** 启动扫描线程：每帧（16ms）步进 height / (speed * 1000 / 16) px。 */
    private fun startScan() {
        if (scanning) return
        val view = lineView ?: return
        scanning = true
        scanThread = Thread {
            var colorIndex = 0
            try {
                while (scanning) {
                    val height = resources.displayMetrics.heightPixels.toFloat()
                    val step = height / (speed.coerceAtLeast(0.01f) * 1000f / FRAME_INTERVAL_MS)
                    view.lineColor = LINE_COLORS[colorIndex % LINE_COLORS.size]
                    view.lineVisible = true
                    var y = 0f
                    while (y <= height && scanning) {
                        view.lineY = y
                        view.lineHeightPx = lineHeight.toFloat()
                        view.postInvalidate()
                        Thread.sleep(FRAME_INTERVAL_MS)
                        y += step
                    }
                    if (!scanning) break
                    view.lineVisible = false
                    view.postInvalidate()
                    Thread.sleep(interval.coerceAtLeast(1) * 1000L)
                    colorIndex++
                }
            } catch (_: InterruptedException) {
                // stopScan() 中断本线程，直接退出
            }
        }.apply {
            name = "AntiBurnInScan"
            start()
        }
    }

    private fun stopScan() {
        scanning = false
        scanThread?.interrupt()
        scanThread = null
    }

    /**
     * 进入前台并展示通知。startForeground 在 Android 12+ 后台场景可能抛
     * ForegroundServiceStartNotAllowedException，此处捕获仅记录，不让进程崩溃。
     */
    private fun ensureForeground() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_miao)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_anti_burn_in_running))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
        runCatching { startForeground(NOTIFICATION_ID, notification) }
            .onFailure { FileLogger.e(TAG, "startForeground failed", it) }
    }

    /** 全屏透明层，只负责在需要时画一条水平线；字段可被扫描线程安全更新。 */
    private class LineView(context: Context) : View(context) {
        @Volatile
        var lineY: Float = 0f

        @Volatile
        var lineColor: Int = LINE_COLORS[0]

        @Volatile
        var lineHeightPx: Float = 1f

        @Volatile
        var lineVisible: Boolean = false

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!lineVisible) return
            paint.color = lineColor
            paint.strokeWidth = lineHeightPx
            canvas.drawLine(0f, lineY, width.toFloat(), lineY, paint)
        }
    }

    companion object {
        private const val TAG = "AntiBurnInService"
        private const val NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "anti_burn_in_service"
        private const val FRAME_INTERVAL_MS = 16L

        /** 扫描线窗口标志：不可聚焦 + 不可触摸 + 越过系统装饰全屏布局。 */
        private val WINDOW_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        /** 黑屏窗口标志：不可聚焦（不抢输入）+ 全屏布局，但可触摸（点击点亮）。 */
        private val BLACK_WINDOW_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    }
}

/** 按持久化模式启停防烧屏服务；无悬浮窗权限时不启动，等授权回前台再补启。 */
fun applyAntiBurnMode(context: Context, mode: Int) {
    val intent = Intent(context, AntiBurnInService::class.java)
    if (mode == AntiBurnInSettingsRepository.MODE_OFF) {
        context.stopService(intent)
        return
    }
    if (!Settings.canDrawOverlays(context)) return
    runCatching { ContextCompat.startForegroundService(context, intent) }
        .onFailure { FileLogger.w("AntiBurnIn", "start anti-burn service failed", it) }
}
