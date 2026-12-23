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
import android.provider.Settings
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
 * v0.1.45 修复「灵动岛不显示 / 实时数据不刷新」：
 * 1) 发通知前校验通知权限（POST_NOTIFICATIONS + 系统通知总开关），未授权直接跳过并记日志，不再静默空转；
 * 2) 发完校验系统是否真的存在这条通知（`activeNotifications`），不存在则不标记为已发布；
 * 3) 内容没变但通知已被系统超时/用户划掉时也会补发（原来 `posted && content == latest` 直接 return，
 *    通知一旦消失就再也回不来）；
 * 4) 渠道若被旧版本建成了 IMPORTANCE_MIN（永远不会被提升为 Live Update），删除后按 DEFAULT 重建；
 * 5) 提供 [status] 与 [openPromotionSettings]，设置页可显示状态并引导用户开启「实时活动」提升授权。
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
        /** v0.1.56：已完成操作步数与预计总步数（用于灵动岛/实时活动步数进度条）。 */
        val step: Int = 0,
        val totalSteps: Int = 0,
        /** 任务形态：running / waiting / done / failed（参考 dsh-Go LiveContent.Kind）。 */
        val kind: String = "running",
        /** v0.1.64：当前阶段短标签（思考中 / 生成回复 / 执行工具 / 等待确认 / 持续执行等）。 */
        val phase: String = "",
        /** v0.1.64：当前步骤关键详情（工具名 / 文件 / 校验结果等）。 */
        val detail: String = "",
        /** v0.1.64：当前模型与供应商信息，在通知副标题中展示。 */
        val model: String = "",
        val provider: String = "",
        /** v0.1.64：排队等待发送的消息数（有则显示在副标题）。 */
        val queued: Int = 0,
        /** v0.1.88：AI 开发进度总结（已写入文件数 / 工具次数 / 失败数 / APK 产物等），通知与灵动岛显示。 */
        val summary: String = "",
    )

    /** 实时活动可用性快照（设置页展示与引导用）。 */
    data class Status(
        /** 系统通知总开关 + POST_NOTIFICATIONS 运行时权限。 */
        val notificationsEnabled: Boolean,
        /** 系统是否支持 Live Update（Android 16 / API 36+）。 */
        val liveUpdateSupported: Boolean,
        /** 应用是否被允许发布「提升型」通知（用户可在系统设置里关）。 */
        val canPromote: Boolean,
        /** 最近一次发出的通知是否满足提升结构要求（null＝还没发过）。 */
        val lastPromotable: Boolean? = null,
        /** 当前是否真的有一条实时活动通知在系统里。 */
        val active: Boolean = false,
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

    @Volatile
    private var lastPromotable: Boolean? = null

    /** 通知权限被拦时只记一次日志，避免流式期间每 700ms 刷一条。 */
    @Volatile
    private var blockedLogged = false

    private val refreshRunnable = Runnable { refreshNow() }

    /** 注册渠道（在 Application 启动时调用一次即可；发通知前也会兜底创建）。 */
    fun ensureChannel(context: Context) {
        ensureChannelInner(context.applicationContext)
    }

    private fun ensureChannelInner(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL)
            if (existing != null) {
                // 旧版本若把渠道建成了 IMPORTANCE_MIN：MIN 通道永远不会被系统提升为 Live Update，
                // 且渠道重要性创建后只能由用户调低，这里删除后按 DEFAULT 重建。
                if (existing.importance > NotificationManager.IMPORTANCE_MIN) return
                runCatching { nm.deleteNotificationChannel(CHANNEL) }
            }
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
                // PUBLIC：锁屏上的 Live Update 需要公开可见，PRIVATE 会被系统隐藏正文
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    /** 实时活动可用性：通知权限 / 系统是否支持 / 是否被允许提升 / 最近一次结构是否合格。 */
    fun status(context: Context): Status {
        val ctx = context.applicationContext
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
        val canPromote = supported && runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.canPostPromotedNotifications() == true
        }.getOrDefault(false)
        return Status(
            notificationsEnabled = MiaoNotificationCenter.canPostNotifications(ctx),
            liveUpdateSupported = supported,
            canPromote = canPromote,
            lastPromotable = lastPromotable,
            active = isActive(ctx),
        )
    }

    /** 打开系统「实时活动 / 通知提升」设置页；部分机型没有该页面时回退到应用通知设置。 */
    fun openPromotionSettings(context: Context): Boolean {
        val ctx = context.applicationContext
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                add(
                    Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                )
            }
            add(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
            )
        }
        for (intent in intents) {
            val launch = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { ctx.startActivity(launch) }.isSuccess
            if (ok) return true
        }
        FileLogger.w(TAG, "no activity for promotion settings")
        return false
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

    private fun isActive(ctx: Context): Boolean = runCatching {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        nm.activeNotifications.any { it.id == NOTIFICATION_ID }
    }.getOrDefault(false)

    private fun refreshNow() {
        scheduled = false
        val ctx = app ?: return
        val content = pending ?: return
        // v0.1.45：内容没变但通知已被系统超时 / 用户划掉时也要补发，否则实时活动一消失就再也回不来
        if (posted && content == latest && isActive(ctx)) return
        runCatching {
            ensureChannelInner(ctx)
            postNotification(ctx, content)
        }.onSuccess { shown ->
            posted = shown
            if (shown) {
                latest = content
                lastPostAt = SystemClock.elapsedRealtime()
            } else {
                FileLogger.w(TAG, "live activity not shown (permission blocked or dropped by system)")
            }
        }.onFailure {
            posted = false
            FileLogger.w(TAG, "post live activity failed", it)
        }
    }

    /** 发送通知；返回系统里是否真的存在这条通知。 */
    private fun postNotification(ctx: Context, c: Content): Boolean {
        if (!MiaoNotificationCenter.canPostNotifications(ctx)) {
            if (!blockedLogged) {
                blockedLogged = true
                FileLogger.w(TAG, "notifications disabled: live activity skipped")
            }
            return false
        }
        blockedLogged = false
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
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
        val total = c.totalSteps.coerceIn(0, 12)
        val done = c.step.coerceIn(0, if (total > 0) total else 0)
        // v0.1.88：更清晰的信息层级：阶段/步骤 → 当前动作 → 开发进度总结 → 模型/排队
        val phase = c.phase.trim().take(12)
        val summaryLine = c.summary.trim().take(120)
        val stepLine = if (total > 0) "第 $done/$total 步" else ""
        val modelLine = buildString {
            val m = c.model.trim().take(24)
            val p = c.provider.trim().take(12)
            if (p.isNotBlank()) append(p)
            if (p.isNotBlank() && m.isNotBlank()) append(" · ")
            if (m.isNotBlank()) append(m)
        }
        val extraLine = listOf(stepLine, if (c.queued > 0) "排队 ${c.queued}" else "").filter { it.isNotBlank() }.joinToString(" · ")
        val metaLine = listOf(modelLine, extraLine).filter { it.isNotBlank() }.joinToString(" · ")
        val phaseLine = listOf(phase, stepLine).filter { it.isNotBlank() }.joinToString(" · ")
        val detail = c.detail.trim()
        val headLine = listOf(phaseLine, c.text.trim()).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "正在执行…" }
        val bodyText = buildString {
            append(headLine)
            if (summaryLine.isNotBlank() && !headLine.contains(summaryLine) && !c.text.contains(summaryLine)) {
                append("\n进度总结：").append(summaryLine)
            }
            if (detail.isNotBlank() && !headLine.contains(detail) && !summaryLine.contains(detail)) {
                append("\n").append(detail.take(90))
            }
            if (metaLine.isNotBlank()) append("\n").append(metaLine)
        }
        // 系统灵动岛/状态栏短关键文字：阶段 + 步数（限制 18 字符，避免被系统截断成省略号）
        val islandText = buildString {
            val base = phase.ifBlank { c.chip?.trim().orEmpty().take(12) }
            if (base.isNotBlank()) append(base)
            if (total > 0) {
                if (base.isNotBlank()) append(" ")
                append("$done/$total")
            }
            if (isEmpty() && summaryLine.isNotBlank()) append(summaryLine.take(16))
        }.take(18)
        val subLine = listOf(summaryLine, metaLine).filter { it.isNotBlank() }.joinToString(" · ").take(120)
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            // 步数进度条：每个操作一步一段；未知总步数时回退不确定进度条
            val segments = if (total > 0) {
                List(total) { Notification.ProgressStyle.Segment(1).setColor(ACCENT) }
            } else {
                listOf(Notification.ProgressStyle.Segment(1).setColor(ACCENT))
            }
            val progressStyle = Notification.ProgressStyle()
                .setProgressSegments(segments)
                .apply {
                    // v0.1.89：自定义进度游标为水平向右箭头（系统默认游标是斜向纸飞机/箭头，指向右上）
                    runCatching {
                        setProgressTrackerIcon(android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_notif_arrow_right))
                    }
                    if (total > 0) {
                        setProgress(done)
                        setProgressIndeterminate(false)
                        setStyledByProgress(true)
                    } else {
                        setProgressIndeterminate(true)
                    }
                }
            val builder = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_miao)
                .setColor(ACCENT)
                .setContentTitle(c.title)
                .setContentText(headLine.take(96))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(contentIntent)
                .setWhen(c.sinceMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setTimeoutAfter(TIMEOUT_MS)
                .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
                .setStyle(progressStyle)
            if (subLine.isNotBlank()) builder.setSubText(subLine)
            if (islandText.isNotBlank()) builder.setShortCriticalText(islandText)
            val built = builder.build()
            // 结构自检：样式 / ongoing / contentTitle / 已请求提升；不满足时系统会静默降级为普通通知
            val promotable = runCatching { built.hasPromotableCharacteristics() }.getOrDefault(false)
            val canPromote = runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
            lastPromotable = promotable
            if (!promotable || !canPromote) {
                FileLogger.w(TAG, "live update not promoted (promotable=$promotable canPromote=$canPromote)")
            }
            built
        } else {
            NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_miao)
                .setColor(ACCENT)
                .setContentTitle(c.title)
                .setContentText(headLine.take(120))
                .setSubText(subLine.takeIf { it.isNotBlank() })
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(contentIntent)
                .setWhen(c.sinceMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setProgress(if (total > 0) total else 0, done, total <= 0)
                .build()
        }
        nm.notify(NOTIFICATION_ID, notification)
        return isActive(ctx)
    }
}
