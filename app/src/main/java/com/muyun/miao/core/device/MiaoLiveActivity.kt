package com.muyun.miao.core.device

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.muyun.miao.MainActivity
import com.muyun.miao.R
import com.muyun.miao.core.device.overlay.AgentOverlayService
import com.muyun.miao.core.util.FileLogger

/**
 * 系统「实时活动」通知（替代应用内黑色灵动岛胶囊）：
 *
 * - 任务运行时发一条常驻进度通知（静默通道，无声音/震动）：标题＝当前对话，正文＝阶段与摘要，
 *   显示计时（chronometer）与不确定进度条；点击回到应用（带会话 id 时直接打开该会话）。
 * - Android 16（API 36）+ 支持提升通知的设备：附带 `android.requestPromotedOngoing`、进度样式
 *   （ProgressStyle）与状态栏短关键文字（shortCriticalText），由系统提升为 Live Update，
 *   在状态栏胶囊 / 锁屏 / 通知中心顶部展示；HyperOS 3.1+、ColorOS 16、MagicOS 10 等系统
 *   会把它直接画进系统灵动岛 / 超级岛 / 流体云。
 * - 低版本或未提升设备：自动回退为普通常驻进度通知（通知栏可见）。
 *
 * 交互设计参考 dsh-Go 的实时活动（仅参考设计，独立实现，未复制其代码）。
 * 更新节流：同一时刻只保留最新内容，两次发通知至少间隔 [MIN_GAP_MS]，避免流式 token 刷爆通知栏。
 */
object MiaoLiveActivity {
    const val CHANNEL = "miao_live"
    const val NOTIFICATION_ID = 2003

    private const val TAG = "MiaoLiveActivity"
    private const val MIN_GAP_MS = 700L
    private const val TIMEOUT_MS = 10 * 60_000L

    /** `Notification.EXTRA_REQUEST_PROMOTED_ONGOING`（SDK 36.1 才公开常量，这里直接写字面量）。 */
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val ACCENT = 0xFF4F6BED.toInt()

    data class Content(
        val title: String,
        val text: String,
        val chip: String? = null,
        val sinceMs: Long = System.currentTimeMillis(),
        val sessionId: String? = null,
    )

    private val handler: Handler by lazy {
        Handler(HandlerThread("miao-live").apply { start() }.looper)
    }

    @Volatile
    private var app: Context? = null
    @Volatile
    private var pending: Content? = null
    private var latest: Content? = null
    private var posted = false
    private var lastPostAt = 0L
    private var scheduled = false

    private val refreshRunnable = Runnable { refreshNow() }

    /** 注册渠道（在 Application 启动时调用一次即可；发通知前也会兜底创建）。 */
    fun ensureChannel(context: Context) {
        ensureChannelInner(context.applicationContext)
    }

    private fun ensureChannelInner(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            // DEFAULT 重要性：MIN 通道永远不会被系统提升为 Live Update；设为静默（无声无震动）
            val channel = NotificationChannel(
                CHANNEL,
                "实时活动",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "任务运行时在状态栏、锁屏与灵动岛显示进度"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(channel)
        }
    }

    /** 更新（或开始）实时活动：相同内容不重复发通知，两次发通知间隔至少 [MIN_GAP_MS]。 */
    fun update(context: Context, content: Content) {
        app = context.applicationContext
        pending = content
        handler.post {
            if (!scheduled) {
                scheduled = true
                val now = SystemClock.elapsedRealtime()
                val wait = (lastPostAt + MIN_GAP_MS - now).coerceAtLeast(0L)
                handler.postDelayed(refreshRunnable, wait)
            }
        }
    }

    /** 结束实时活动并移除通知。 */
    fun stop(context: Context) {
        val ctx = context.applicationContext
        app = ctx
        pending = null
        handler.post {
            handler.removeCallbacks(refreshRunnable)
            scheduled = false
            latest = null
            posted = false
            runCatching {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_ID)
            }
        }
    }

    private fun refreshNow() {
        scheduled = false
        val ctx = app ?: return
        val content = pending ?: return
        if (posted && content == latest) return
        runCatching {
            ensureChannelInner(ctx)
            postNotification(ctx, content)
        }.onSuccess {
            posted = true
            latest = content
            lastPostAt = SystemClock.elapsedRealtime()
        }.onFailure {
            FileLogger.w(TAG, "post live activity failed", it)
        }
    }

    private fun postNotification(ctx: Context, c: Content) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            c.sessionId?.takeIf { it.isNotBlank() }?.let {
                putExtra(AgentOverlayService.EXTRA_OPEN_SESSION_ID, it)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            ctx,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val segment = Notification.ProgressStyle.Segment(1).setColor(ACCENT)
            val builder = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_miao)
                .setColor(ACCENT)
                .setContentTitle(c.title)
                .setContentText(c.text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(contentIntent)
                .setWhen(c.sinceMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setTimeoutAfter(TIMEOUT_MS)
                .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
                .setStyle(
                    Notification.ProgressStyle()
                        .setProgressSegments(listOf(segment))
                        .setProgressIndeterminate(true),
                )
            c.chip?.takeIf { it.isNotBlank() }?.let { builder.setShortCriticalText(it.take(12)) }
            builder.build()
        } else {
            NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_miao)
                .setColor(ACCENT)
                .setContentTitle(c.title)
                .setContentText(c.text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(contentIntent)
                .setWhen(c.sinceMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setProgress(0, 0, true)
                .build()
        }
        nm.notify(NOTIFICATION_ID, notification)
    }
}
