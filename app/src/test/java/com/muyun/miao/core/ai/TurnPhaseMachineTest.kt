package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.5：轮次状态机正常流、工具流、重试/压缩、终态忽略迟到事件。 */
class TurnPhaseMachineTest {
    @Test fun normalStreamFlowReachesCompleted() {
        val m = TurnPhaseMachine()
        assertEquals(TurnPhase.QUEUED, m.phase)
        assertEquals(TurnPhase.THINKING, m.on(TurnEvent.Start))
        assertEquals(TurnPhase.STREAMING, m.on(TurnEvent.Stream))
        assertEquals(TurnPhase.COMPLETED, m.on(TurnEvent.Complete))
        assertEquals(TurnPhase.COMPLETED, m.phase)
    }

    @Test fun toolCallWaitsThenThinkAndComplete() {
        val m = TurnPhaseMachine()
        m.on(TurnEvent.Start)
        assertEquals(TurnPhase.TOOL_CALLING, m.on(TurnEvent.ToolCall))
        assertEquals(TurnPhase.WAITING_TOOL, m.on(TurnEvent.ToolResult))
        assertEquals(TurnPhase.THINKING, m.on(TurnEvent.Think))
        assertEquals(TurnPhase.STREAMING, m.on(TurnEvent.Stream))
        assertEquals(TurnPhase.COMPLETED, m.on(TurnEvent.Complete))
    }

    @Test fun retryAndCompactionCanResumeStreaming() {
        val m = TurnPhaseMachine()
        m.on(TurnEvent.Start)
        m.on(TurnEvent.Stream)
        assertEquals(TurnPhase.RETRYING, m.on(TurnEvent.Retry))
        assertEquals(TurnPhase.RETRYING, m.on(TurnEvent.Retry))
        assertEquals(TurnPhase.COMPACTING, m.on(TurnEvent.Compact))
        assertEquals(TurnPhase.STREAMING, m.on(TurnEvent.Stream))
        assertEquals(TurnPhase.FAILED, m.on(TurnEvent.Fail))
    }

    @Test fun terminalStatesIgnoreLateEvents() {
        val done = TurnPhaseMachine()
        done.on(TurnEvent.Start)
        done.on(TurnEvent.Complete)
        assertEquals(TurnPhase.COMPLETED, done.on(TurnEvent.Stream))
        assertEquals(TurnPhase.COMPLETED, done.on(TurnEvent.Fail))
        assertEquals(TurnPhase.COMPLETED, done.on(TurnEvent.Retry))

        val cancelled = TurnPhaseMachine()
        cancelled.on(TurnEvent.Start)
        assertEquals(TurnPhase.CANCELLED, cancelled.on(TurnEvent.Cancel))
        assertEquals(TurnPhase.CANCELLED, cancelled.on(TurnEvent.Complete))
    }
}
