package com.muyun.miao.core.device

import android.content.pm.PackageManager
import android.os.Handler
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/**
 * Shizuku 桥接（v0.1.52）：
 * - 之前只判断「Shizuku 是否安装」就当作已授权，App 未声明 ShizukuProvider，Shizuku 里也看不到沐云杪AI；
 * - 现按官方 Shizuku-API 接入：Manifest 声明 ShizukuProvider，用 Shizuku.requestPermission 在应用内直接弹授权框
 *   （无需跳转到 Shizuku 应用手动授权），并用 Shizuku 服务端 IShizukuService.newProcess 以 shell/root 身份执行命令。
 */
object ShizukuSupport {
    const val REQUEST_CODE = 0x5348

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    /** 已安装 Shizuku 且服务正在运行、版本受支持，但可能尚未授权。 */
    fun isReady(): Boolean =
        isBinderAlive() && runCatching { !Shizuku.isPreV11() }.getOrDefault(false)

    /** 真正已获得 Shizuku 授权（binder 存活 + checkSelfPermission == GRANTED）。 */
    fun hasPermission(): Boolean {
        if (!isReady()) return false
        return runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    }

    fun shouldShowRationale(): Boolean =
        isReady() && runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)

    /** 在当前应用内弹出 Shizuku 授权对话框（不跳转 Shizuku 应用）；返回是否成功发起。 */
    fun requestPermission(): Boolean = runCatching {
        if (!isReady()) return false
        Shizuku.requestPermission(REQUEST_CODE)
        true
    }.getOrDefault(false)

    fun addPermissionListener(listener: Shizuku.OnRequestPermissionResultListener, handler: Handler? = null) {
        runCatching {
            if (handler != null) Shizuku.addRequestPermissionResultListener(listener, handler)
            else Shizuku.addRequestPermissionResultListener(listener)
        }
    }

    fun removePermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    /** 通过 Shizuku 服务端执行 shell 命令（ADB shell / root 身份，取决于 Shizuku 启动方式）。 */
    fun runShell(command: String, timeoutMs: Long = 20_000L, onOutput: (String) -> Unit = {}): PhoneControl.ShellResult {
        if (!hasPermission()) {
            return PhoneControl.ShellResult(false, "未获取 Shizuku 权限：请在「设备控制与权限 → Shizuku」点「授权」并在弹窗中允许")
        }
        return runCatching {
            val binder = Shizuku.getBinder()
                ?: return PhoneControl.ShellResult(false, "Shizuku 服务未运行，请先在 Shizuku 中启动服务")
            val service = IShizukuService.Stub.asInterface(binder)
            val proc = service.newProcess(arrayOf("sh", "-c", command), null, null)
            val out = StringBuilder()
            val err = StringBuilder()
            val reader = Thread {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(proc.inputStream).use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                            synchronized(out) { out.appendLine(line) }
                            runCatching { onOutput(line) }
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            // v0.1.60（安全审计问题 10）：同时读取 stderr，避免命令失败时只看到退出码看不到错误原因
            val errReader = Thread {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(proc.errorStream).use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                            synchronized(err) { err.appendLine(line) }
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            val deadline = System.currentTimeMillis() + timeoutMs
            while (proc.alive() && System.currentTimeMillis() < deadline) {
                runCatching { Thread.sleep(20) }
            }
            val timedOut = runCatching { proc.alive() }.getOrDefault(false)
            if (timedOut) runCatching { proc.destroy() }
            reader.join(1000)
            errReader.join(1000)
            val stdoutText = synchronized(out) { out.toString().trim() }
            val stderrText = synchronized(err) { err.toString().trim() }
            val text = when {
                stdoutText.isBlank() -> stderrText
                stderrText.isBlank() -> stdoutText
                else -> "$stdoutText\n$stderrText"
            }
            val exit = runCatching { proc.exitValue() }.getOrDefault(if (timedOut) -1 else 0)
            val finalText = when {
                timedOut -> (if (text.isEmpty()) "" else "$text\n") + "（命令执行超时）"
                else -> text
            }
            PhoneControl.ShellResult(exit == 0 && !timedOut, finalText)
        }.getOrElse { e ->
            PhoneControl.ShellResult(false, "Shizuku 执行失败：${e.message ?: "未知错误"}")
        }
    }
}
