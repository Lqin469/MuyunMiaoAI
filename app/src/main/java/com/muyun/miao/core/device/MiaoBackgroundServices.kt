package com.muyun.miao.core.device

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.muyun.miao.MainActivity
import com.muyun.miao.R
import com.muyun.miao.core.model.FeatureSettings

/** 通知中心：完成通知 / 错误通知 / 后台运行与悬浮球前台服务通知（参考 dsh-Go 实时活动与完成提醒）。 */
object MiaoNotificationCenter {
    const val CHANNEL_SERVICE = "miao_service"
    const val CHANNEL_TASK = "miao_task"
    const val ID_KEEP_ALIVE = 2001
    const val ID_FLOATING_BALL = 2002
    const val ID_TASK_DONE = 1001
    const val ID_TASK_ERROR = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_SERVICE) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_SERVICE, "后台运行与悬浮球", NotificationManager.IMPORTANCE_MIN).apply {
                        description = "保持沐云杪AI 在后台运行 / 悬浮球"
                        setShowBadge(false)
                    },
                )
            }
            if (nm.getNotificationChannel(CHANNEL_TASK) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_TASK, "任务完成与提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "AI 回复完成、出错、等待确认或提问时提醒"
                    },
                )
            }
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_miao)
            .setColor(0xFF4F6BED.toInt())

    fun serviceNotification(context: Context, title: String, text: String, ongoing: Boolean = true): Notification =
        base(context, CHANNEL_SERVICE)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()

    /** 回复完成 / 出错时发送系统通知（调用方已按 feature 开关过滤；后台时调用）。 */
    fun notifyTask(context: Context, title: String, text: String, error: Boolean = false) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val n = base(context, CHANNEL_TASK)
            .setContentTitle(title)
            .setContentText(text.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.take(400)))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    context,
                    1,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify(if (error) ID_TASK_ERROR else ID_TASK_DONE, n)
        }
    }
}

/** 后台运行：前台保活服务（参考 dsh-Go 后台任务保持在线）。 */
class MiaoKeepAliveService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        return START_STICKY
    }

    private fun startAsForeground() {
        MiaoNotificationCenter.ensureChannels(this)
        val n = MiaoNotificationCenter.serviceNotification(
            this,
            "沐云杪AI 正在后台运行",
            "对话与任务保持在线，点按返回应用",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(MiaoNotificationCenter.ID_KEEP_ALIVE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(MiaoNotificationCenter.ID_KEEP_ALIVE, n)
        }
    }
}

/**
 * 悬浮球：系统悬浮窗圆球，可拖动、点按返回应用；需要「显示在其他应用上层」权限。
 * 参考 Aiqyll 悬浮球交互（拖动 + 吸附 + 点按回到应用）。
 */
class MiaoFloatingBallService : Service() {
    private var windowManager: WindowManager? = null
    private var ballView: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startAsForeground()
        addBall()
    }

    private fun startAsForeground() {
        MiaoNotificationCenter.ensureChannels(this)
        val n = MiaoNotificationCenter.serviceNotification(
            this,
            "沐云杪AI 悬浮球运行中",
            "点按悬浮球返回应用，拖动可移动位置",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(MiaoNotificationCenter.ID_FLOATING_BALL, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(MiaoNotificationCenter.ID_FLOATING_BALL, n)
        }
    }

    private fun addBall() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val size = (48 * resources.displayMetrics.density).toInt()
        val view = TextView(this).apply {
            text = "杪"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(0xFF4F6BED.toInt(), 0xFF3A55D4.toInt())
                setStroke((1.5f * resources.displayMetrics.density).toInt(), 0x66FFFFFF)
            }
            elevation = 10f
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val lp = WindowManager.LayoutParams(
            size,
            size,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (12 * resources.displayMetrics.density).toInt()
            y = (280 * resources.displayMetrics.density).toInt()
        }
        params = lp
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (kotlin.math.abs(dx) > 8f || kotlin.math.abs(dy) > 8f) moved = true
                    lp.x = startX + dx.toInt()
                    lp.y = startY + dy.toInt()
                    runCatching { wm.updateViewLayout(view, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        runCatching {
                            startActivity(
                                Intent(this@MiaoFloatingBallService, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                            )
                        }
                    } else {
                        // 吸附屏幕左右边缘
                        val dm = resources.displayMetrics
                        val mid = dm.widthPixels / 2
                        lp.x = if (lp.x + size / 2 < mid) (6 * dm.density).toInt() else dm.widthPixels - size - (6 * dm.density).toInt()
                        runCatching { wm.updateViewLayout(view, lp) }
                    }
                    true
                }
                else -> false
            }
        }
        runCatching { wm.addView(view, lp) }
        ballView = view
    }

    override fun onDestroy() {
        runCatching {
            ballView?.let { windowManager?.removeView(it) }
        }
        ballView = null
        windowManager = null
        super.onDestroy()
    }
}

/** 按功能开关同步后台/悬浮球服务。 */
object FeatureServices {
    fun setKeepAlive(context: Context, enabled: Boolean) {
        val intent = Intent(context, MiaoKeepAliveService::class.java)
        runCatching {
            if (enabled) {
                context.startForegroundService(intent)
            } else {
                context.stopService(intent)
            }
        }
    }

    fun setFloatingBall(context: Context, enabled: Boolean) {
        val intent = Intent(context, MiaoFloatingBallService::class.java)
        runCatching {
            if (enabled && Settings.canDrawOverlays(context)) {
                context.startForegroundService(intent)
            } else {
                context.stopService(intent)
            }
        }
    }

    fun sync(context: Context, features: FeatureSettings) {
        setKeepAlive(context, features.backgroundRun)
        setFloatingBall(context, features.floatingBall)
    }
}
