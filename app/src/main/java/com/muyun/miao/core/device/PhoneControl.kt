package com.muyun.miao.core.device

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import com.muyun.miao.core.dev.DevToolResult
import com.muyun.miao.core.model.FeatureSettings
import java.io.File
import java.util.concurrent.TimeUnit

/** 手机文件条目（手机控制 · 列目录用）。 */
data class PhoneFileEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
)

/**
 * 手机控制（参考 Aiqyll RootManager / ShizukuManager / DeviceAccess 与 dsh-Go 手机控制面板）：
 * - 权限来源：无障碍 / Shizuku / Root / 应用自身文件权限（所有文件访问）；
 * - 能力：列目录、读文件、打开应用、打开浏览器、全局动作（返回/主页/最近任务/通知栏）、Shell；
 * - AI 工具名：phone_list_files / phone_read_file / phone_open_app / phone_open_url / phone_action / phone_shell / phone_status。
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

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(SHIZUKU_PKG, 0) != null
    }.getOrDefault(false)

    fun hasAllFilesAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun accessibilityEnabled(context: Context): Boolean = MiaoAccessibilityService.isEnabled(context)

    /** 当前实际可用的最高权限能力（用于状态展示与工具判定）。 */
    fun effectiveCapability(context: Context, features: FeatureSettings): String = when {
        (features.phoneMode == "root" || features.phoneMode == "auto") && hasRoot() -> "root"
        features.phoneMode == "shizuku" && isShizukuInstalled(context) -> "shizuku"
        accessibilityEnabled(context) -> "accessibility"
        else -> "app"
    }

    fun capabilityLabel(cap: String): String = when (cap) {
        "root" -> "Root"
        "shizuku" -> "Shizuku"
        "accessibility" -> "无障碍"
        else -> "应用权限"
    }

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

    private fun allowedRoots(context: Context): List<String> = buildList {
        add("/storage/emulated/0")
        add("/sdcard")
        runCatching { context.getExternalFilesDir(null)?.absolutePath?.let { add(it) } }
    }

    /** 解析并限制可访问路径（仅共享存储 /storage/emulated/0 及应用外部目录）。 */
    fun resolveSharedFile(context: Context, rawPath: String): File? = runCatching {
        val raw = rawPath.trim().ifBlank { "/storage/emulated/0" }.replace('\\', '/')
        if (raw.split('/').any { it == ".." }) return@runCatching null
        val file = File(raw).canonicalFile
        val path = file.path
        val ok = allowedRoots(context).any { root ->
            val r = runCatching { File(root).canonicalPath }.getOrDefault(root)
            path == r || path.startsWith(r.trimEnd(File.separatorChar) + File.separator)
        }
        if (ok) file else null
    }.getOrNull()

    fun listDir(context: Context, dir: File): List<PhoneFileEntry> = runCatching {
        dir.listFiles()?.map { f ->
            PhoneFileEntry(
                name = f.name,
                path = f.absolutePath,
                isDir = f.isDirectory,
                size = if (f.isFile) f.length() else 0L,
                modified = f.lastModified(),
            )
        }?.sortedWith(compareByDescending<PhoneFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
            ?: emptyList()
    }.getOrDefault(emptyList())

    /** 读取共享存储文本文件（二进制返回 null）。 */
    fun readSharedText(file: File, maxChars: Int = 6000): String? = runCatching {
        if (!file.isFile || file.length() > 4L * 1024 * 1024) return@runCatching null
        val bytes = file.readBytes()
        if (bytes.take(1024).any { it == 0.toByte() }) return@runCatching null
        val text = String(bytes, Charsets.UTF_8)
        if (text.length > maxChars) text.take(maxChars) + "\n…（已截断，共 ${text.length} 字符）" else text
    }.getOrNull()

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

    /** 执行全局动作：back / home / recents / notifications。优先无障碍，其次 Root input keyevent。 */
    fun globalAction(context: Context, action: String, features: FeatureSettings): Result<String> = runCatching {
        val key = action.trim().lowercase()
        val (global, keyCode, label) = when (key) {
            "back", "返回" -> Triple(AccessibilityService.GLOBAL_ACTION_BACK, "KEYCODE_BACK", "返回")
            "home", "主页", "桌面" -> Triple(AccessibilityService.GLOBAL_ACTION_HOME, "KEYCODE_HOME", "主页")
            "recents", "最近任务", "多任务" -> Triple(AccessibilityService.GLOBAL_ACTION_RECENTS, "KEYCODE_APP_SWITCH", "最近任务")
            "notifications", "通知栏" -> Triple(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "KEYCODE_NOTIFICATION", "通知栏")
            else -> throw IllegalArgumentException("不支持的动作：$action（可用 back/home/recents/notifications）")
        }
        if (accessibilityEnabled(context) && MiaoAccessibilityService.perform(global)) {
            return@runCatching "已执行$label（无障碍）"
        }
        val rootOk = (features.phoneMode == "root" || features.phoneMode == "auto") && hasRoot()
        if (rootOk) {
            val r = runRootShell("input keyevent $keyCode")
            if (r.ok) return@runCatching "已执行$label（Root）"
            throw IllegalStateException("Root 执行失败：${r.output.ifBlank { "未知错误" }}")
        }
        throw IllegalStateException("执行「$label」需要开启无障碍服务或 Root 权限（设置 → 设备控制与权限）")
    }

    fun statusSummary(context: Context, features: FeatureSettings): String = buildString {
        appendLine("手机控制：${if (features.phoneControlEnabled) "已启用" else "已关闭"}")
        appendLine("权限模式：${features.phoneMode}")
        appendLine("当前能力：${capabilityLabel(effectiveCapability(context, features))}")
        appendLine("所有文件访问：${if (hasAllFilesAccess(context)) "已授权" else "未授权"}")
        appendLine("无障碍服务：${if (accessibilityEnabled(context)) "已开启" else "未开启"}")
        appendLine("Shizuku：${if (isShizukuInstalled(context)) "已安装（需在 Shizuku 内启动服务并授权）" else "未安装"}")
        append("Root：${if (hasRoot()) "已授权" else "未检测到可用 su"}")
    }

    /** AI 工具执行入口（由 MiaoViewModel 在解析 <<<DEV_CALL>>> 后调用）。 */
    fun execute(context: Context, features: FeatureSettings, tool: String, args: org.json.JSONObject): DevToolResult {
        val fallbackTitle = when (tool) {
            "phone_list_files" -> "手机文件列表"
            "phone_read_file" -> "读取手机文件"
            "phone_open_app" -> "打开应用"
            "phone_action" -> "手机操作"
            "phone_shell" -> "Shell 命令"
            "phone_status" -> "手机控制状态"
            else -> "手机控制"
        }
        if (!features.phoneControlEnabled) {
            return DevToolResult(false, tool, fallbackTitle, tool, "手机控制未启用：请到「设置 → 设备控制与权限」开启")
        }
        return when (tool) {
            "phone_status" -> DevToolResult(true, tool, fallbackTitle, "权限状态", statusSummary(context, features))
            "phone_list_files" -> {
                val raw = args.optString("path").ifBlank { "/storage/emulated/0" }
                if (!hasAllFilesAccess(context)) {
                    return DevToolResult(
                        false, tool, fallbackTitle, raw,
                        "没有「所有文件访问权限」，无法列出手机共享存储。请到「设置 → 设备控制与权限」或「开发沙盒」页授权后再试。",
                    )
                }
                val dir = resolveSharedFile(context, raw)
                    ?: return DevToolResult(false, tool, fallbackTitle, raw, "路径不合法或超出可访问范围（仅支持 /storage/emulated/0 内路径）：$raw")
                if (!dir.exists()) return DevToolResult(false, tool, fallbackTitle, raw, "目录不存在：$raw")
                if (!dir.isDirectory) return DevToolResult(false, tool, fallbackTitle, raw, "不是目录：$raw")
                val entries = listDir(context, dir)
                val text = if (entries.isEmpty()) "（空目录）" else entries.take(100).joinToString("\n") { e ->
                    if (e.isDir) "📁 ${e.name}/" else "📄 ${e.name} · ${com.muyun.miao.core.dev.DevWorkspace.sizeLabel(e.size)}"
                }
                DevToolResult(true, tool, fallbackTitle, dir.absolutePath, text)
            }
            "phone_read_file" -> {
                val raw = args.optString("path").ifBlank { args.optString("file") }
                if (raw.isBlank()) return DevToolResult(false, tool, fallbackTitle, "（缺少 path）", "phone_read_file 需要 path 参数")
                if (!hasAllFilesAccess(context)) {
                    return DevToolResult(
                        false, tool, fallbackTitle, raw,
                        "没有「所有文件访问权限」，无法读取手机共享存储。请到「设置 → 设备控制与权限」或「开发沙盒」页授权后再试。",
                    )
                }
                val file = resolveSharedFile(context, raw)
                    ?: return DevToolResult(false, tool, fallbackTitle, raw, "路径不合法或超出可访问范围：$raw")
                if (!file.exists()) return DevToolResult(false, tool, fallbackTitle, raw, "文件不存在：$raw")
                if (file.isDirectory) {
                    return DevToolResult(false, tool, fallbackTitle, raw, "这是目录，请用 phone_list_files 列出内容")
                }
                val text = readSharedText(file, 6000)
                    ?: return DevToolResult(false, tool, fallbackTitle, raw, "文件为二进制或超过 4MB，无法按文本读取：$raw（大小 ${com.muyun.miao.core.dev.DevWorkspace.sizeLabel(file.length())}）")
                DevToolResult(
                    true, tool, fallbackTitle, file.absolutePath,
                    text.ifBlank { "（空文件）" },
                )
            }
            "phone_open_app" -> {
                val q = args.optString("query").ifBlank { args.optString("name") }.ifBlank { args.optString("package") }
                val res = openApp(context, q)
                if (res.isSuccess) DevToolResult(true, tool, fallbackTitle, q, res.getOrDefault("已打开应用"))
                else DevToolResult(false, tool, fallbackTitle, q, res.exceptionOrNull()?.message ?: "打开应用失败")
            }
            "phone_action" -> {
                val act = args.optString("action").ifBlank { args.optString("name") }
                val res = globalAction(context, act, features)
                if (res.isSuccess) DevToolResult(true, tool, fallbackTitle, act, res.getOrDefault("已执行"))
                else DevToolResult(false, tool, fallbackTitle, act, res.exceptionOrNull()?.message ?: "执行失败")
            }
            "phone_shell" -> {
                val cmd = args.optString("command").ifBlank { args.optString("cmd") }.trim()
                if (cmd.isBlank()) return DevToolResult(false, tool, fallbackTitle, "（缺少 command）", "phone_shell 需要 command 参数")
                val mode = features.phoneMode
                val rootOk = (mode == "root" || mode == "auto") && hasRoot()
                when {
                    rootOk -> {
                        val r = runRootShell(cmd)
                        DevToolResult(r.ok, tool, fallbackTitle, cmd, r.output.ifBlank { if (r.ok) "（无输出）" else "执行失败" })
                    }
                    mode == "shizuku" && isShizukuInstalled(context) -> {
                        val r = runAppShell(cmd)
                        DevToolResult(
                            r.ok, tool, fallbackTitle, cmd,
                            "（Shizuku 模式：当前直接以应用 shell 降级执行；如需提权请在 Shizuku 中授权本应用）\n" + r.output.ifBlank { "（无输出）" },
                        )
                    }
                    mode == "accessibility" -> DevToolResult(
                        false, tool, fallbackTitle, cmd,
                        "当前权限模式为无障碍，不支持执行 Shell 命令；请切换到 Root 或 Shizuku 模式。",
                    )
                    else -> DevToolResult(
                        false, tool, fallbackTitle, cmd,
                        "未检测到可用的 Root 权限（su 未授权）。请在「设置 → 设备控制与权限」中检测 Root、安装并授权 Shizuku，或改用无障碍模式执行基础操作。",
                    )
                }
            }
            else -> DevToolResult(
                false, tool, fallbackTitle, tool,
                "未知手机控制工具「$tool」。可用：phone_list_files / phone_read_file / phone_open_app / phone_open_url / phone_action / phone_shell / phone_status",
            )
        }
    }
}
