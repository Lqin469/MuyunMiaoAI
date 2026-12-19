package com.muyun.miao.core.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 设备权限与系统能力辅助（原「手机控制」的独立工具集已合并进内置逆向与系统能力）：
 * - 保留权限检测（所有文件访问 / 无障碍 / Shizuku / Root，带短缓存）；
 * - 保留公用执行实现：Root / 应用 Shell、按名称或包名启动应用（内置 app_launch 适配使用）。
 */
object PhoneControl {
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    private val SU_CANDIDATES = listOf(
        "su", "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/data/adb/ksu/bin/su", "/data/adb/magisk/su", "/data/adb/ap/bin/su", "/data/local/tmp/su",
    )

    data class ShellResult(val ok: Boolean, val output: String, val viaRoot: Boolean = false)

    /** Root 探测结果缓存（每次 su 探测都会起进程，权限快照频繁调用时避免重复探测；8 秒后自动重测）。 */
    private const val ROOT_CACHE_MS = 8_000L
    @Volatile
    private var rootCacheAt = 0L
    @Volatile
    private var rootCacheValue = false

    fun invalidateRootCache() {
        rootCacheAt = 0L
    }

    fun hasRoot(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val at = rootCacheAt
        if (at > 0L && now - at in 0..ROOT_CACHE_MS) return rootCacheValue
        val value = probeRoot()
        rootCacheValue = value
        rootCacheAt = now
        return value
    }

    private fun probeRoot(): Boolean = runCatching {
        val candidateExists = SU_CANDIDATES.drop(1).any { File(it).canExecute() }
        if (!candidateExists) {
            // PATH 里的 su 也可能存在（Magisk/KSU 常见），直接探测一次 id
            val probe = runProcess(listOf("su", "-c", "id"), 2500)
            return@runCatching probe.ok && probe.output.contains("uid=0")
        }
        val r = runProcess(listOf("su", "-c", "id"), 2500)
        r.ok && r.output.contains("uid=0")
    }.getOrDefault(false)

    /** Shizuku 是否已安装（Android 11+ 需配合 Manifest 的 queries 声明才能查到）。 */
    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(SHIZUKU_PKG, 0) != null
    }.getOrDefault(false)

    /** 是否已经真正获得 Shizuku 授权（不再把「仅安装」当成已授权）。 */
    fun hasShizukuAccess(): Boolean = ShizukuSupport.hasPermission()

    fun hasAllFilesAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun accessibilityEnabled(context: Context): Boolean = MiaoAccessibilityService.isEnabled(context)

    private fun runProcess(cmd: List<String>, timeoutMs: Long): ShellResult {
        return runCatching {
            val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val out = StringBuilder()
            val reader = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            synchronized(out) { out.appendLine(line) }
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                runCatching { process.destroyForcibly() }
                val partial = synchronized(out) { out.toString().trim() }
                return@runCatching ShellResult(false, partial + (if (partial.isNotEmpty()) "\n" else "") + "（命令执行超时）")
            }
            reader.join(400)
            val text = synchronized(out) { out.toString().trim() }
            ShellResult(process.exitValue() == 0, text)
        }.getOrElse { e -> ShellResult(false, "命令执行失败：${e.message ?: "未知错误"}") }
    }

    /** 以 Root 身份执行 shell 命令（不可用则返回失败说明；复用缓存的 Root 探测结果，不再每次先跑一次 su id）。 */
    fun runRootShell(command: String, timeoutMs: Long = 20_000L): ShellResult {
        if (!hasRoot()) {
            return ShellResult(false, "未获取 Root 权限（su 不可用或未授权）")
        }
        val r = runProcess(listOf("su", "-c", command), timeoutMs)
        if (!r.ok && (r.output.contains("not found") || r.output.contains("denied") || r.output.contains("拒绝") || r.output.contains("未授权"))) {
            invalidateRootCache()
        }
        return r.copy(viaRoot = true)
    }

    fun runAppShell(command: String, timeoutMs: Long = 20_000L): ShellResult =
        runProcess(listOf("sh", "-c", command), timeoutMs)

    /** 按应用名称或包名打开应用（返回中文结果或失败原因）。 */
    fun openApp(context: Context, query: String): Result<String> = runCatching {
        val q = query.trim()
        if (q.isBlank()) throw IllegalArgumentException("请提供应用名称或包名")
        val pm = context.packageManager
        // 包名精确匹配优先
        pm.getLaunchIntentForPackage(q)?.let { intent ->
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return@runCatching "已打开应用：$q"
        }
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val activities = pm.queryIntentActivities(main, 0)
        val lower = q.lowercase()
        val hit = activities.firstOrNull { ri ->
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault("")
            ri.activityInfo.packageName.lowercase() == lower ||
                label.lowercase().contains(lower) ||
                ri.activityInfo.packageName.lowercase().contains(lower)
        } ?: throw IllegalArgumentException("没有找到名称或包名匹配「$q」的应用")
        val label = runCatching { hit.loadLabel(pm).toString() }.getOrDefault(hit.activityInfo.packageName)
        val launch = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = android.content.ComponentName(hit.activityInfo.packageName, hit.activityInfo.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        context.startActivity(launch)
        "已打开应用：$label（${hit.activityInfo.packageName}）"
    }
}
