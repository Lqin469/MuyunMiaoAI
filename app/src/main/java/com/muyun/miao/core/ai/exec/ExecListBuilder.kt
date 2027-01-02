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
 *
 * v0.4.9（用户反馈）：
 * - 思考链不再把整轮全部思考并成一条巨块：每条最多合并 [REASONING_CHAIN_MAX_SEGMENTS] 段，超出即另起一条；
 * - 中间助手输出的「重要正文段」（≥ [HIGHLIGHT_MIN_CHARS] 字）不再吞进折叠步骤里，而是作为正文段始终可见；
 * - 大工具组（> [GROUP_PREVIEW_LIMIT] 次调用）展开时默认只预览最近若干条，底部给「显示全部 / 仅看最近 / 收起」操作条。
 */
enum class MessagePart {
    /** 完整渲染（思考 + 技能行 + 正文 + 交付文件）。 */
    FULL,
    /** 只渲染思考链 / 技能使用行（结果消息的思考归入执行步骤）。 */
    REASONING_ONLY,
    /** 只渲染正文 / 交付文件 / 报错操作（轮结果摘要，始终常显在步骤之外）。 */
    CONTENT_ONLY,
    /**
     * v0.5.0：轮中间的「重要正文段」——始终可见，但**不是最终结果**：
     * 只显示正文，不显示时间、语音播报与交付文件（语音/时间只在会话最终输出后出现）。
     */
    INTERMEDIATE,
    /**
     * v0.5.5：报错消息（助手报错/失败提示）——不归纳进思考过程，始终可见并标红；
     * 显示正文与报错操作，不显示时间与语音播报。
     */
    ERROR_VISIBLE,
}

sealed interface ExecItem {
    val key: String

    /**
     * @param reasoningElapsedMs v0.4.8：合并后的整条思考链总耗时（同轮多段思考/跨工具思考相加）。
     */
    data class Message(
        val message: ChatMessage,
        val part: MessagePart = MessagePart.FULL,
        val reasoningElapsedMs: Long? = null,
        /** v0.5.5：思考链仍在流式生成时的起始时间戳（界面据此做 0.1 秒平滑计时，修复时间不动）。 */
        val reasoningStartedAtMs: Long? = null,
    ) : ExecItem {
        override val key: String get() = when (part) {
            MessagePart.REASONING_ONLY -> "m:${message.id}#r"
            MessagePart.INTERMEDIATE -> "m:${message.id}#i"
            MessagePart.ERROR_VISIBLE -> "m:${message.id}#e"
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

    /** v0.4.9：展开的工具组底部操作条（显示全部/仅看最近 + 收起列表），避免大列表密密麻麻且难收回。 */
    data class GroupFooter(
        val groupId: String,
        val total: Int,
        val shown: Int,
        val hidden: Int,
        val allExpanded: Boolean,
    ) : ExecItem {
        override val key: String get() = "gf:$groupId"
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
    /** v0.4.9：单条思考链最多合并的思考段数（超出另起一条，避免一条巨块包揽整轮）。 */
    const val REASONING_CHAIN_MAX_SEGMENTS = 4
    /** v0.4.9：中间助手正文达到该字数视为「重要正文段」，始终可见。 */
    const val HIGHLIGHT_MIN_CHARS = 12
    /** v0.4.9：展开大工具组时默认只预览最近 N 条调用；v0.5.1：12 → 6，减少展开后密密麻麻。 */
    const val GROUP_PREVIEW_LIMIT = 6

    fun build(messages: List<ChatMessage>, exec: ExecutionUiState): List<ExecItem> {
        val out = ArrayList<ExecItem>(messages.size + 4)

        /**
         * 一轮内的过程项（保持原序）：工具按分组折叠，空占位助手跳过；结果消息本体跳过，必要时抽思考项。
         * @param promotedIds 重要正文段消息 id（不进入折叠过程，由外层常显）
         */
        fun buildProcess(
            range: List<ChatMessage>,
            result: ChatMessage?,
            promotedIds: Set<Long>,
            emittedGroups: MutableSet<String>,
        ): List<ExecItem> {
            val items = ArrayList<ExecItem>(range.size)
            var reasoningIdx = -1
            var reasoningCount = 0

            fun closeChain() {
                reasoningIdx = -1
                reasoningCount = 0
            }

            // v0.4.6：同一轮内被工具调用隔开的纯思考消息、以及结果消息的思考，并入思考链条目。
            // v0.4.8：合并时同步累加各段思考计时，展示整轮真实思考总耗时（不再只显示第一段的 0.x 秒）。
            // v0.4.9：每条思考链最多合并 REASONING_CHAIN_MAX_SEGMENTS 段，超出另起一条，便于分段阅读。
            fun mergeReasoning(source: ChatMessage) {
                val text = source.reasoning
                if (text.isBlank()) return
                val pieceMs = exec.reasoningElapsedMs("msg-${source.id}")
                // v0.5.5：记录仍在流式生成的思考起始时间（pending 消息的计时器 startedAt，缺省用消息时间戳）
                val liveStart = if (source.pending) (exec.reasonings["msg-${source.id}"]?.startedAt ?: source.ts) else null
                val prev = items.getOrNull(reasoningIdx) as? ExecItem.Message
                if (prev != null && prev.part != MessagePart.CONTENT_ONLY && reasoningCount < REASONING_CHAIN_MAX_SEGMENTS) {
                    val total = when {
                        prev.reasoningElapsedMs == null -> pieceMs
                        pieceMs == null -> prev.reasoningElapsedMs
                        else -> prev.reasoningElapsedMs + pieceMs
                    }
                    items[reasoningIdx] = prev.copy(
                        message = prev.message.copy(
                            reasoning = listOf(prev.message.reasoning, text).filter { it.isNotBlank() }.joinToString("\n\n"),
                            pending = prev.message.pending || source.pending,
                        ),
                        reasoningElapsedMs = total,
                        reasoningStartedAtMs = liveStart ?: prev.reasoningStartedAtMs.takeIf { prev.message.pending },
                    )
                    reasoningCount++
                    return
                }
                reasoningIdx = items.size
                reasoningCount = 1
                items += ExecItem.Message(
                    source.copy(content = "", files = emptyList(), skillName = ""),
                    MessagePart.REASONING_ONLY,
                    pieceMs,
                    liveStart,
                )
            }

            // v0.4.9：展开工具组的可见范围（null = 全部可见）
            val visibleToolIds = HashMap<String, Set<String>?>()
            val expandedGroups = LinkedHashSet<String>()

            for (m in range) {
                if (result != null && m.id == result.id) {
                    // 结果带技能行时按原样进步骤（含技能标记）；否则其思考并入当前思考链
                    if (result.skillName.isNotBlank()) {
                        items += ExecItem.Message(result, MessagePart.REASONING_ONLY, exec.reasoningElapsedMs("msg-${result.id}"))
                    } else if (result.reasoning.isNotBlank()) {
                        mergeReasoning(result)
                    }
                    continue
                }
                if (m.id in promotedIds) {
                    // v0.5.3（思考刷屏修复）：中间正文段常带各自 reasoning，旧实现直接跳过导致每条正文都各自
                    // 渲染一行「思考 X 秒」。现在把其思考并入统一的思考链（步骤内），正文段本身不再带思考。
                    mergeReasoning(m)
                    continue
                }
                if (m.role == "tool") {
                    val callId = m.toolCallId.ifBlank { "c${m.id}" }
                    // v0.5.5：失败工具始终直接可见（不进分组、不随整轮折叠隐藏），并标红展示报错摘要
                    if (m.error) {
                        items += ExecItem.Message(m)
                        continue
                    }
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
                            if (exec.isGroupExpanded(group.groupId)) {
                                expandedGroups.add(group.groupId)
                                val all = exec.isGroupAllExpanded(group.groupId)
                                val total = group.callIds.size
                                // v0.4.9：大组默认只预览最近 N 条，避免密密麻麻铺满屏
                                visibleToolIds[group.groupId] =
                                    if (all || total <= GROUP_PREVIEW_LIMIT) null
                                    else group.callIds.takeLast(GROUP_PREVIEW_LIMIT).toSet()
                            }
                        }
                        if (exec.isGroupExpanded(group.groupId)) {
                            val visible = visibleToolIds[group.groupId]
                            if (visible == null || callId in visible) items += ExecItem.Message(m)
                        }
                    } else {
                        items += ExecItem.Message(m)
                    }
                } else if (m.role == "assistant") {
                    if (m.content.isBlank() && m.reasoning.isBlank() && m.skillName.isBlank() && m.files.isEmpty()) continue
                    // v0.5.5：报错助手消息不归纳进思考过程 —— 思考仍在链路里，报错正文单独以 ERROR_VISIBLE 常显（标红）
                    if (m.error && m.content.isNotBlank()) {
                        if (m.reasoning.isNotBlank()) mergeReasoning(m)
                        items += ExecItem.Message(
                            if (m.reasoning.isNotBlank()) m.copy(reasoning = "") else m,
                            MessagePart.ERROR_VISIBLE,
                        )
                        closeChain()
                        continue
                    }
                    val reasoningOnly = m.content.isBlank() && m.files.isEmpty() && m.skillName.isBlank() && m.reasoning.isNotBlank()
                    if (reasoningOnly) {
                        mergeReasoning(m)
                    } else {
                        // v0.5.3：带正文且带思考的助手消息，思考抽入思考链，正文项去掉 reasoning 避免再渲染一条思考行
                        if (m.reasoning.isNotBlank()) mergeReasoning(m)
                        items += ExecItem.Message(if (m.reasoning.isNotBlank()) m.copy(reasoning = "") else m)
                        // 正文段后不再把后续思考并回上一段（保持阅读顺序）
                        closeChain()
                    }
                } else {
                    items += ExecItem.Message(m)
                }
            }
            // v0.4.9：展开工具组末尾追加操作条（显示全部/仅看最近 + 收起）
            for (gid in expandedGroups) {
                val group = exec.groups[gid] ?: continue
                val total = group.callIds.size
                val visible = visibleToolIds[gid]
                val shown = visible?.size ?: total
                items += ExecItem.GroupFooter(
                    groupId = gid,
                    total = total,
                    shown = shown,
                    hidden = (total - shown).coerceAtLeast(0),
                    allExpanded = exec.isGroupAllExpanded(gid),
                )
            }
            return items
        }

        // 轮已结束（非 RUNNING）时，即使某条消息遗留 pending 标记也必须是可显示的结果，
        // 否则折叠头收起后结果摘要会被漏掉（v0.3.15 修复「执行成功后未显示结果摘要」）
        fun resultCandidate(chunk: List<ChatMessage>): ChatMessage? =
            chunk.lastOrNull { c ->
                c.role == "assistant" && (c.content.isNotBlank() || c.files.isNotEmpty())
            }?.let { if (it.pending) it.copy(pending = false) else it }

        /** v0.4.9：中间助手输出的重要正文段（长度 ≥ 阈值且非错误）→ 作为常显正文段。 */
        fun highlightIds(chunk: List<ChatMessage>, result: ChatMessage?): Set<Long> =
            chunk.asSequence()
                .filter { it.role == "assistant" && it.id != result?.id && !it.error && it.skillName.isBlank() }
                .filter { it.content.trim().length >= HIGHLIGHT_MIN_CHARS }
                .map { it.id }
                .toSet()

        /** v0.5.5：整轮折叠时仍必须可见的条目（失败工具、报错助手消息），按原始顺序。 */
        fun buildAlwaysVisible(chunk: List<ChatMessage>, resultId: Long?): List<ExecItem> {
            val res = ArrayList<ExecItem>()
            for (c in chunk) {
                if (c.role == "tool") {
                    if (c.error) res += ExecItem.Message(c)
                } else if (c.role == "assistant" && c.error && c.content.isNotBlank() && c.id != resultId) {
                    res += ExecItem.Message(
                        if (c.reasoning.isNotBlank()) c.copy(reasoning = "") else c,
                        MessagePart.ERROR_VISIBLE,
                    )
                }
            }
            return res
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
                if (summary == null || turnId == null) {
                    // 旧会话 / 无运行时状态：退化为原顺序逐条渲染
                    out += buildProcess(chunk, null, emptySet(), HashSet())
                    i = j
                    continue
                }

                val running = summary.status == TurnStatus.RUNNING
                // 对齐 Aiqyll：运行中不提前定结果；结束后最后一条有可见正文的助手消息作为结果常显
                val result = if (running) null else resultCandidate(chunk)
                val promoted = highlightIds(chunk, result)
                val emittedGroups = HashSet<String>()
                val process = buildProcess(chunk, result, promoted, emittedGroups)

                val showHeader = process.isNotEmpty() || running || promoted.isNotEmpty()
                if (result != null && process.isEmpty() && promoted.isEmpty() && !running) {
                    // 纯问答（无思考/无工具）：不留空的步骤头，直接显示完整结果
                    out += ExecItem.Message(result, MessagePart.FULL)
                } else {
                    if (showHeader) {
                        val expanded = exec.isTurnExpanded(turnId)
                        out += ExecItem.TurnHeader(turnId, summary, expanded)
                        // v0.5.5：折叠时失败工具/报错消息仍然显示（标红），不再被藏进思考过程找不到
                        if (expanded) out += process else out += buildAlwaysVisible(chunk, result?.id)
                    }
                    // v0.4.9：重要正文段始终可见（不随步骤折叠隐藏）
                    // v0.5.0：用 INTERMEDIATE 标记为中间正文段——不显示时间/语音播报（仅最终输出才有）
                    for (c in chunk) {
                        // v0.5.3：思考已在步骤内并入思考链，正文段只渲染正文（避免每条中间正文都多一行「思考 X 秒」）
                        if (c.id in promoted) {
                            out += ExecItem.Message(
                                if (c.reasoning.isNotBlank()) c.copy(reasoning = "") else c,
                                MessagePart.INTERMEDIATE,
                            )
                        }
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
