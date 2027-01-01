package com.muyun.miao.core.ai.exec

import com.muyun.miao.core.model.ChatMessage

/**
 * v0.3.15（对齐 Aiqyll 展示规则）：把扁平消息列表 + 运行时执行状态投影为可折叠的执行列表。
 * - 每轮「过程」（思考 / 工具调用分组 / 中间助手正文）收进整轮折叠头；
 * - 每轮「结果」= 轮内最后一条有可见正文的助手消息（结果摘要），**始终独立于步骤**常显在
 *   折叠头下方，无论步骤折叠与否都直接显示；结果消息的思考链抽回步骤里；
 * - 当前运行轮不提前定结果（末尾内容仍在生成），整轮默认展开；历史轮默认收起；
 * - 同一轮内连续 ≥2 个工具调用归入 GroupHeader（默认收起，展开才渲染子工具行）；
 * - 旧会话/无运行时状态时退化为原顺序逐条渲染（不阻塞）。
 */
enum class MessagePart {
    /** 完整渲染（思考 + 技能行 + 正文 + 交付文件）。 */
    FULL,
    /** 只渲染思考链 / 技能使用行（结果消息的思考归入执行步骤）。 */
    REASONING_ONLY,
    /** 只渲染正文 / 交付文件 / 报错操作（轮结果摘要，始终常显在步骤之外）。 */
    CONTENT_ONLY,
}

sealed interface ExecItem {
    val key: String
    /**
     * @param reasoningElapsedMs v0.4.8：合并后的整条思考链总耗时（同轮多段思考/跨工具思考相加）。
     * 旧实现只取首条消息的计时（每次只算到 0.x 秒），导致「思考时间不变化」。
     */
    data class Message(
        val message: ChatMessage,
        val part: MessagePart = MessagePart.FULL,
        val reasoningElapsedMs: Long? = null,
    ) : ExecItem {
        override val key: String get() = when (part) {
            MessagePart.REASONING_ONLY -> "m:${message.id}#r"
            else -> "m:${message.id}"
        }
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
    /** v0.4.0：任务完成/结束后结果下方的「总耗时 + 复制」操作条（仅完成轮且有耗时）。 */
    data class ResultFooter(
        val messageId: Long,
        val durationMs: Long,
        val content: String,
    ) : ExecItem {
        override val key: String get() = "f:$messageId"
    }
}

object ExecListBuilder {
    fun build(messages: List<ChatMessage>, exec: ExecutionUiState): List<ExecItem> {
        val out = ArrayList<ExecItem>(messages.size + 4)

        /** 一轮内的过程项（保持原序）：工具按分组折叠，空占位助手跳过；结果消息本体跳过，必要时抽思考项。 */
        fun buildProcess(
            range: List<ChatMessage>,
            result: ChatMessage?,
            emittedGroups: MutableSet<String>,
        ): List<ExecItem> {
            val items = ArrayList<ExecItem>(range.size)
            var reasoningIdx = -1

            // v0.4.6：同一轮内被工具调用隔开的纯思考消息、以及结果消息的思考，统一并入一条「思考链」条目。
            // 旧实现只合并相邻纯思考消息，几十次工具调用就会渲染出几十行「思考 X 秒」，列表又长又密。
            // v0.4.8：合并时同步累加各段思考计时，展示整轮真实思考总耗时（不再只显示第一段的 0.x 秒）。
            fun mergeReasoning(source: ChatMessage) {
                val text = source.reasoning
                if (text.isBlank()) return
                val pieceMs = exec.reasoningElapsedMs("msg-${source.id}")
                val prev = items.getOrNull(reasoningIdx) as? ExecItem.Message
                if (prev != null && prev.part != MessagePart.CONTENT_ONLY) {
                    val total = when {
                        prev.reasoningElapsedMs == null -> pieceMs
                        pieceMs == null -> prev.reasoningElapsedMs
                        else -> prev.reasoningElapsedMs + pieceMs
                    }
                    items[reasoningIdx] = prev.copy(
                        message = prev.message.copy(
                            reasoning = listOf(prev.message.reasoning, text).filter { it.isNotBlank() }.joinToString("\n\n"),
                        ),
                        reasoningElapsedMs = total,
                    )
                    return
                }
                reasoningIdx = items.size
                items += ExecItem.Message(
                    source.copy(content = "", files = emptyList(), skillName = ""),
                    MessagePart.REASONING_ONLY,
                    pieceMs,
                )
            }

            for (m in range) {
                if (result != null && m.id == result.id) {
                    // 结果带技能行时按原样进步骤（含技能标记）；否则其思考并入统一思考链
                    if (result.skillName.isNotBlank()) {
                        items += ExecItem.Message(result, MessagePart.REASONING_ONLY, exec.reasoningElapsedMs("msg-${result.id}"))
                    } else if (result.reasoning.isNotBlank()) {
                        mergeReasoning(result)
                    }
                    continue
                }
                if (m.role == "tool") {
                    val callId = m.toolCallId.ifBlank { "c${m.id}" }
                    val group = exec.groupOf(callId)
                    if (group != null && group.callIds.size >= 2) {
                        if (emittedGroups.add(group.groupId)) {
                            val states = group.callIds.mapNotNull { exec.tools[it] }
                            val failed = states.count { it.status == ToolCallStatus.ERROR || it.status == ToolCallStatus.REJECTED }
                            val running = states.any { it.status == ToolCallStatus.RUNNING || it.status == ToolCallStatus.QUEUED } ||
                                exec.turns[group.turnId]?.status == TurnStatus.RUNNING
                            items += ExecItem.GroupHeader(
                                groupId = group.groupId,
                                count = group.callIds.size,
                                failed = failed,
                                expanded = exec.isGroupExpanded(group.groupId),
                                running = running,
                            )
                        }
                        if (exec.isGroupExpanded(group.groupId)) items += ExecItem.Message(m)
                    } else {
                        items += ExecItem.Message(m)
                    }
                } else if (m.role == "assistant") {
                    if (m.content.isBlank() && m.reasoning.isBlank() && m.skillName.isBlank() && m.files.isEmpty()) continue
                    val reasoningOnly = m.content.isBlank() && m.files.isEmpty() && m.skillName.isBlank() && m.reasoning.isNotBlank()
                    if (reasoningOnly) mergeReasoning(m) else items += ExecItem.Message(m)
                } else {
                    items += ExecItem.Message(m)
                }
            }
            return items
        }

        // 轮已结束（非 RUNNING）时，即使某条消息遗留 pending 标记也必须是可显示的结果，
        // 否则折叠头收起后结果摘要会被漏掉（v0.3.15 修复「执行成功后未显示结果摘要」）
        fun resultCandidate(chunk: List<ChatMessage>): ChatMessage? =
            chunk.lastOrNull { c ->
                c.role == "assistant" && (c.content.isNotBlank() || c.files.isNotEmpty())
            }?.let { if (it.pending) it.copy(pending = false) else it }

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
                if (summary == null || turnId == null) {
                    // 旧会话 / 无运行时状态：退化为原顺序逐条渲染
                    out += buildProcess(chunk, null, HashSet())
                    i = j
                    continue
                }

                val running = summary.status == TurnStatus.RUNNING
                // 对齐 Aiqyll：运行中不提前定结果；结束后最后一条有可见正文的助手消息作为结果常显
                val result = if (running) null else resultCandidate(chunk)
                val emittedGroups = HashSet<String>()
                val process = buildProcess(chunk, result, emittedGroups)

                val showHeader = process.isNotEmpty() || running
                if (result != null && process.isEmpty() && !running) {
                    // 纯问答（无思考/无工具）：不留空的步骤头，直接显示完整结果
                    out += ExecItem.Message(result, MessagePart.FULL)
                } else {
                    if (showHeader) {
                        val expanded = exec.isTurnExpanded(turnId)
                        out += ExecItem.TurnHeader(turnId, summary, expanded)
                        if (expanded) out += process
                    }
                    if (result != null) {
                        // 结果摘要等最终答复始终在步骤之外常显
                        val resultMovedReasoning = result.reasoning.isNotBlank() || result.skillName.isNotBlank()
                        out += ExecItem.Message(
                            message = result,
                            part = if (resultMovedReasoning) MessagePart.CONTENT_ONLY else MessagePart.FULL,
                        )
                        if (!running && summary.status != TurnStatus.CANCELLED) {
                            val dur = summary.durationMs
                            if (dur > 0L) {
                                out += ExecItem.ResultFooter(
                                    messageId = result.id,
                                    durationMs = dur,
                                    content = result.content,
                                )
                            }
                        }
                    }
                }
                i = j
            } else {
                val nextUser = (i + 1 until messages.size).firstOrNull { messages[it].role == "user" } ?: messages.size
                // 会话开头不属于任何用户轮的散消息：原样常显
                for (k in i until nextUser) out += ExecItem.Message(messages[k])
                i = nextUser
            }
        }
        return out
    }
}
