package com.muyun.miao.core.ai

import kotlin.math.min

/**
 * v0.4.0：网络错误分类与自动重试/续传退避（纯逻辑可单测）。
 * - 可重试：断网、切网、连接重置、DNS 失败、超时、流中断、5xx、429 等；
 * - 不可重试：鉴权失败、余额不足、参数错误、模型/路径不支持等，直接明确提示终止。
 */
object StreamRecovery {
    const val MAX_PRE_CONTENT_RETRIES = 4
    const val MAX_MID_STREAM_RESUMES = 3

    private val fatalKeys = listOf(
        "鉴权失败", "余额不足", "参数错误", "模型不存在", "不被服务商支持", "不支持该",
        "content_filter", "无效的请求", "缺少 api", "api key",
        "quota exceeded", "insufficient", "unauthorized", "forbidden", "invalid_request",
    )
    /** v0.4.8（Bug B1）：状态码改为词边界匹配，避免 "14040"/"40400" 等含 400/404 的消息被误判为不可重试。 */
    private val fatalCodeRegex = Regex("(?<![0-9])(400|401|402|403|404)(?![0-9])")
    private val retryKeys = listOf(
        "网络", "超时", "连接", "中断", "断网", "流式传输中断", "未收到结束标记", "服务端错误",
        "5xx", "请求过于频繁", "空响应", "没有返回内容",
        "dns", "解析失败", "重置", "reconnect", "timeout", "socket", "eof", "connection",
        "不可用", "暂时无法",
    )
    /** v0.5.2（B28）：重试侧数字状态码同样词边界匹配，避免 "15000" 含 "500" 被误判可重试。 */
    private val retryCodeRegex = Regex("(?<![0-9])(429|500|502|503|504)(?![0-9])")

    fun isFatal(message: String): Boolean {
        val m = message.trim().lowercase()
        if (m.isEmpty()) return false
        if (fatalKeys.any { m.contains(it) }) return true
        return fatalCodeRegex.containsMatchIn(m)
    }

    fun isRetryable(message: String): Boolean {
        val m = message.trim().lowercase()
        if (m.isEmpty()) return true
        // 上下文超限不做原样重试（会同样失败），交给上层做激进压缩后重发
        if (isContextOverflow(m)) return false
        if (isFatal(m)) return false
        return retryKeys.any { m.contains(it) } || retryCodeRegex.containsMatchIn(m)
    }

    private val overflowKeys = listOf(
        "context_length", "context length", "maximum context", "max context", "context window",
        "too many tokens", "token limit", "tokens exceed", "input is too long", "prompt is too long",
        "reduce the length", "context_overflow", "上下文过长", "上下文超长", "上下文长度", "超出上下文",
        "上下文窗口", "超出.*最大.*token", "请求体过大", "payload too large", "413",
    )

    /** v0.4.1：是否服务端上下文超限（可通过更激进压缩恢复，不应直接判失败）。 */
    fun isContextOverflow(message: String): Boolean {
        val m = message.trim().lowercase()
        if (m.isEmpty()) return false
        return overflowKeys.any { key ->
            if (key.contains(".*")) Regex(key).containsMatchIn(m) else m.contains(key)
        }
    }

    /** 指数退避（毫秒）；attempt 从 1 开始。 */
    fun backoffMs(attempt: Int, base: Long = 400L, cap: Long = 12_000L): Long {
        val a = attempt.coerceAtLeast(1)
        val raw = base shl min(a - 1, 6)
        return raw.coerceAtMost(cap)
    }

    fun summarize(message: String): String = when {
        isFatal(message) -> "不可重试错误"
        message.contains("网络") || message.contains("断网") || message.contains("连接") -> "网络中断，重连中"
        message.contains("超时") || message.contains("timeout", true) -> "请求超时，重试中"
        message.contains("未收到结束标记") || message.contains("中断") -> "流式中断，续传中"
        message.contains("429") || message.contains("频繁") -> "429 请求过多，重试中"
        message.contains("5xx") || message.contains("服务端") -> "服务端错误，重试中"
        else -> message.replace(Regex("\\s+"), " ").take(36)
    }
}

/**
 * v0.4.1：重试等待期间的手动「立即重试」信号。
 * CloudChatService 在指数退避等待时同时监听该信号，用户点击后立即结束等待进入下一次请求。
 */
object StreamRetrySignal {
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(
        extraBufferCapacity = 4,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    val events: kotlinx.coroutines.flow.SharedFlow<Unit> = _events

    fun requestRetry() {
        _events.tryEmit(Unit)
    }
}
