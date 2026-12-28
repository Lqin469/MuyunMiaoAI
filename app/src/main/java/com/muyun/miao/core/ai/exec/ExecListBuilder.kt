package com.muyun.miao.core.ai.exec

import com.muyun.miao.core.model.ChatMessage

/**
 * v0.3.01（13 §3.2/§3.7）：把扁平消息列表 + 运行时执行状态投影为可折叠的执行列表。
 * - 用户消息始终可见；其后属于同一轮的助手/工具消息由 TurnHeader 控制折叠（历史轮默认收起、运行轮展开）；
 * - 同一轮内连续 ≥2 个工具调用归入 GroupHeader（默认收起，展开才渲染子工具行）；
 * - 旧会话/无运行时状态时退化为原顺序逐条渲染（不阻塞）。
 */
sealed interface ExecItem {
    val key: String
    data class Message(val message: ChatMessage) : ExecItem {
        override val key: String get() = "m:${message.id}"
    }
    data class TurnHeader(val turnId: String, val summary: TurnSummary, val expanded: Boolean) : ExecItem {
        override val key: String get() = "t:$turnId"
    }
    data class GroupHeader(
        val groupId: String,
        val count: Int,
        val failed: Int,
        val expanded: Boolean,
        val running: Boolean,
    ) : ExecItem {
        override val key: String get() = "g:$groupId"
    }
}

object ExecListBuilder {
    fun build(messages: List<ChatMessage>, exec: ExecutionUiState): List<ExecItem> {
        val out = ArrayList<ExecItem>(messages.size + 4)
        val emittedGroups = HashSet<String>()

        fun appendBody(range: List<ChatMessage>) {
            for (m in range) {
                if (m.role == "tool") {
                    val callId = m.toolCallId.ifBlank { "c${m.id}" }
                    val group = exec.groupOf(callId)
                    if (group != null && group.callIds.size >= 2) {
                        if (emittedGroups.add(group.groupId)) {
                            val states = group.callIds.mapNotNull { exec.tools[it] }
                            val failed = states.count { it.status == ToolCallStatus.ERROR || it.status == ToolCallStatus.REJECTED }
                            val running = states.any { it.status == ToolCallStatus.RUNNING || it.status == ToolCallStatus.QUEUED } ||
                                exec.turns[group.turnId]?.status == TurnStatus.RUNNING
                            out += ExecItem.GroupHeader(
                                groupId = group.groupId,
                                count = group.callIds.size,
                                failed = failed,
                                expanded = exec.isGroupExpanded(group.groupId),
                                running = running,
                            )
                        }
                        if (exec.isGroupExpanded(group.groupId)) out += ExecItem.Message(m)
                    } else {
                        out += ExecItem.Message(m)
                    }
                } else {
                    out += ExecItem.Message(m)
                }
            }
        }

        var i = 0
        while (i < messages.size) {
            val m = messages[i]
            if (m.role == "user") {
                var j = i + 1
                while (j < messages.size && messages[j].role != "user") j++
                out += ExecItem.Message(m)
                val chunk = messages.subList(i + 1, j)
                var turnId: String? = null
                var summary: TurnSummary? = null
                for (c in chunk) {
                    if (c.role == "assistant") {
                        val tid = "turn-${c.id}"
                        val s = exec.turns[tid]
                        if (s != null) {
                            turnId = tid
                            summary = s
                            break
                        }
                    }
                }
                if (turnId != null && summary != null && summary.toolCallCount > 0) {
                    val expanded = exec.isTurnExpanded(turnId)
                    out += ExecItem.TurnHeader(turnId, summary, expanded)
                    if (expanded) appendBody(chunk)
                } else {
                    appendBody(chunk)
                }
                i = j
            } else {
                val nextUser = (i + 1 until messages.size).firstOrNull { messages[it].role == "user" } ?: messages.size
                appendBody(messages.subList(i, nextUser))
                i = nextUser
            }
        }
        return out
    }
}
