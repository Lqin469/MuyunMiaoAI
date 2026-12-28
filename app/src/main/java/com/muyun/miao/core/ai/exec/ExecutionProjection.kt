package com.muyun.miao.core.ai.exec

/**
 * v0.3.04（13 §3.6 / EX-09）：从 `ExecutionUiState` 统一派生实时投影（悬浮窗阶段 / 灵动岛 / 通知摘要的单一事实源）。
 * 纯逻辑、无 Android 依赖；不再由 ViewModel 各处零散字符串拼状态。
 */
enum class LivePhase { THINKING, WORKING, DONE, FAILED, CANCELLED }

data class LiveProjection(
    val turnId: String,
    val status: TurnStatus,
    val running: Boolean,
    val startedAt: Long,
    val elapsedMs: Long,
    /** 已完成工具数（OK/ERROR/REJECTED/CANCELLED）。 */
    val doneSteps: Int,
    /** 已发起工具调用数（含运行中）。 */
    val startedSteps: Int,
    /** 预计总步数（基准下限 + 当前进度）。 */
    val totalSteps: Int,
    val failedSteps: Int,
    val changedFiles: Int,
    val phase: LivePhase,
    val activeTool: String?,
    val activeDetail: String?,
    val statusText: String,
    /** MiaoLiveActivity.Content.kind：running / done / failed / cancelled。 */
    val kind: String,
)

object ExecutionProjection {
    const val BASE_STEPS = 8

    fun project(exec: ExecutionUiState, now: Long = System.currentTimeMillis()): LiveProjection? {
        val runningId = exec.turnOrder.lastOrNull { exec.turns[it]?.status == TurnStatus.RUNNING }
        val turnId = runningId ?: exec.turnOrder.lastOrNull() ?: return null
        val turn = exec.turns[turnId] ?: return null
        val running = turn.status == TurnStatus.RUNNING
        val tools = exec.tools.values.filter { exec.toolTurns[it.callId] == turnId }
        val active = tools.lastOrNull { it.status == ToolCallStatus.RUNNING || it.status == ToolCallStatus.QUEUED }
        val done = tools.count {
            it.status == ToolCallStatus.OK || it.status == ToolCallStatus.ERROR ||
                it.status == ToolCallStatus.REJECTED || it.status == ToolCallStatus.CANCELLED
        }
        val total = maxOf(BASE_STEPS, turn.toolCallCount + if (running) 1 else 0)
        val elapsed = if (running) (now - turn.startedAt).coerceAtLeast(0L) else turn.durationMs
        val phase = when {
            !running -> when (turn.status) {
                TurnStatus.DONE -> LivePhase.DONE
                TurnStatus.FAILED -> LivePhase.FAILED
                else -> LivePhase.CANCELLED
            }
            active != null -> LivePhase.WORKING
            else -> LivePhase.THINKING
        }
        val statusText = when (phase) {
            LivePhase.WORKING -> "正在执行工具"
            LivePhase.THINKING -> if (turn.toolCallCount > 0) "正在整理结果" else "正在分析需求并规划步骤"
            LivePhase.DONE -> "已完成"
            LivePhase.FAILED -> "执行失败"
            LivePhase.CANCELLED -> "已取消"
        }
        val kind = when (phase) {
            LivePhase.WORKING, LivePhase.THINKING -> "running"
            LivePhase.DONE -> "done"
            LivePhase.FAILED -> "failed"
            LivePhase.CANCELLED -> "cancelled"
        }
        return LiveProjection(
            turnId = turnId,
            status = turn.status,
            running = running,
            startedAt = turn.startedAt,
            elapsedMs = elapsed,
            doneSteps = done,
            startedSteps = turn.toolCallCount,
            totalSteps = total,
            failedSteps = turn.failedCallCount,
            changedFiles = turn.changedFiles.size,
            phase = phase,
            activeTool = active?.actionLabel?.ifBlank { active.toolName } ?: active?.toolName,
            activeDetail = active?.argsPreview,
            statusText = statusText,
            kind = kind,
        )
    }
}
