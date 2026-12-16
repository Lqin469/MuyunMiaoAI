package com.muyun.miao.core.util

import android.util.Log

/**
 * 轻量日志工具：保留 Aiqyll FileLogger 的静态调用面，实现精简为 Logcat 输出。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 core/util/FileLogger.kt
 * Modified: 沐云杪AI 无日志查看页，仅保留 i/d/w/e 并写入 Logcat，不落盘。
 */
object FileLogger {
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
    }

    fun w(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.w(tag, message, throwable) }
    }

    fun e(tag: String, message: String) {
        runCatching { Log.e(tag, message) }
    }

    fun e(tag: String, message: String, throwable: Throwable?) {
        runCatching { Log.e(tag, message, throwable) }
    }
}
