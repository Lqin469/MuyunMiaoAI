package com.muyun.miao.core.device

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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

    /**
     * v0.1.59：常驻运行通知 —— 统一只显示标题大字「沐云杪正在运行中...」，
     * 不再显示唤醒锁/网络锁/看门狗等细节文案。
     */
    @Volatile
    var lastRunningPhase: String = ""
        private set

    fun runningNotification(context: Context, phase: String = ""): Notification {
        val sub = phase.trim()
        val text = if (sub.isBlank()) "" else "$sub · 点击返回会话"
        return base(context, CHANNEL_SERVICE)
            .setContentTitle("沐云杪正在运行中...")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (sub.isBlank()) "沐云杪正在运行中..." else "沐云杪正在运行中：$sub（点击返回会话）"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
    }

    /** v0.4.1：按阶段更新常驻运行通知（思考中 / 工具调用中 / 重连中 / 生成中），低打扰不弹窗。 */
    fun updateRunningNotification(context: Context, phase: String) {
        if (!canPostNotifications(context)) return
        val n = runningNotification(context, phase)
        runCatching {
            NotificationManagerCompat.from(context).notify(ID_KEEP_ALIVE, n)
            lastRunningPhase = phase
        }
    }

    /**
     * 回复完成 / 出错时发送系统通知（调用方已按 feature 开关过滤；后台时调用）。
     * v0.1.88：支持附带「开发进度总结」——折叠态优先显示进度总结，展开态显示总结 + 回复正文，
     * 并按成功/失败区分强调色；点击通知可带会话 id 直达对应会话。
     */
    fun notifyTask(
        context: Context,
        title: String,
        text: String,
        error: Boolean = false,
        summary: String = "",
        sessionId: String? = null,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val cleanSummary = summary.trim().take(200)
        val cleanText = text.trim().take(600)
        val collapsed = cleanSummary.ifBlank { cleanText }.take(140).ifBlank { title }
        val bigText = buildList {
            if (cleanSummary.isNotBlank()) add("开发进度：$cleanSummary")
            if (cleanText.isNotBlank()) add(cleanText)
        }.joinToString("\n").ifBlank { collapsed }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!sessionId.isNullOrBlank()) {
                putExtra(com.muyun.miao.core.device.overlay.AgentOverlayService.EXTRA_OPEN_SESSION_ID, sessionId)
            }
        }
        val accent = if (error) 0xFFE5484D.toInt() else 0xFF12C46A.toInt()
        val n = base(context, CHANNEL_TASK)
            .setColor(accent)
            .setContentTitle(title)
            .setContentText(collapsed)
            .setSubText(if (cleanSummary.isNotBlank()) "开发进度总结" else null)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (error) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    context,
                    if (error) 2 else 1,
                    openIntent,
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

/** 保活增强（v0.1.42 / v0.1.53）：持久化开关、完全允许后台模式、看门狗闹钟、电池优化白名单入口、流式任务唤醒锁。 */
object KeepAliveHelper {
    private const val PREFS = "miao_keepalive"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_FULL = "full_mode"
    private const val ALARM_REQUEST = 2041
    private const val WATCHDOG_INTERVAL_MS = 15 * 60 * 1000L
    /** 完全允许后台操作：看门狗缩短到 3 分钟，服务被回收后尽快拉起。 */
    private const val WATCHDOG_FULL_INTERVAL_MS = 3 * 60 * 1000L

    fun isEnabled(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
        }.getOrDefault(false)

    fun setEnabled(context: Context, enabled: Boolean) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        }
    }

    /** 完全允许后台操作模式（v0.1.53）：仅在后台运行开启时生效。 */
    fun isFullMode(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_FULL, false)
        }.getOrDefault(false)

    fun setFullMode(context: Context, enabled: Boolean) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_FULL, enabled).apply()
        }
    }

    fun watchdogIntervalMs(context: Context): Long =
        if (isFullMode(context)) WATCHDOG_FULL_INTERVAL_MS else WATCHDOG_INTERVAL_MS

    fun watchdogIntent(context: Context): PendingIntent {
        val intent = Intent(context, MiaoKeepAliveReceiver::class.java).setAction(MiaoKeepAliveReceiver.ACTION_WATCHDOG)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 周期看门狗：标准 15 分钟 / 完全允许后台操作 3 分钟；每次触发后由广播/服务再次预约。 */
    fun scheduleWatchdog(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = watchdogIntent(context)
            val at = System.currentTimeMillis() + watchdogIntervalMs(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    fun cancelWatchdog(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(watchdogIntent(context))
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)

    /** 打开系统的「忽略电池优化」授权（厂商定制系统没有该入口时退回电池优化列表/应用详情）。 */
    fun requestIgnoreBatteryOptimization(context: Context) {
        if (isIgnoringBatteryOptimizations(context)) return
        val direct = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(direct) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { openAppSettings(context) }
        }
    }

    /** v0.4.1：按阶段刷新任务常驻通知（仅在任务服务活跃时生效）。 */
    fun updateRunningPhase(context: Context, phase: String) {
        if (!taskServiceRequested && !isEnabled(context)) return
        if (MiaoNotificationCenter.lastRunningPhase == phase) return
        runCatching { MiaoNotificationCenter.updateRunningNotification(context.applicationContext, phase) }
    }

    /**
     * v0.4.1：打开各厂商「自启动 / 关联启动 / 后台无限制」页面（失败回退应用详情设置）。
     * 覆盖小米/HyperOS、华为/荣耀、OPPO/一加/真我、vivo/iQOO、三星、魅族。
     */
    fun openAutoStartSettings(context: Context): Boolean {
        val candidates = listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgUpgradeSettings",
            "com.samsung.android.lool" to "com.samsung.android.lool.activity.BatteryActivity",
            "com.meizu.safe" to "com.meizu.safe.security.SHOW_APPSEC",
        )
        for ((pkg, cls) in candidates) {
            val ok = runCatching {
                context.startActivity(
                    Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (ok) return true
        }
        openAppSettings(context)
        return false
    }

    fun openAppSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** v0.1.65：开发/对话任务进行中临时拉起前台保活服务（挂后台不中断），不改变用户的常驻开关。 */
    @Volatile
    private var taskServiceRequested = false

    fun isTaskServiceRequested(): Boolean = taskServiceRequested

    fun startTaskService(context: Context) {
        taskServiceRequested = true
        if (isEnabled(context)) return
        runCatching {
            val app = context.applicationContext
            ContextCompat.startForegroundService(
                app,
                Intent(app, MiaoKeepAliveService::class.java).setAction(MiaoKeepAliveService.ACTION_TASK),
            )
        }
    }

    fun stopTaskService(context: Context) {
        taskServiceRequested = false
        if (isEnabled(context)) return
        runCatching {
            val app = context.applicationContext
            app.stopService(Intent(app, MiaoKeepAliveService::class.java))
        }
    }

    /** 流式对话期间临时持有 CPU 唤醒锁（v0.1.59：最长 6 小时，结束时主动释放），避免长任务息屏后网络被挂起。 */
    fun acquireStreamWakeLock(context: Context): PowerManager.WakeLock? = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miao:stream")
        lock.setReferenceCounted(false)
        lock.acquire(6 * 60 * 60 * 1000L)
        lock
    }.getOrNull()

    fun releaseWakeLock(lock: PowerManager.WakeLock?) {
        runCatching { if (lock?.isHeld == true) lock.release() }
    }

    /** 流式对话期间同时持有 WiFi 高性能锁，长时间后台任务网络不被休眠断开。 */
    fun acquireStreamWifiLock(context: Context): WifiManager.WifiLock? = runCatching {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        @Suppress("DEPRECATION")
        val lock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "miao:stream-net")
        lock.setReferenceCounted(false)
        lock.acquire()
        lock
    }.getOrNull()

    fun releaseWifiLock(lock: WifiManager.WifiLock?) {
        runCatching { if (lock?.isHeld == true) lock.release() }
    }
}

/** 看门狗广播：保活开启时尝试重新拉起前台服务，并继续预约下一次唤醒。 */
class MiaoKeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!KeepAliveHelper.isEnabled(context)) return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MiaoKeepAliveService::class.java).setAction(ACTION_WATCHDOG),
            )
        }
        // 即便本轮因后台启动限制未能拉起服务，也继续预约下一次唤醒等待系统放行或回到前台
        KeepAliveHelper.scheduleWatchdog(context)
    }

    companion object {
        const val ACTION_WATCHDOG = "com.muyun.miao.KEEP_ALIVE_WATCHDOG"
    }
}

/** 后台运行：前台保活服务（参考 dsh-Go 后台任务保持在线；v0.1.42 加强 WakeLock / 划卡重启 / 看门狗）。 */
class MiaoKeepAliveService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val heartbeatHandler = Handler(Looper.getMainLooper())
    private val heartbeat = object : Runnable {
        override fun run() {
            // v0.1.59：每 45 秒自检并续持唤醒锁/WiFi 锁 + 重刷常驻通知，防止长时间后台被厂商回收或断网
            runCatching { ensureForeground() }
            runCatching { acquireLocks() }
            heartbeatHandler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureForeground()
        acquireLocks()
        heartbeatHandler.removeCallbacks(heartbeat)
        heartbeatHandler.postDelayed(heartbeat, HEARTBEAT_MS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            KeepAliveHelper.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        // v0.1.65：任务运行期间临时前台保活：只保持进程与锁，不改变常驻开关、不预约看门狗
        if (intent?.action == ACTION_TASK) {
            ensureForeground()
            acquireLocks()
            return START_NOT_STICKY
        }
        ensureForeground()
        acquireLocks()
        if (KeepAliveHelper.isEnabled(this)) KeepAliveHelper.scheduleWatchdog(this)
        return START_STICKY
    }

    /** 用户从最近任务划掉应用时：仍保持服务（stopWithTask=false），并尽快预约一次看门狗拉起。 */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!KeepAliveHelper.isEnabled(this)) return
        runCatching {
            val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return@runCatching
            val pi = KeepAliveHelper.watchdogIntent(this)
            val at = System.currentTimeMillis() + 1200L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    override fun onDestroy() {
        heartbeatHandler.removeCallbacks(heartbeat)
        releaseLocks()
        if (KeepAliveHelper.isEnabled(this)) {
            KeepAliveHelper.scheduleWatchdog(this)
        } else {
            KeepAliveHelper.cancelWatchdog(this)
        }
        super.onDestroy()
    }

    private fun ensureForeground() {
        MiaoNotificationCenter.ensureChannels(this)
        // v0.1.59：常驻通知统一为「沐云杪正在运行中...」标题大字，只显示标题
        val n = MiaoNotificationCenter.runningNotification(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(MiaoNotificationCenter.ID_KEEP_ALIVE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(MiaoNotificationCenter.ID_KEEP_ALIVE, n)
            }
        }
    }

    private fun acquireLocks() {
        // v0.1.60（安全审计问题 18）：唤醒锁设置 10 分钟超时并由 45 秒心跳续期，避免无超时持锁导致异常耗电
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
            wakeLock = null
        }
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return@runCatching
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miao:keepalive")
            lock.setReferenceCounted(false)
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
            wakeLock = lock
        }
        if (wifiLock?.isHeld != true) {
            runCatching {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return@runCatching
                @Suppress("DEPRECATION")
                val mode = if (KeepAliveHelper.isFullMode(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                val lock = wm.createWifiLock(mode, "miao:keepalive-net")
                lock.setReferenceCounted(false)
                lock.acquire()
                wifiLock = lock
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
    }

    companion object {
        const val ACTION_STOP = "com.muyun.miao.KEEP_ALIVE_STOP"
        const val ACTION_BOOT = "com.muyun.miao.KEEP_ALIVE_BOOT"
        const val ACTION_TASK = "com.muyun.miao.KEEP_ALIVE_TASK"
        private const val HEARTBEAT_MS = 45_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 10 * 60 * 1000L
    }
}

/** 开机 / 应用更新后自动恢复后台保活（仅当用户已开启后台运行时生效）。 */
class MiaoBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // v0.1.60（安全审计问题 16）：只响应系统开机/应用更新广播，忽略其他应用显式意图
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) return
        if (!KeepAliveHelper.isEnabled(context)) return
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MiaoKeepAliveService::class.java).setAction(MiaoKeepAliveService.ACTION_BOOT),
            )
        }
        KeepAliveHelper.scheduleWatchdog(context)
    }
}

/** 按功能开关同步后台保活服务（悬浮球/悬浮窗已改由 Aiqyll 移植的 AgentOverlayService 承担）。 */
object FeatureServices {
    fun setKeepAlive(context: Context, enabled: Boolean, full: Boolean = KeepAliveHelper.isFullMode(context)) {
        KeepAliveHelper.setEnabled(context, enabled)
        KeepAliveHelper.setFullMode(context, enabled && full)
        val intent = Intent(context, MiaoKeepAliveService::class.java)
        runCatching {
            if (enabled) {
                ContextCompat.startForegroundService(context, intent)
                KeepAliveHelper.scheduleWatchdog(context)
            } else if (!KeepAliveHelper.isTaskServiceRequested()) {
                KeepAliveHelper.cancelWatchdog(context)
                context.stopService(intent)
            }
        }
    }

    fun sync(context: Context, features: FeatureSettings) {
        setKeepAlive(context, features.backgroundRun, features.backgroundRun && features.backgroundFull)
    }
}
