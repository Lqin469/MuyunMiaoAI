package com.muyun.miao.core.dev

import java.io.Closeable
import java.io.Reader

/**
 * v0.1.84（参考 Aiqyll BoundedLineReader / BoundedOutput 设计，独立重写，GPL-3.0 同源兼容）：
 * PRoot 子进程输出按行限幅读取 + 头尾限幅累积，避免超长单行（minified JS / base64 / 畸形输出）与
 * 海量重复行把内存和 GC 压力拉满；对低内存手机与长任务更省电、更不容易 OOM。
 */
internal const val STREAM_LINE_MAX_CHARS = 16_384
internal const val STREAM_LINE_TRUNCATED_NOTE = "…（该行输出过长，已截断）"

/** 逐行读取 Reader，每行最多保留 [maxChars] 个字符，超出部分丢弃并标记 truncated；支持 CRLF/CR。 */
internal class BoundedLineReader(
    private val reader: Reader,
    private val maxChars: Int = STREAM_LINE_MAX_CHARS,
) : Closeable {
    data class Line(val text: String, val truncated: Boolean)

    private val buf = CharArray(8192)
    private var pos = 0
    private var len = 0
    private var eof = false
    private var skipLf = false

    fun readLine(): Line? {
        val sb = StringBuilder()
        var truncated = false
        var sawContent = false
        while (true) {
            if (pos >= len) {
                if (eof) return if (sawContent) Line(sb.toString(), truncated) else null
                len = reader.read(buf)
                if (len <= 0) {
                    len = 0
                    eof = true
                    continue
                }
                pos = 0
            }
            val c = buf[pos++]
            if (skipLf) {
                skipLf = false
                if (c == '\n') continue
            }
            when (c) {
                '\n' -> return Line(sb.toString(), truncated)
                '\r' -> {
                    skipLf = true
                    return Line(sb.toString(), truncated)
                }
                else -> {
                    sawContent = true
                    if (sb.length < maxChars) sb.append(c) else truncated = true
                }
            }
        }
    }

    override fun close() {
        reader.close()
    }
}

/**
 * 命令输出限幅累积器：只保留开头 [headLimit] 与结尾 [tailLimit] 字符，中间丢弃并附省略说明。
 * 尾部用分块队列滑动，避免每来一行都对大 StringBuilder 做中间删除（长任务下显著降低 CPU/GC）。
 */
internal class BoundedOutput(
    private val headLimit: Int = 16_000,
    private val tailLimit: Int = 24_000,
) {
    private val head = StringBuilder()
    private val tailChunks = ArrayDeque<String>()
    private var tailChars = 0
    private var total = 0L

    val totalChars: Long get() = total
    val truncated: Boolean get() = total > head.length + tailChars

    fun append(text: String) {
        if (text.isEmpty()) return
        total += text.length
        if (head.length < headLimit) {
            val room = headLimit - head.length
            if (text.length <= room) {
                head.append(text)
                return
            }
            head.append(text, 0, room)
            appendTail(text.substring(room))
        } else {
            appendTail(text)
        }
    }

    private fun appendTail(part: String) {
        if (part.isEmpty() || tailLimit <= 0) return
        tailChunks.addLast(part)
        tailChars += part.length
        while (tailChars > tailLimit && tailChunks.isNotEmpty()) {
            val first = tailChunks.first()
            val excess = tailChars - tailLimit
            tailChunks.removeFirst()
            if (first.length <= excess) {
                tailChars -= first.length
            } else {
                tailChunks.addFirst(first.substring(excess))
                tailChars -= excess
            }
        }
    }

    fun build(): String {
        val tailText = if (tailChunks.isEmpty()) "" else tailChunks.joinToString("")
        if (!truncated) return head.toString() + tailText
        val omitted = total - head.length - tailChars
        return buildString {
            append(head)
            if (tailChars == 0) {
                append("\n…（已省略后续 ").append(omitted).append(" 字符）")
            } else {
                append("\n…（输出过长，已省略中间 ").append(omitted).append(" 字符；仅保留开头与结尾）…\n")
                append(tailText)
            }
        }
    }
}

/**
 * 把本地相对 UTC 的分钟偏移（东八区 = +480）转成 POSIX TZ 字符串（如 `<UTC+8>-8`）。
 * 供 rootfs 缺少 /usr/share/zoneinfo/<id>（精简 Alpine/Ubuntu 镜像常见）时注入 TZ，
 * 让容器内 date / Python / Node / JVM 时区跟随手机（Aiqyll containerTimeZone 同思路重写）。
 */
internal fun posixTimeZoneFor(localMinutes: Int): String {
    if (localMinutes == 0) return "UTC0"
    val abs = kotlin.math.abs(localMinutes)
    val hours = abs / 60
    val minutes = abs % 60
    val localSign = if (localMinutes > 0) "+" else "-"
    val posixSign = if (localMinutes > 0) "-" else "+"
    val offset = if (minutes == 0) "$hours" else "%d:%02d".format(hours, minutes)
    return "<UTC$localSign$hours>$posixSign$offset"
}
