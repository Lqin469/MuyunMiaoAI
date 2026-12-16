package com.muyun.miao.core.device

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.muyun.miao.MainActivity
import com.muyun.miao.R
import com.muyun.miao.core.model.FeatureSettings

/** 通知中心：完成通知 / 错误通知 / 后台运行与悬浮窗服务的常驻通知。 */
object MiaoNotificationCenter {
    const val CHANNEL_SERVICE = "miao_service"
    const val CHANNEL_TASK = "miao_task"
    /** 防烧屏服务渠道（Aiqyll 移植，服务里写死同名）。 */
    const val CHANNEL_ANTI_BURN_IN = "anti_burn_in_service"
    /** 悬浮窗助手渠道（Aiqyll 移植，AgentOverlayService.CHANNEL_ID 同名）。 */
    const val CHANNEL_OVERLAY = "agent_overlay"
    const val ID_KEEP_ALIVE = 2001
    const val ID_TASK_DONE = 1001
    const val ID_TASK_ERROR = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        // 实时活动通知渠道（系统灵动岛 / 状态栏进度）
        runCatching { MiaoLiveActivity.ensureChannel(context) }
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_SERVICE) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_SERVICE, "后台运行", NotificationManager.IMPORTANCE_MIN).apply {
                        description = "保持沐云杪AI 在后台运行"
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
            // 防烧屏服务：静默常驻通知（Aiqyll 移植）
            if (nm.getNotificationChannel(CHANNEL_ANTI_BURN_IN) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ANTI_BURN_IN,
                        context.getString(R.string.notification_channel_anti_burn_in),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = context.getString(R.string.notification_channel_anti_burn_in_desc)
                        setShowBadge(false)
                    },
                )
            }
            // 悬浮窗助手：静默常驻通知（Aiqyll 移植）
            if (nm.getNotificationChannel(CHANNEL_OVERLAY) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_OVERLAY,
                        context.getString(R.string.overlay_notification_channel),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = context.getString(R.string.overlay_notification_channel_desc)
                        setShowBadge(false)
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

/** 按功能开关同步后台保活服务（悬浮球/悬浮窗已改由 Aiqyll 移植的 AgentOverlayService 承担）。 */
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

    fun sync(context: Context, features: FeatureSettings) {
        setKeepAlive(context, features.backgroundRun)
    }
}
