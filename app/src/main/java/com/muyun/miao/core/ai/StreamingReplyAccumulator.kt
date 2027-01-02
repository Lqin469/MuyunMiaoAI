package com.muyun.miao.core.ai

/** 悬浮窗回复刷新载荷：整段快照覆盖 或 追加增量。 */
sealed interface ReplyFlush {
    data class Snapshot(val text: String) : ReplyFlush
    data class Delta(val text: String) : ReplyFlush
}

/**
 * v0.5.6（Bug B30）：流式回复「增量/快照」跟踪器（纯逻辑，可单测）。
 *
 * 处理四种可见文本变化：
 * - 增长（前缀扩展）：累计增量，走 [ReplyFlush.Delta]；
 * - 收缩（清洗掉被剥离片段）：记录全文快照，走 [ReplyFlush.Snapshot] 覆盖悬浮窗（B8）；
 * - 收缩后再增长：快照尚未 flush 时继续增长，直接更新快照为最新全文，
 *   不再把 delta 放进增量缓冲导致 flush 快照时被清空丢失（B30）；
 * - 非前缀改写：同样以最新全文快照覆盖，避免追加拼出重复文本。
 */
class StreamingReplyAccumulator {

    private var lastPushed: String = ""
    private val deltas = StringBuilder()
    private var snapshot: String? = null

    /** 喂入当前可见全文；返回是否产生了待刷新内容。 */
    fun onVisible(visible: String): Boolean {
        if (visible == lastPushed) return false
        val added = when {
            visible.startsWith(lastPushed) -> visible.substring(lastPushed.length)
            lastPushed.startsWith(visible) -> {
                // 收缩：用最新全文快照覆盖悬浮窗
                snapshot = visible
                deltas.setLength(0)
                ""
            }
            else -> {
                // 非前缀改写：整段快照覆盖，避免旧文本+新文本拼接重复
                snapshot = visible
                deltas.setLength(0)
                ""
            }
        }
        lastPushed = visible
        if (added.isNotEmpty()) {
            if (snapshot != null) {
                // 快照未 flush 时再次增长：更新快照为最新全文（修复收缩后增长 delta 被丢弃）
                snapshot = visible
            } else {
                deltas.append(added)
            }
        }
        return snapshot != null || deltas.isNotEmpty()
    }

    /** 取出待推送给悬浮窗的内容；快照优先。 */
    fun takePending(): ReplyFlush? {
        snapshot?.let { snap ->
            snapshot = null
            deltas.setLength(0)
            return ReplyFlush.Snapshot(snap)
        }
        if (deltas.isEmpty()) return null
        val text = deltas.toString()
        deltas.setLength(0)
        return ReplyFlush.Delta(text)
    }

    /** 当前已推送到悬浮窗的文本（测试/调试用）。 */
    internal fun lastPushedForTest(): String = lastPushed
}
