package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.6.7 回归：轮次归属守卫 —— 旧轮次/迟到收口不得清理已被新轮次接管的会话状态。
 * 对应问题：前台发消息 0.1~0.2 秒即被旧轮次的收尾误标为「本轮执行已中断」。
 */
class TurnGuardTest {

    @Test fun newer_turn_makes_old_turn_stale_and_blocks_cleanup() {
        // 旧轮次 gen=1，会话已被 gen=2 接管 → 过期，不得清理 streaming/pending/AutoRun
        assertTrue(TurnGuard.isStale(currentGen = 2L, gen = 1L))
        assertFalse(TurnGuard.canCleanupConversationState(currentGen = 2L, gen = 1L))
    }

    @Test fun current_turn_and_unowned_conversation_can_cleanup() {
        // 仍是自己（current == gen）
        assertFalse(TurnGuard.isStale(2L, 2L))
        assertTrue(TurnGuard.canCleanupConversationState(2L, 2L))
        // 会话当前无主（已自行清理或尚未登记）→ 允许收口
        assertFalse(TurnGuard.isStale(null, 2L))
        assertTrue(TurnGuard.canCleanupConversationState(null, 2L))
        // 未指定代际（如 stopGeneration）→ 允许收口
        assertFalse(TurnGuard.isStale(2L, null))
        assertTrue(TurnGuard.canCleanupConversationState(2L, null))
    }

    @Test fun incoming_decision_queues_during_steer_abort_even_when_streaming_flag_already_cleared() {
        // 正常执行中：默认插话；用户要求排队 → 排队
        assertEquals(SteerDecision.STEER, TurnGuard.decideIncoming(streaming = true, hasActiveJob = true, aborting = false))
        assertEquals(SteerDecision.QUEUE, TurnGuard.decideIncoming(streaming = true, hasActiveJob = true, aborting = false, queueRequested = true))
        // v0.6.8 关键边界：插话等待旧任务 join 期间 streaming 可能已被清掉，但 abort 标记仍在 → 新消息必须排队，不能并发新开轮次
        assertEquals(SteerDecision.QUEUE, TurnGuard.decideIncoming(streaming = false, hasActiveJob = false, aborting = true))
        assertEquals(SteerDecision.QUEUE, TurnGuard.decideIncoming(streaming = true, hasActiveJob = false, aborting = true))
        // 幽灵 streaming（标记在执行但无活动任务且不在插话等待）→ 自愈后直接新开轮次
        assertEquals(SteerDecision.SEND_NEW, TurnGuard.decideIncoming(streaming = true, hasActiveJob = false, aborting = false))
        // 空闲会话 / 内部 steer 续发 → 直接新开轮次
        assertEquals(SteerDecision.SEND_NEW, TurnGuard.decideIncoming(streaming = false, hasActiveJob = false, aborting = false))
        assertEquals(SteerDecision.SEND_NEW, TurnGuard.decideIncoming(streaming = false, hasActiveJob = false, aborting = true, steerRequest = true))
    }

    @Test fun steer_continue_gate_abandons_when_mark_removed_by_stop_or_delete() {
        assertTrue("abort 标记仍属本会话才允许继续续发", TurnGuard.shouldContinueSteer(true))
        assertFalse("等待期间被停止/删除（标记已被移除）必须放弃续发", TurnGuard.shouldContinueSteer(false))
    }
}
