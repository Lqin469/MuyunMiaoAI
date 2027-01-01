package com.muyun.miao.core.ai.exec

import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation

/**
 * v0.4.7：重启/闪退后从已落盘的消息时间线重建执行状态（轮次 / 工具分组 / 工具状态 / 统计）。
 *
 * 背景：ExecutionUiState 仅存内存，进程被杀或闪退重启后为空，ExecListBuilder 找不到 turn 状态
 * 就退化为「平铺逐条渲染」：工具调用不再归组收纳，思考链/工具/结果也不再按轮折叠。
 * 本对象在加载会话后调用一次，把历史消息投影回与运行时一致的结构（只补内存中缺失的 turn，
 * 不覆盖运行时已有状态），保证工具调用像思考链一样被完整收纳展示，且状态 / 调用内容 / 结果不丢。
 */
object ExecStateHydrator {

    fun hydrate(base: ExecutionUiState, conversations: List<Conversation>): ExecutionUiState {
        var turns = base.turns
        var turnOrder = base.turnOrder
        var groups = base.groups
        var tools = base.tools
        var toolTurns = base.toolTurns

        for (conv in conversations) {
            val messages = conv.messages
            var i = 0
            while (i < messages.size) {
                if (messages[i].role != "user") {
                    i++
                    continue
                }
                var j = i + 1
                while (j < messages.size && messages[j].role != "user") j++
                val chunk = messages.subList(i + 1, j)
                val assistants = chunk.filter { it.role == "assistant" }
                val toolMsgs = chunk.filter { it.role == "tool" }
                val firstAssistant = assistants.firstOrNull()
                if (firstAssistant != null) {
                    val turnId = "turn-${firstAssistant.id}"
                    if (!turns.containsKey(turnId)) {
                        val last = chunk.lastOrNull() ?: firstAssistant
                        val lastAssistant = assistants.lastOrNull()
                        val anyPending = chunk.any { it.pending }
                        val status = when {
                            anyPending -> TurnStatus.RUNNING
                            lastAssistant?.error == true -> TurnStatus.FAILED
                            else -> TurnStatus.DONE
                        }
                        val startedAt = chunk.firstOrNull()?.ts ?: firstAssistant.ts
                        val endedAt = if (status == TurnStatus.RUNNING) null else last.ts
                        val failedCalls = toolMsgs.count { it.error }
                        val changed = toolMsgs.mapNotNull { m ->
                            if (m.toolAddedChars == 0 && m.toolRemovedChars == 0) null else {
                                FileChangeStat(
                                    path = m.toolDetail.ifBlank { m.toolName }.ifBlank { "工具" },
                                    added = m.toolAddedChars,
                                    removed = m.toolRemovedChars,
                                )
                            }
                        }
                        val summary = TurnSummary(
                            turnId = turnId,
                            startedAt = startedAt,
                            endedAt = endedAt,
                            toolCallCount = toolMsgs.size,
                            failedCallCount = failedCalls,
                            changedFiles = changed,
                            status = status,
                        )
                        turns = turns + (turnId to summary)
                        turnOrder = if (turnId in turnOrder) turnOrder else turnOrder + turnId

                        val callIds = ArrayList<String>(toolMsgs.size)
                        for (m in toolMsgs) {
                            val callId = m.toolCallId.ifBlank { "c${m.id}" }
                            if (callId in tools) continue
                            val state = ToolRunState(
                                callId = callId,
                                toolName = m.toolName,
                                actionLabel = m.toolDetail.ifBlank { m.toolName }.take(80),
                                argsPreview = m.toolInput.ifBlank { m.toolDetail }.take(400),
                                status = when {
                                    m.pending -> ToolCallStatus.RUNNING
                                    m.error -> ToolCallStatus.ERROR
                                    else -> ToolCallStatus.OK
                                },
                                startedAt = m.ts,
                                endedAt = if (m.pending) null else m.ts,
                                outputPreview = (m.toolOutput.ifBlank { m.content }).take(2000),
                            )
                            tools = tools + (callId to state)
                            toolTurns = toolTurns + (callId to turnId)
                            if (callId !in callIds) callIds.add(callId)
                        }
                        if (callIds.size >= 2) {
                            val groupId = "$turnId:g0"
                            groups = groups + (groupId to ToolGroup(groupId, turnId, callIds))
                        }
                    }
                }
                i = j
            }
        }
        return base.copy(
            turns = turns,
            turnOrder = turnOrder,
            groups = groups,
            tools = tools,
            toolTurns = toolTurns,
        )
    }
}
