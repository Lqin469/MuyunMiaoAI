package com.muyun.miao.core.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import com.muyun.miao.core.dev.ApkInspector
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v0.1.88：APK 安装器
 * - 安装前先用 PackageManager 校验 APK 是否可解析（避免把坏包交给系统安装器后只提示「安装包已损坏」）；
 * - 设备已授权 Root / Shizuku 时优先静默安装（pm install -r -d -S <size> 流式写入，不依赖共享路径可读）；
 * - 无提权权限时走标准 PackageInstaller 会话（不依赖 FileProvider 授权给第三方安装器），
 *   系统要求用户确认时由 [ApkInstallReceiver] 拉起确认页并回传结果。
 */
object ApkInstaller {
    const val ACTION_INSTALL_RESULT = "com.muyun.miao.action.APK_INSTALL_RESULT"
    const val REQUEST_CODE_BASE = 0x5341

    data class Result(
        val ok: Boolean,
        val silent: Boolean = false,
        val message: String,
        val backend: String = "",
        val pendingUserAction: Boolean = false,
    )

    /** v0.1.89：安装失败/不可安装的详细原因（聊天页用可滚动 + 可复制的弹窗展示）。 */
    data class InstallIssue(
        val title: String,
        val detail: String,
        val openUnknownSources: Boolean = false,
        val ts: Long = System.currentTimeMillis(),
    )

    private val _issue = MutableStateFlow<InstallIssue?>(null)
    val issue: StateFlow<InstallIssue?> = _issue.asStateFlow()

    @Volatile
    private var pendingInstallName: String = ""

    fun reportIssue(title: String, detail: String, openUnknownSources: Boolean = false) {
        _issue.value = InstallIssue(title, detail.trim().ifBlank { "安装失败（系统未返回原因）" }, openUnknownSources)
    }

    fun clearIssue() {
        _issue.value = null
    }

    /** 当前可用的静默安装后端：Root 优先，其次 Shizuku；空串表示无提权权限。 */
    fun silentBackend(): String = runCatching {
        when {
            PhoneControl.hasRoot() -> "Root"
            ShizukuSupport.hasPermission() -> "Shizuku"
            else -> ""
        }
    }.getOrDefault("")

    /** 安装前校验 APK 是否能被系统解析；返回 null 表示合法，否则返回可读原因。 */
    fun validate(context: Context, file: File): String? {
        if (!file.exists() || !file.isFile) return "APK 文件不存在：${file.absolutePath}"
        if (file.length() < 1024) return "APK 文件过小（${file.length()} 字节），可能未完整写入"
        val info = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_ACTIVITIES)
        }.getOrNull()
        if (info == null) {
            val detail = runCatching { ApkInspector.axmlDump(file).take(220) }.getOrDefault("")
            return "系统无法解析该 APK（Manifest 结构不符合 Android 规范或文件损坏）。$detail".trim()
        }
        if (info.packageName.isNullOrBlank()) return "APK 未声明有效包名"
        return null
    }

    /** 是否需要引导用户开启「安装未知应用」权限（正常安装器路径需要；静默安装不需要）。 */
    fun needsUnknownSourcesPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()

    fun openUnknownSourcesSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** 静默安装：Root 或 Shizuku 可用时，通过 pm install -S 流式写入 APK。 */
    fun silentInstall(context: Context, file: File, timeoutMs: Long = 180_000L): Result {
        val backend = silentBackend()
        if (backend.isBlank()) {
            return Result(false, false, "未获得 Root 或 Shizuku 权限，无法静默安装", "")
        }
        return try {
            // 优先：复制到 /data/local/tmp 再 pm install（Android 14 起 system_server 不能直接读 /sdcard，路径安装必须用 /data/local/tmp）；
            // 失败（例如 APK 在应用私有目录、shell 无权读取 cp）再用 -S 流式写入兜底。
            fun shellQuote(raw: String): String = "'" + raw.replace("'", "'\\''") + "'"
            val tmpApk = "/data/local/tmp/miao_install_${System.currentTimeMillis()}.apk"
            val qSrc = shellQuote(file.absolutePath)
            val qTmp = shellQuote(tmpApk)
            val stagedCmd = "cp $qSrc $qTmp && chmod 644 $qTmp && pm install -r -d $qTmp; rm -f $qTmp"
            val direct = if (backend == "Root") {
                PhoneControl.runRootShell(stagedCmd, timeoutMs)
            } else {
                ShizukuSupport.runShell(stagedCmd, timeoutMs)
            }
            val directOut = direct.output.trim()
            if (direct.ok && directOut.contains("Success")) {
                return Result(true, true, "$backend 静默安装成功", backend)
            }
            val streamCmd = "pm install -r -d -S ${file.length()}"
            val (ok, output) = if (backend == "Root") {
                runProcessStreaming(arrayOf("su", "-c", streamCmd), file, timeoutMs, mergeError = true)
            } else {
                runShizukuStreaming(streamCmd, file, timeoutMs)
            }
            val streamOut = output.trim()
            val success = ok && streamOut.contains("Success")
            val detail = listOf(directOut, streamOut).filter { it.isNotBlank() }.joinToString("\n").ifBlank { "未知错误" }
            Result(
                ok = success,
                silent = true,
                message = if (success) "$backend 静默安装成功" else "$backend 静默安装失败：${detail.take(300)}",
                backend = backend,
            )
        } catch (e: Exception) {
            Result(false, true, "静默安装异常：${e.message ?: "未知错误"}", backend)
        }
    }

    /** 标准用户确认安装：走 PackageInstaller 会话，结果由 [ApkInstallReceiver] 回传。 */
    fun installWithSession(context: Context, file: File): Result {
        pendingInstallName = file.name
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setInstallReason(PackageManager.INSTALL_REASON_USER)
            }
        }
        var sessionId = -1
        return try {
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
                val callback = Intent(context, ApkInstallReceiver::class.java).setAction(ACTION_INSTALL_RESULT)
                val pending = android.app.PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE_BASE + (sessionId and 0xFFFF),
                    callback,
                    pendingIntentFlags(),
                )
                session.commit(pending.intentSender)
            }
            Result(true, false, "已提交安装，等待系统确认…", "", pendingUserAction = true)
        } catch (e: Exception) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            Result(false, false, "提交安装失败：${e.message ?: "未知错误"}")
        }
    }

    private fun pendingIntentFlags(): Int =
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.app.PendingIntent.FLAG_MUTABLE else 0

    private fun runProcessStreaming(
        cmd: Array<String>,
        file: File,
        timeoutMs: Long,
        mergeError: Boolean,
    ): Pair<Boolean, String> {
        val pb = ProcessBuilder(*cmd)
        if (mergeError) pb.redirectErrorStream(true)
        val process = pb.start()
        val out = StringBuilder()
        val err = StringBuilder()
        val outThread = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                    synchronized(out) { out.appendLine(line) }
                }
            }
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            runCatching {
                process.errorStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                    synchronized(err) { err.appendLine(line) }
                }
            }
        }.apply { isDaemon = true; start() }
        val writeFailure = AtomicReference<Throwable?>(null)
        val writer = Thread {
            runCatching {
                file.inputStream().use { input ->
                    process.outputStream.use { output -> input.copyTo(output) }
                }
            }.onFailure { writeFailure.set(it) }
        }.apply { isDaemon = true; start() }
        val finished = runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!finished) {
            runCatching { process.destroyForcibly() }
            writer.interrupt()
            return false to "安装超时（${timeoutMs / 1000} 秒）"
        }
        runCatching { writer.join(1500) }
        runCatching { outThread.join(1000) }
        runCatching { errThread.join(1000) }
        val outText = synchronized(out) { out.toString() }
        val errText = synchronized(err) { err.toString() }
        val text = buildString {
            append(outText)
            if (errText.isNotBlank() && !outText.contains(errText.trim())) append(errText)
        }.trim()
        val writeErr = writeFailure.get()
        if (writeErr != null && text.isBlank()) return false to "写入安装数据失败：${writeErr.message ?: "未知错误"}"
        return (process.exitValue() == 0 && writeErr == null) to text
    }

    private fun runShizukuStreaming(cmd: String, file: File, timeoutMs: Long): Pair<Boolean, String> {
        if (!ShizukuSupport.hasPermission()) return false to "未获得 Shizuku 授权"
        val binder = runCatching { Shizuku.getBinder() }.getOrNull()
            ?: return false to "Shizuku 服务未运行"
        val service = IShizukuService.Stub.asInterface(binder)
        val proc = service.newProcess(arrayOf("sh", "-c", cmd), null, null)
        val out = StringBuilder()
        val err = StringBuilder()
        val outThread = Thread {
            runCatching {
                ParcelFileDescriptor.AutoCloseInputStream(proc.inputStream).bufferedReader(Charsets.UTF_8).use { br ->
                    br.forEachLine { line -> synchronized(out) { out.appendLine(line) } }
                }
            }
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            runCatching {
                ParcelFileDescriptor.AutoCloseInputStream(proc.errorStream).bufferedReader(Charsets.UTF_8).use { br ->
                    br.forEachLine { line -> synchronized(err) { err.appendLine(line) } }
                }
            }
        }.apply { isDaemon = true; start() }
        val writeFailure = AtomicReference<Throwable?>(null)
        val writer = Thread {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(proc.outputStream).use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                }
            }.onFailure { writeFailure.set(it) }
        }.apply { isDaemon = true; start() }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (runCatching { proc.alive() }.getOrDefault(false) && System.currentTimeMillis() < deadline) {
            runCatching { Thread.sleep(50) }
        }
        val timedOut = runCatching { proc.alive() }.getOrDefault(false)
        if (timedOut) runCatching { proc.destroy() }
        runCatching { writer.join(1500) }
        runCatching { outThread.join(1000) }
        runCatching { errThread.join(1000) }
        if (timedOut) return false to "安装超时（${timeoutMs / 1000} 秒）"
        val exitCode = runCatching { proc.exitValue() }.getOrDefault(-1)
        val outText = synchronized(out) { out.toString() }
        val errText = synchronized(err) { err.toString() }
        val text = buildString {
            append(outText)
            if (errText.isNotBlank() && !outText.contains(errText.trim())) append(errText)
        }.trim()
        val writeErr = writeFailure.get()
        if (writeErr != null && text.isBlank()) return false to "写入安装数据失败：${writeErr.message ?: "未知错误"}"
        return (exitCode == 0 && writeErr == null) to text
    }
}
