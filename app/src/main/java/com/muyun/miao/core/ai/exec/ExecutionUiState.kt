package com.muyun.miao.core.ai.exec

/**
 * v0.3.00（13 执行展示优化）：UI 只读执行状态模型 + 纯函数 reducer。
 * - 历史轮默认收起，当前运行轮默认展开；
 * - 同轮连续 ≥2 个工具调用归为一个分组；
 * - TransientStatus/liveOutput 仅内存，不落库。
 */
enum class TurnStatus { RUNNING, DONE, FAILED, CANCELLED }
enum class ToolCallStatus { QUEUED, RUNNING, OK, ERROR, REJECTED, CANCELLED }

data class FileChangeStat(val path: String, val added: Int, val removed: Int)

data class TurnSummary(
    val turnId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val toolCallCount: Int = 0,
    val failedCallCount: Int = 0,
    val changedFiles: List<FileChangeStat> = emptyList(),
    val status: TurnStatus = TurnStatus.RUNNING,
) {
    val durationMs: Long get() = ((endedAt ?: startedAt) - startedAt).coerceAtLeast(0L)
}

data class ToolRunState(
    val callId: String,
    val toolName: String,
    val actionLabel: String = toolName,
    val argsPreview: String = "",
    val status: ToolCallStatus = ToolCallStatus.QUEUED,
    val startedAt: Long = 0L,
    val endedAt: Long? = null,
    val outputPreview: String = "",
    val liveOutput: String? = null,
    val diff: DiffSummary? = null,
)

/** v0.3.02（13/EX-06）：思考耗时计时（绝对时间戳，正文开始或轮结束停表；仅内存）。 */
data class ReasoningTimer(val messageId: String, val startedAt: Long, val endedAt: Long? = null) {
    val elapsedMs: Long get() = ((endedAt ?: startedAt) - startedAt).coerceAtLeast(0L)
}

sealed interface TransientStatus {
    data class Retrying(val attempt: Int, val max: Int, val reason: String) : TransientStatus
    data class KeySwitched(val from: String, val to: String) : TransientStatus
    data class Compaction(val phase: String) : TransientStatus
    data class SensitivePaused(val reason: String) : TransientStatus
}

data class ExpansionOverrides(
    val turns: Map<String, Boolean> = emptyMap(),
    val groups: Map<String, Boolean> = emptyMap(),
    val tools: Map<String, Boolean> = emptyMap(),
    val reasoning: Map<String, Boolean> = emptyMap(),
    /** v0.4.9：大工具组（> GROUP_PREVIEW_LIMIT 条）是否展开全部（false=仅看最近若干条）。 */
    val groupAll: Map<String, Boolean> = emptyMap(),
)

data class ToolGroup(
    val groupId: String,
    val turnId: String,
    val callIds: List<String>,
)

data class ExecutionUiState(
    val turns: Map<String, TurnSummary> = emptyMap(),
    val turnOrder: List<String> = emptyList(),
    val groups: Map<String, ToolGroup> = emptyMap(),
    val tools: Map<String, ToolRunState> = emptyMap(),
    /** callId → turnId（内部索引；不参与 UI 展示）。 */
    val toolTurns: Map<String, String> = emptyMap(),
    /** messageId（"msg-<id>"）→ 思考计时（不落库）。 */
    val reasonings: Map<String, ReasoningTimer> = emptyMap(),
    val transients: List<TransientStatus> = emptyList(),
    val overrides: ExpansionOverrides = ExpansionOverrides(),
) {
    /**
     * 整轮是否展开：
     * - 用户覆盖优先；
     * - v0.6.0：出现报错（本轮失败或已有失败工具）时默认折叠思考/工具过程，失败卡片仍常显标红，避免占用过多空间；
     * - 其余运行轮默认展开，历史轮默认收起。
     */
    fun isTurnExpanded(turnId: String): Boolean {
        overrides.turns[turnId]?.let { return it }
        val turn = turns[turnId] ?: return false
        return turn.status == TurnStatus.RUNNING && turn.failedCallCount == 0
    }

    /** 是否存在仍处于「运行中」的轮次（用于 UI 状态同步校验）。 */
    fun hasRunningTurn(): Boolean = turns.values.any { it.status == TurnStatus.RUNNING }

    fun isGroupExpanded(groupId: String): Boolean = overrides.groups[groupId] ?: false

    /** v0.4.9：大工具组是否展开全部调用（默认仅预览最近若干条，避免密密麻麻）。 */
    fun isGroupAllExpanded(groupId: String): Boolean = overrides.groupAll[groupId] ?: false

    fun isToolExpanded(callId: String): Boolean = overrides.tools[callId] ?: false

    fun isReasoningExpanded(messageId: String): Boolean = overrides.reasoning[messageId] ?: false

    fun reasoningElapsedMs(messageId: String): Long? = reasonings[messageId]?.elapsedMs

    fun groupOf(callId: String): ToolGroup? = groups.values.firstOrNull { callId in it.callIds }
}

sealed interface ExecutionEvent {
    data class TurnStarted(val turnId: String, val at: Long) : ExecutionEvent
    data class TurnFinished(val turnId: String, val at: Long, val failed: Boolean = false, val cancelled: Boolean = false) : ExecutionEvent
    data class ToolStarted(val turnId: String, val callId: String, val toolName: String, val label: String = toolName, val argsPreview: String = "", val at: Long = 0L) : ExecutionEvent
    data class ToolProgress(val callId: String, val liveOutput: String) : ExecutionEvent
    data class ToolFinished(val callId: String, val ok: Boolean, val output: String, val at: Long = 0L, val diff: DiffSummary? = null, val changedFile: FileChangeStat? = null) : ExecutionEvent
    data class ToolRejected(val callId: String, val at: Long = 0L) : ExecutionEvent
    data class ReasoningStarted(val messageId: String, val at: Long) : ExecutionEvent
    data class ReasoningStopped(val messageId: String, val at: Long) : ExecutionEvent
    data class TransientAdded(val status: TransientStatus) : ExecutionEvent
    /** v0.4.6：模型已开始输出 / 进入工具执行 → 收起「已压缩早期历史」提示，压缩提示不与操作同屏。 */
    data object CompactionCleared : ExecutionEvent
    data object TransientsCleared : ExecutionEvent
    data class ToggleTurn(val turnId: String) : ExecutionEvent
    data class ToggleGroup(val groupId: String) : ExecutionEvent
    /** v0.4.9：大工具组「显示全部 / 仅看最近」切换。 */
    data class ToggleGroupAll(val groupId: String) : ExecutionEvent
    data class ToggleTool(val callId: String) : ExecutionEvent
    data class ToggleReasoning(val messageId: String) : ExecutionEvent
}

object ExecutionUiReducer {
    private const val LIVE_LIMIT = 64 * 1024

    fun reduce(state: ExecutionUiState, event: ExecutionEvent): ExecutionUiState {
        return when (event) {
        is ExecutionEvent.TurnStarted -> {
            val summary = TurnSummary(turnId = event.turnId, startedAt = event.at)
            state.copy(
                turns = state.turns + (event.turnId to summary),
                turnOrder = (state.turnOrder + event.turnId).distinct(),
            )
        }
        is ExecutionEvent.TurnFinished -> {
            val cur = state.turns[event.turnId] ?: return state
            // v0.6.0：幂等收口 —— 终态轮次忽略迟到/重复的结束事件，避免把已取消/失败状态覆盖
            if (cur.status != TurnStatus.RUNNING) return state
            val status = when {
                event.cancelled -> TurnStatus.CANCELLED
                event.failed -> TurnStatus.FAILED
                else -> TurnStatus.DONE
            }
            // v0.6.0：轮结束时兜底收口本轮遗留的工具/思考计时，避免中断后 UI 仍显示「运行中」
            val turnCallIds = state.toolTurns.filterValues { it == event.turnId }.keys
            val stoppedTools = if (turnCallIds.isEmpty()) state.tools else state.tools.mapValues { (id, t) ->
                if (id in turnCallIds && (t.status == ToolCallStatus.RUNNING || t.status == ToolCallStatus.QUEUED)) {
                    t.copy(
                        status = when {
                            event.cancelled -> ToolCallStatus.CANCELLED
                            event.failed -> ToolCallStatus.ERROR
                            else -> ToolCallStatus.CANCELLED
                        },
                        endedAt = event.at,
                        liveOutput = null,
                    )
                } else t
            }
            val stoppedReasonings = if (state.reasonings.values.none { it.endedAt == null }) state.reasonings else {
                state.reasonings.mapValues { (_, r) ->
                    if (r.endedAt == null) r.copy(endedAt = maxOf(event.at, r.startedAt)) else r
                }
            }
            // 轮结束：瞬时状态行自动消失（不落库）
            state.copy(
                turns = state.turns + (event.turnId to cur.copy(endedAt = event.at, status = status)),
                tools = stoppedTools,
                reasonings = stoppedReasonings,
                transients = emptyList(),
            )
        }
        is ExecutionEvent.ToolStarted -> {
            val run = ToolRunState(
                callId = event.callId, toolName = event.toolName, actionLabel = event.label,
                argsPreview = event.argsPreview, status = ToolCallStatus.RUNNING, startedAt = event.at,
            )
            var next = state.copy(
                tools = state.tools + (event.callId to run),
                toolTurns = state.toolTurns + (event.callId to event.turnId),
                // v0.4.6：压缩提示不与工具执行同时显示（压缩发生在发起请求前，工具开始即收起提示）
                transients = state.transients.filterNot { it is TransientStatus.Compaction },
            )
            val turn = next.turns[event.turnId]
            if (turn != null) {
                next = next.copy(
                    turns = next.turns + (event.turnId to turn.copy(toolCallCount = turn.toolCallCount + 1)),
                )
            }
            next = regroupTurn(next, event.turnId)
            next
        }
        is ExecutionEvent.ToolProgress -> {
            val cur = state.tools[event.callId] ?: return state
            val live = (cur.liveOutput.orEmpty() + event.liveOutput).takeLast(LIVE_LIMIT)
            state.copy(tools = state.tools + (event.callId to cur.copy(liveOutput = live)))
        }
        is ExecutionEvent.ToolFinished -> {
            val cur = state.tools[event.callId] ?: return state
            val status = if (event.ok) ToolCallStatus.OK else ToolCallStatus.ERROR
            var next = state.copy(
                tools = state.tools + (event.callId to cur.copy(
                    status = status, endedAt = event.at, outputPreview = event.output.take(2000),
                    diff = event.diff ?: cur.diff, liveOutput = null,
                )),
            )
            next.findTurnOf(event.callId)?.let { turnId ->
                val turn = next.turns[turnId] ?: return@let
                if (!event.ok) next = next.copy(turns = next.turns + (turnId to turn.copy(failedCallCount = turn.failedCallCount + 1)))
                if (event.changedFile != null) {
                    val t2 = next.turns[turnId] ?: return@let
                    val files = t2.changedFiles.filterNot { it.path == event.changedFile.path } + event.changedFile
                    next = next.copy(turns = next.turns + (turnId to t2.copy(changedFiles = files)))
                }
            }
            next
        }
        is ExecutionEvent.ToolRejected -> {
            val cur = state.tools[event.callId] ?: return state
            state.copy(tools = state.tools + (event.callId to cur.copy(status = ToolCallStatus.REJECTED, endedAt = event.at, liveOutput = null)))
        }
        is ExecutionEvent.ReasoningStarted -> if (state.reasonings.containsKey(event.messageId)) state else state.copy(
            reasonings = state.reasonings + (event.messageId to ReasoningTimer(event.messageId, event.at)),
        )
        is ExecutionEvent.ReasoningStopped -> {
            val cur = state.reasonings[event.messageId]
            if (cur == null || cur.endedAt != null) state
            else state.copy(
                reasonings = state.reasonings + (event.messageId to cur.copy(endedAt = maxOf(event.at, cur.startedAt))),
            )
        }
        // v0.4.2：同一类瞬时状态去重（重试/压缩/切 Key/敏感暂停各自只保留最新一条），避免重复刷屏
        is ExecutionEvent.TransientAdded -> {
            val cur = event.status
            val kept = when (cur) {
                is TransientStatus.Retrying -> state.transients.filterNot { it is TransientStatus.Retrying }
                is TransientStatus.Compaction -> state.transients.filterNot { it is TransientStatus.Compaction }
                is TransientStatus.KeySwitched -> state.transients.filterNot { it is TransientStatus.KeySwitched }
                is TransientStatus.SensitivePaused -> state.transients.filterNot { it is TransientStatus.SensitivePaused }
            }
            state.copy(transients = (kept + cur).takeLast(8))
        }
        ExecutionEvent.CompactionCleared ->
            if (state.transients.none { it is TransientStatus.Compaction }) state
            else state.copy(transients = state.transients.filterNot { it is TransientStatus.Compaction })
        ExecutionEvent.TransientsCleared -> state.copy(transients = emptyList())
        is ExecutionEvent.ToggleTurn -> state.copy(
            overrides = state.overrides.copy(
                turns = state.overrides.turns + (event.turnId to !state.isTurnExpanded(event.turnId)),
            ),
        )
        is ExecutionEvent.ToggleGroup -> state.copy(
            overrides = state.overrides.copy(
                groups = state.overrides.groups + (event.groupId to !state.isGroupExpanded(event.groupId)),
            ),
        )
        is ExecutionEvent.ToggleGroupAll -> state.copy(
            overrides = state.overrides.copy(
                groupAll = state.overrides.groupAll + (event.groupId to !state.isGroupAllExpanded(event.groupId)),
            ),
        )
        is ExecutionEvent.ToggleTool -> state.copy(
            overrides = state.overrides.copy(
                tools = state.overrides.tools + (event.callId to !state.isToolExpanded(event.callId)),
            ),
        )
        is ExecutionEvent.ToggleReasoning -> state.copy(
            overrides = state.overrides.copy(
                reasoning = state.overrides.reasoning + (event.messageId to !state.isReasoningExpanded(event.messageId)),
            ),
        )
        }
    }

    /** 同轮连续 ≥2 个工具归组；单条不分组。 */
    private fun regroupTurn(state: ExecutionUiState, turnId: String): ExecutionUiState {
        val callIds = state.tools.values.filter { state.findTurnOf(it.callId) == turnId }.map { it.callId }
        val oldGroups = state.groups.filterValues { it.turnId == turnId }
        val newGroups = HashMap(oldGroups)
        newGroups.clear()
        // 单轮内全部工具作为连续批次处理：>=2 归一组，1 个不分组
        if (callIds.size >= 2) {
            newGroups["$turnId:g0"] = ToolGroup("$turnId:g0", turnId, callIds)
        }
        return state.copy(groups = state.groups - oldGroups.keys + newGroups)
    }

    private fun ExecutionUiState.findTurnOf(callId: String): String? = toolTurns[callId]

    /**
     * v0.6.0：UI 状态同步兜底 —— 对不在活跃集合中的 RUNNING 轮次补发结束事件（默认标记取消/已中断）。
     * 用于「后端结束事件丢失/延迟」「进程恢复后遗留运行态」等场景，保证界面不会永远显示运行中。
     */
    fun reconcileStaleTurns(
        state: ExecutionUiState,
        activeTurnIds: Set<String>,
        now: Long,
        cancelled: Boolean = true,
    ): ExecutionUiState {
        var next = state
        state.turns.forEach { (turnId, turn) ->
            if (turn.status == TurnStatus.RUNNING && turnId !in activeTurnIds) {
                next = reduce(next, ExecutionEvent.TurnFinished(turnId, now, failed = !cancelled, cancelled = cancelled))
            }
        }
        return next
    }
}
