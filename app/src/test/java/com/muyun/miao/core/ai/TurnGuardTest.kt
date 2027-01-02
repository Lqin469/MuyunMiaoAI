package com.muyun.miao.core.ai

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
}
