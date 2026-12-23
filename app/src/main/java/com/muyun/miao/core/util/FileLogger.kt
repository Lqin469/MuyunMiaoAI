package com.muyun.miao.core.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 轻量日志工具：保留 Aiqyll FileLogger 的静态调用面，并升级为「运行日志」实时面板的数据源（v0.1.74）。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 core/util/FileLogger.kt
 * Modified: 沐云杪AI v0.1.60 起同时写入 Logcat 与滚动文件（filesDir/logs/miao.log，单文件 512KB，保留 2 个备份）；
 * v0.1.74 起额外维护内存环形缓冲（最近 600 条，含完整堆栈）与 version StateFlow，供「运行日志」页实时展示、
 * 一键复制全部日志定位问题；安装全局未捕获异常处理器，App 闪退前把完整堆栈同步落盘到 miao.log。
 * v0.1.92（参考 Aiqyll 的分级日志策略）：运行日志只记录报错与异常（WARN/ERROR/CRASH），
 * 正常操作（发消息、记忆、引导、环境导入导出等 INFO/DEBUG）只写 Logcat，不写入运行日志面板与文件。
 * 请勿传入 API Key 等敏感内容。
 */
object FileLogger {
    private const val MAX_SIZE = 512 * 1024L
    private const val MAX_BACKUPS = 2
    private const val MAX_RECENT_LINES = 600
    private const val MAX_COPY_CHARS = 120_000
    private val lock = Any()
    private val timeFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US) }

    @Volatile
    private var logDir: File? = null

    private val recent = ArrayDeque<String>()
    private val _version = MutableStateFlow(0L)

    /** 每次写入（含崩溃、工具错误）自增，供 UI 实时收集刷新。 */
    val version: StateFlow<Long> = _version.asStateFlow()

    /** 由 MiaoApp.onCreate 调用，启用文件落盘并安装全局崩溃日志处理器；未调用时仅写 Logcat。 */
    fun init(context: Context) {
        runCatching {
            val dir = File(context.applicationContext.filesDir, "logs")
            if (!dir.exists()) dir.mkdirs()
            logDir = dir
        }
        installCrashHandler()
    }

    /** 当前日志文件（未初始化时为 null）。 */
    fun currentFile(context: Context): File = File(context.applicationContext.filesDir, "logs/miao.log")

    private fun timestamp(): String = timeFmt.get()?.format(Date()) ?: ""

    private fun formatThrowable(throwable: Throwable): String = runCatching {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        sw.toString().trimEnd().lines().take(60).joinToString("\n")
    }.getOrDefault("${throwable.javaClass.name}: ${throwable.message ?: ""}")

    private fun write(level: String, tag: String, message: String, throwable: Throwable?) {
        val head = buildString {
            append(timestamp()).append(' ').append(level).append('/').append(tag).append(": ").append(message)
            if (throwable != null) {
                append(" | ").append(throwable.javaClass.simpleName).append(": ").append(throwable.message ?: "")
            }
        }
        val stack = if (throwable != null) "\n" + formatThrowable(throwable) else ""
        val entry = head + stack
        synchronized(lock) {
            recent.addLast(entry)
            while (recent.size > MAX_RECENT_LINES) recent.removeFirst()
            _version.value = _version.value + 1
            val dir = logDir ?: return@synchronized
            runCatching {
                val file = File(dir, "miao.log")
                if (file.exists() && file.length() > MAX_SIZE) {
                    var i = MAX_BACKUPS
                    while (i >= 1) {
                        val target = File(dir, "miao.log.$i")
                        val prev = if (i == 1) file else File(dir, "miao.log.${i - 1}")
                        if (target.exists()) target.delete()
                        if (prev.exists()) prev.renameTo(target)
                        i--
                    }
                }
                file.appendText(entry + "\n", Charsets.UTF_8)
            }
        }
    }

    /** 安装全局未捕获异常处理器：闪退前同步写入完整堆栈，然后交回系统默认处理。 */
    fun installCrashHandler() {
        runCatching {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            if (previous is CrashLoggingHandler) return
            Thread.setDefaultUncaughtExceptionHandler(CrashLoggingHandler(previous))
        }
    }

    private class CrashLoggingHandler(private val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                // 同步写文件，确保进程结束前落盘
                write("E", "CRASH", "未捕获异常导致闪退 · thread=${thread.name} · ${throwable.javaClass.name}: ${throwable.message ?: ""}", throwable)
                runCatching { Log.e("MiaoCrash", "uncaught exception", throwable) }
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                runCatching { android.os.Process.killProcess(android.os.Process.myPid()) }
            }
        }
    }

    /** 内存中最近日志快照（按时间顺序，含堆栈，最多 600 条）。 */
    fun recentSnapshot(): List<String> = synchronized(lock) { recent.toList() }

    /** 读取当前日志尾部（优先持久化文件尾部，未落盘时回退内存快照；便于复制给开发者定位）。 */
    fun copySnapshot(context: Context?): String = synchronized(lock) {
        val persisted = runCatching {
            val f = context?.let { currentFile(it) }
            if (f != null && f.isFile && f.length() > 0L) {
                val text = f.readText(Charsets.UTF_8)
                if (text.length > 200_000) text.takeLast(200_000) else text
            } else {
                ""
            }
        }.getOrDefault("")
        val merged = persisted.ifBlank { recent.joinToString("\n").trim() }
        if (merged.length > MAX_COPY_CHARS) merged.takeLast(MAX_COPY_CHARS) else merged
    }.ifBlank { "（暂无运行日志）" }

    fun clear(context: Context?) {
        synchronized(lock) {
            recent.clear()
            runCatching {
                val dir = logDir ?: context?.applicationContext?.filesDir?.let { File(it, "logs") }
                dir?.listFiles()?.filter { it.name.startsWith("miao.log") }?.forEach { runCatching { it.delete() } }
            }
            _version.value = _version.value + 1
        }
    }

    /** v0.1.92：调试日志只写 Logcat，不进入运行日志（仅保留报错/异常）。 */
    fun d(tag: String, message: String) {
        runCatching { Log.d(tag, message) }
    }

    fun i(tag: String, message: String) {
        runCatching { Log.i(tag, message) }
    }

    fun i(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.i(tag, message, throwable) }
    }

    fun w(tag: String, message: String) {
        runCatching { Log.w(tag, message) }
        write("W", tag, message, null)
    }

    fun w(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.w(tag, message, throwable) }
        write("W", tag, message, throwable)
    }

    fun e(tag: String, message: String) {
        runCatching { Log.e(tag, message) }
        write("E", tag, message, null)
    }

    fun e(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.e(tag, message, throwable) }
        write("E", tag, message, throwable)
    }
}
