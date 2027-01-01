package com.muyun.miao.core.net

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.muyun.miao.BuildConfig
import com.muyun.miao.core.device.PhoneControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** 云控弹窗（严格串行：更新 → 公告 → 时间通知）。 */
sealed interface WebcatDialog {
    data class Update(
        val versionCode: Int,
        val versionName: String,
        val type: String,
        val url: String,
        val content: String,
        val force: Boolean,
        val sha256: String = "",
    ) : WebcatDialog

    data class Announce(val title: String, val content: String, val url: String) : WebcatDialog

    data class Notify(val title: String, val content: String, val url: String) : WebcatDialog
}

/**
 * webcat 云控运行时（v0.1.69）：
 * - 冷启动：记录本地统计 → 拉配置（8s）→ stat 开关开启时上报版本 → 串行入队弹窗；
 * - 全程后台异步、静默失败，不阻塞启动、不弹错误框、不重试；
 * - 远程脚本（startupScript）出于安全考虑不执行网络下发的 JS（提示词中为可选项）。
 */
object WebcatManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val _dialog = MutableStateFlow<WebcatDialog?>(null)
    val dialog: StateFlow<WebcatDialog?> = _dialog.asStateFlow()

    private val queue = ArrayDeque<WebcatDialog>()

    @Volatile
    private var started = false

    @Volatile
    private var foregroundAtMs = 0L

    /** 冷启动入口（Application.onCreate 调用一次；同进程重复调用无效）。 */
    fun coldStart(context: Context) {
        synchronized(this) {
            if (started) return
            started = true
        }
        val app = context.applicationContext
        // v0.4.6：启动次数统计写盘移到 IO 线程，Application.onCreate 不再做同步 SharedPreferences 读写
        scope.launch {
            runCatching { WebcatStore.recordColdStart(app) }
            runCatching { sync(app, report = true) }
        }
    }

    /** 前台开始计时（Activity.onResume）。 */
    fun onForeground() {
        foregroundAtMs = SystemClock.elapsedRealtime()
    }

    /** 进入后台 / 退出时结算前台时长。 */
    fun onBackground(context: Context) {
        val startedAt = foregroundAtMs
        foregroundAtMs = 0L
        if (startedAt <= 0L) return
        val delta = SystemClock.elapsedRealtime() - startedAt
        if (delta > 0L) runCatching { WebcatStore.addForegroundMillis(context.applicationContext, delta) }
    }

    /** 统计页「刷新」：重新拉配置 + 按开关上报一次，并刷新弹窗队列；回调在主线。 */
    fun refresh(context: Context, onResult: (Boolean) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            val ok = runCatching { sync(app, report = true) }.getOrDefault(false)
            mainHandler.post { onResult(ok) }
        }
    }

    /** 关闭当前弹窗并显示队列中的下一个（保持串行，不叠加）。 */
    fun dismissCurrent() {
        synchronized(queue) {
            _dialog.value = if (queue.isEmpty()) null else queue.removeFirst()
        }
    }

    /**
     * 拉取配置 → 上报 → 入队弹窗。返回是否成功拿到合法配置。
     * 失败静默返回 false，不抛异常。
     */
    internal fun sync(app: Context, report: Boolean): Boolean {
        return when (val result = WebcatClient.fetchConfig()) {
            is WebcatFetchResult.Fail -> false
            is WebcatFetchResult.Ok -> {
                val remote = result.remote
                if (report && remote.statEnabled) {
                    runCatching { WebcatClient.reportStat() }
                }
                runCatching { enqueueDialogs(app, remote) }
                true
            }
        }
    }

    private fun enqueueDialogs(app: Context, remote: WebcatRemote) {
        val now = System.currentTimeMillis()
        val pending = ArrayList<WebcatDialog>(3)

        // 1) 版本更新：enabled 且远端 versionCode 大于本机
        val up = remote.update
        if (up.enabled && up.versionCode > BuildConfig.VERSION_CODE) {
            pending += WebcatDialog.Update(
                versionCode = up.versionCode,
                versionName = up.versionName.ifBlank { up.versionCode.toString() },
                type = if (up.type.equals("apkDirect", ignoreCase = true)) "apkDirect" else "jumpUrl",
                url = up.url,
                content = up.content,
                force = up.force,
                sha256 = up.sha256,
            )
        }

        // 2) 公告：开关开、内容非全空、oneShot 去重（入队即标记已读，避免更新窗关闭后重复弹）
        val ann = remote.announce
        if (ann.enabled && !ann.blank && WebcatStore.shouldShowAnnounce(app, ann)) {
            if (ann.oneShot) runCatching { WebcatStore.markAnnounceShown(app, ann.version) }
            pending += WebcatDialog.Announce(
                title = ann.title.ifBlank { "公告" },
                content = ann.content,
                url = ann.url,
            )
        }

        // 3) 时间通知：开关开、有内容、处于时间窗内（两个时间都没填 = 常驻）
        val notify = remote.notify
        if (notify.enabled && !notify.blank) {
            val started = notify.startAt == null || now >= notify.startAt
            val notEnded = notify.endAt == null || now <= notify.endAt
            if (started && notEnded) {
                pending += WebcatDialog.Notify(
                    title = notify.title.ifBlank { "通知" },
                    content = notify.content,
                    url = notify.url,
                )
            }
        }

        if (pending.isEmpty()) return
        synchronized(queue) {
            // v0.1.78：去重——弹窗未关闭时重复刷新（如统计页刷新/冷启动叠加）不再把同一条公告/通知重复入队
            pending.removeAll { it == _dialog.value || it in queue }
            if (pending.isEmpty()) return
            if (_dialog.value == null) {
                _dialog.value = pending.removeAt(0)
            }
            pending.forEach { queue.addLast(it) }
        }
    }

    /** 用系统浏览器打开外链；仅允许 http/https（v0.1.78：不再接受服务端下发的任意 scheme）。失败返回 false。 */
    fun openUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val scheme = runCatching { Uri.parse(url.trim()).scheme?.lowercase() }.getOrNull()
        if (scheme != "http" && scheme != "https") return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.applicationContext.startActivity(intent)
        }.isSuccess
    }

    /**
     * 执行更新动作：jumpUrl 打开浏览器；apkDirect 后台下载 APK 并安装。
     * 返回错误提示（null 表示已开始执行）；apkDirect 的进度结果由 Toast 轻提示。
     */
    fun performUpdate(context: Context, update: WebcatDialog.Update): String? {
        val app = context.applicationContext
        if (update.url.isBlank()) return "后台没有提供下载地址"
        if (update.type == "apkDirect") {
            toast(app, "开始下载新版本 v${update.versionName}…")
            scope.launch {
                val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(app.filesDir, "downloads")
                val file = File(dir, "MuyunMiaoAI-update-${update.versionCode}.apk")
                val ok = runCatching { WebcatClient.downloadApk(update.url, file) }.getOrDefault(false)
                mainHandler.post {
                    if (!ok) {
                        toast(app, "下载失败，请稍后重试")
                    } else {
                        // v0.1.78：安装前校验下载包（可选 sha256 + 包名 + 版本号），防止明文 HTTP 链路被替换
                        val problem = verifyDownloadedApk(app, file, update)
                        if (problem != null) {
                            runCatching { file.delete() }
                            toast(app, problem)
                        } else {
                            runCatching { installApk(app, file) }.onFailure { toast(app, "无法启动安装：${it.message.orEmpty()}") }
                        }
                    }
                }
            }
            return null
        }
        return if (openUrl(app, update.url)) null else "无法打开更新链接"
    }

    /** v0.1.78：校验下载的更新包——文件非空、sha256（若下发）、包名一致、版本号与远端声明一致；返回错误提示或 null 表示通过。 */
    private fun verifyDownloadedApk(app: Context, file: File, update: WebcatDialog.Update): String? {
        if (!file.isFile || file.length() <= 0L) return "安装包下载失败（文件为空）"
        val expected = update.sha256.trim().lowercase()
        if (expected.isNotBlank()) {
            val actual = runCatching {
                val digest = java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull().orEmpty()
            if (!actual.equals(expected, ignoreCase = true)) {
                return "安装包 SHA-256 校验失败，已停止安装"
            }
        }
        val info = runCatching {
            @Suppress("DEPRECATION")
            app.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull() ?: return "下载的文件不是有效 APK，已停止安装"
        if (info.packageName != app.packageName) {
            return "安装包签名包名不匹配（${info.packageName}），已停止安装"
        }
        if (update.versionCode > 0 && info.longVersionCode != update.versionCode.toLong()) {
            return "安装包版本与公告不一致（包内 ${info.longVersionCode}，公告 ${update.versionCode}），已停止安装"
        }
        return null
    }

    private fun installApk(app: Context, file: File) {
        // 有 Root 时优先静默安装（pm install -r）
        val rooted = runCatching { PhoneControl.hasRoot() }.getOrDefault(false)
        if (rooted) {
            val r = runCatching { PhoneControl.runRootShell("pm install -r \"${file.absolutePath}\"", 60_000L) }.getOrNull()
            if (r?.ok == true) {
                toast(app, "新版本已静默安装")
                return
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            toast(app, "请允许「安装未知应用」后重试")
            runCatching {
                app.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        app.startActivity(intent)
    }

    private fun toast(app: Context, text: String) {
        mainHandler.post { runCatching { Toast.makeText(app, text, Toast.LENGTH_SHORT).show() } }
    }
}
