package com.muyun.miao.core.ai

/** v0.4.5：轮次生命周期阶段（单一状态与原子转换，替代分散布尔量）。 */
enum class TurnPhase {
    QUEUED, THINKING, STREAMING, TOOL_CALLING, WAITING_TOOL,
    COMPACTING, RETRYING, COMPLETED, FAILED, CANCELLED;

    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

/** v0.4.5：轮次状态机事件。 */
sealed interface TurnEvent {
    data object Start : TurnEvent
    data object Think : TurnEvent
    data object Stream : TurnEvent
    data object ToolCall : TurnEvent
    data object ToolResult : TurnEvent
    data object Compact : TurnEvent
    data object Retry : TurnEvent
    data object Complete : TurnEvent
    data object Fail : TurnEvent
    data object Cancel : TurnEvent
}

/**
 * v0.4.5：轮次状态机（纯逻辑、线程安全、可单测）。
 * - 所有阶段变更只经 [on] 原子完成；非法事件忽略（返回当前阶段）；
 * - 终态（COMPLETED / FAILED / CANCELLED）之后忽略迟到事件，防止过期回调覆盖结果；
 * - 新轮次使用新的状态机实例，不 reset 复用。
 */
class TurnPhaseMachine(initial: TurnPhase = TurnPhase.QUEUED) {
    @Volatile
    var phase: TurnPhase = initial
        private set

    @Synchronized
    fun on(event: TurnEvent): TurnPhase {
        if (phase.isTerminal) return phase
        val next = transition(phase, event) ?: return phase
        phase = next
        return phase
    }

    private fun transition(from: TurnPhase, event: TurnEvent): TurnPhase? = when (event) {
        TurnEvent.Start -> TurnPhase.THINKING
        TurnEvent.Think -> when (from) {
            TurnPhase.QUEUED, TurnPhase.THINKING, TurnPhase.STREAMING, TurnPhase.TOOL_CALLING,
            TurnPhase.WAITING_TOOL, TurnPhase.COMPACTING, TurnPhase.RETRYING -> TurnPhase.THINKING
            else -> null
        }
        TurnEvent.Stream -> when (from) {
            TurnPhase.QUEUED, TurnPhase.THINKING, TurnPhase.STREAMING, TurnPhase.TOOL_CALLING,
            TurnPhase.WAITING_TOOL, TurnPhase.COMPACTING, TurnPhase.RETRYING -> TurnPhase.STREAMING
            else -> null
        }
        TurnEvent.ToolCall -> when (from) {
            TurnPhase.QUEUED, TurnPhase.THINKING, TurnPhase.STREAMING, TurnPhase.TOOL_CALLING,
            TurnPhase.WAITING_TOOL, TurnPhase.COMPACTING, TurnPhase.RETRYING -> TurnPhase.TOOL_CALLING
            else -> null
        }
        TurnEvent.ToolResult -> when (from) {
            TurnPhase.TOOL_CALLING -> TurnPhase.WAITING_TOOL
            TurnPhase.WAITING_TOOL -> TurnPhase.WAITING_TOOL
            else -> null
        }
        TurnEvent.Compact -> when (from) {
            TurnPhase.QUEUED, TurnPhase.THINKING, TurnPhase.STREAMING, TurnPhase.TOOL_CALLING,
            TurnPhase.WAITING_TOOL, TurnPhase.COMPACTING, TurnPhase.RETRYING -> TurnPhase.COMPACTING
            else -> null
        }
        TurnEvent.Retry -> when (from) {
            TurnPhase.QUEUED, TurnPhase.THINKING, TurnPhase.STREAMING, TurnPhase.TOOL_CALLING,
            TurnPhase.WAITING_TOOL, TurnPhase.COMPACTING, TurnPhase.RETRYING -> TurnPhase.RETRYING
            else -> null
        }
        TurnEvent.Complete -> TurnPhase.COMPLETED
        TurnEvent.Fail -> TurnPhase.FAILED
        TurnEvent.Cancel -> TurnPhase.CANCELLED
    }
}
