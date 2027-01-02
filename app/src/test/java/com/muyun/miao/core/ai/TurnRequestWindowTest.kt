package com.muyun.miao.core.ai

import com.muyun.miao.core.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.6（Bug B7）：主循环请求消息窗口增量构建（历史快照 + 本轮尾部过滤）。 */
class TurnRequestWindowTest {

    private fun m(id: Long, role: String, content: String = "") = ChatMessage(id = id, role = role, content = content)

    @Test fun builds_history_plus_filtered_tail_same_as_full_filter() {
        // 模拟大会话：5000 条历史 + 本轮尾部（占位助手、工具、跳过消息）
        val history = (1L..5000L).map { m(it, if (it % 2 == 0L) "assistant" else "user", "历史$it") }
        val current = ArrayList<ChatMessage>(history)
        current += m(5001, "user", "本轮请求")
        current += m(5002, "assistant", "")                    // 当前占位（排除）
        current += m(5003, "tool", "工具结果")                  // 保留
        current += m(5004, "assistant", "复述说明")             // 跳过（排除）
        current += m(5005, "assistant", "新的占位")             // 当前占位（排除）
        val excluded = setOf(5002L, 5004L, 5005L)
        // 注意：真实场景中 history 快照截到 aiId 之前（包含本轮 user），这里直接以 5000 为界验证窗口逻辑
        val got = TurnRequestWindow.build(history, current, excluded)
        val expected = current.filter { it.id !in excluded }
        assertEquals(expected.map { it.id }, got.map { it.id })
        // 历史部分复用同一批对象引用，不重新过滤/复制字符串
        assertSame(history[0], got[0])
        assertTrue(got.none { it.id in excluded })
        // 保留尾部工具结果
        assertTrue(got.any { it.id == 5003L })
    }

    @Test fun empty_tail_returns_history_without_extra_work() {
        val history = listOf(m(1, "user", "a"), m(2, "assistant", "b"))
        val got = TurnRequestWindow.build(history, history, setOf(2L))
        assertEquals(listOf(1L, 2L), got.map { it.id })
        assertSame(history, got)
    }

    @Test fun falls_back_to_full_filter_when_history_was_trimmed_or_rewritten() {
        val history = (1L..10L).map { m(it, "user", "h$it") }
        val current = (3L..12L).map { m(it, "user", "c$it") } // 比快照短（历史被裁剪）
        val got = TurnRequestWindow.build(history, current, setOf(5L))
        assertEquals((3L..12L).filter { it != 5L }, got.map { it.id })
    }
}
