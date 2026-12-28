package com.muyun.miao.core.dev

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class HardGateConsentRegistryTest {
    @Test fun default_off_then_only_enabled_conversation_auto_allows() {
        val reg = HardGateConsentRegistry()
        assertFalse(reg.isApproved(1L))
        assertFalse(reg.shouldAutoAllow(hardGate = true, convId = 1L))

        assertTrue(reg.set(1L, true))
        assertTrue(reg.isApproved(1L))
        assertTrue(reg.shouldAutoAllow(hardGate = true, convId = 1L))
        // 其他会话不受影响
        assertFalse(reg.isApproved(2L))
        assertFalse(reg.shouldAutoAllow(hardGate = true, convId = 2L))
        assertEquals(setOf(1L), reg.snapshot())

        // 关闭后立即恢复拦截
        assertTrue(reg.set(1L, false))
        assertFalse(reg.isApproved(1L))
        assertFalse(reg.shouldAutoAllow(hardGate = true, convId = 1L))
        assertFalse(reg.set(1L, false))
    }

    @Test fun auto_allow_never_applies_to_non_hard_gate() {
        val reg = HardGateConsentRegistry()
        reg.set(5L, true)
        assertTrue(reg.shouldAutoAllow(hardGate = true, convId = 5L))
        assertFalse(reg.shouldAutoAllow(hardGate = false, convId = 5L))
        // 非硬闸门原有规则不受开关影响：RISK 模式 SAFE 免询问、CONFIRM 仍询问；NONE 模式 force 仍询问
        val args = JSONObject()
        assertFalse(ToolPolicy.needsApproval("read_file", args, ToolPolicy.AskMode.RISK, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("delete_file", args, ToolPolicy.AskMode.RISK, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("delete_file", args, ToolPolicy.AskMode.NONE, force = false, hardGate = true))
    }

    @Test fun invalid_conversation_rejected_and_session_end_clears() {
        val reg = HardGateConsentRegistry()
        assertFalse(reg.set(0L, true))
        assertFalse(reg.isApproved(0L))
        assertTrue(reg.set(7L, true))
        assertTrue(reg.set(8L, true))
        // 删除单个会话：只清该会话
        reg.clear(7L)
        assertFalse(reg.isApproved(7L))
        assertTrue(reg.isApproved(8L))
        // 清空全部会话（会话结束）
        reg.clearAll()
        assertTrue(reg.snapshot().isEmpty())
        assertFalse(reg.isApproved(8L))
    }

    @Test fun concurrent_enable_disable_keeps_snapshot_consistent() {
        val reg = HardGateConsentRegistry()
        val pool = Executors.newFixedThreadPool(4)
        val latch = CountDownLatch(4)
        for (t in 0 until 4) {
            pool.execute {
                try {
                    for (i in 0 until 200) {
                        val conv = 100L + (i % 5)
                        reg.set(conv, i % 2 == 0)
                        reg.shouldAutoAllow(true, conv)
                        reg.snapshot().size
                    }
                } finally {
                    latch.countDown()
                }
            }
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        pool.shutdownNow()
        // 最终状态取决于最后一次写入；快照与查询保持一致即可
        val snap = reg.snapshot()
        for (id in 100L..104L) assertEquals(id in snap, reg.isApproved(id))
    }
}
