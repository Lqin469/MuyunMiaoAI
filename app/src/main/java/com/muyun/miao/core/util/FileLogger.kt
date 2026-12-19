package com.muyun.miao.core.util

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 轻量日志工具：保留 Aiqyll FileLogger 的静态调用面。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 core/util/FileLogger.kt
 * Modified: 沐云杪AI v0.1.60 起同时写入 Logcat 与滚动文件（filesDir/logs/miao.log，单文件 512KB，保留 2 个备份），
 * 便于线上问题回溯；请勿传入 API Key 等敏感内容。
 */
object FileLogger {
    private const val MAX_SIZE = 512 * 1024L
    private const val MAX_BACKUPS = 2
    private val lock = Any()

    @Volatile
    private var logDir: File? = null

    /** 由 MiaoApp.onCreate 调用，启用文件落盘；未调用时仅写 Logcat。 */
    fun init(context: Context) {
        runCatching {
            val dir = File(context.applicationContext.filesDir, "logs")
            if (!dir.exists()) dir.mkdirs()
            logDir = dir
        }
    }

    /** 当前日志文件（未初始化时为 null）。 */
    fun currentFile(context: Context): File = File(context.applicationContext.filesDir, "logs/miao.log")

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private fun write(level: String, tag: String, message: String, throwable: Throwable?) {
        val dir = logDir ?: return
        val line = buildString {
            append(timestamp()).append(' ').append(level).append('/').append(tag).append(": ").append(message)
            if (throwable != null) {
                append(" | ").append(throwable.javaClass.simpleName).append(": ").append(throwable.message ?: "")
            }
            append('\n')
        }
        runCatching {
            synchronized(lock) {
                val file = File(dir, "miao.log")
                if (file.exists() && file.length() > MAX_SIZE) {
                    var i = MAX_BACKUPS
                    while (i >= 1) {
                        val target = File(dir, "miao.log.$i")
                        if (i == MAX_BACKUPS && target.exists()) target.delete()
                        val prev = if (i == 1) file else File(dir, "miao.log.${i - 1}")
                        if (i > 1) {
                            if (target.exists()) target.delete()
                            if (prev.exists()) prev.renameTo(target)
                        } else {
                            if (target.exists()) target.delete()
                            if (file.exists()) file.renameTo(target)
                        }
                        i--
                    }
                }
                file.appendText(line, Charsets.UTF_8)
            }
        }
    }

    fun d(tag: String, message: String) {
        runCatching { Log.d(tag, message) }
        write("D", tag, message, null)
    }

    fun i(tag: String, message: String) {
        runCatching { Log.i(tag, message) }
        write("I", tag, message, null)
    }

    fun i(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.i(tag, message, throwable) }
        write("I", tag, message, throwable)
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
