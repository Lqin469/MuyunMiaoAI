package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.6（Bug B30）：流式回复增量/快照跟踪——收缩后再增长不丢 delta。 */
class StreamingReplyAccumulatorTest {

    @Test fun growth_accumulates_delta_and_flushes_once() {
        val acc = StreamingReplyAccumulator()
        assertTrue(acc.onVisible("你"))
        assertTrue(acc.onVisible("你好"))
        assertTrue(acc.onVisible("你好，世界"))
        val delta = acc.takePending() as ReplyFlush.Delta
        assertEquals("你好，世界", delta.text)
        assertNull(acc.takePending())
        // 重复同一可见文本不产生新内容
        assertTrue(!acc.onVisible("你好，世界"))
        assertNull(acc.takePending())
        // 继续增长只推送新增部分
        assertTrue(acc.onVisible("你好，世界！"))
        assertEquals("！", (acc.takePending() as ReplyFlush.Delta).text)
    }

    @Test fun shrink_sends_snapshot_and_growth_before_flush_updates_snapshot_without_losing_delta() {
        val acc = StreamingReplyAccumulator()
        acc.onVisible("abc工具调用中间片段")
        assertEquals("abc工具调用中间片段", (acc.takePending() as ReplyFlush.Delta).text)

        // 清洗导致文本收缩 → 快照覆盖
        acc.onVisible("abc")
        // 尚未 flush 时又从收缩基线继续增长（旧实现 delta 进 pendingReply，flush 快照时被清空丢失）
        acc.onVisible("abc新内容")
        acc.onVisible("abc新内容，继续输出")
        val pending = acc.takePending()
        assertTrue("应发送最新全文快照", pending is ReplyFlush.Snapshot)
        assertEquals("abc新内容，继续输出", (pending as ReplyFlush.Snapshot).text)
        assertNull(acc.takePending())

        // 快照 flush 之后再增长，恢复增量模式（只发新增部分）
        acc.onVisible("abc新内容，继续输出更多")
        assertEquals("更多", (acc.takePending() as ReplyFlush.Delta).text)
    }

    @Test fun non_prefix_rewrite_uses_full_snapshot_to_avoid_duplicated_text() {
        val acc = StreamingReplyAccumulator()
        acc.onVisible("第一版文本")
        assertEquals("第一版文本", (acc.takePending() as ReplyFlush.Delta).text)
        // 非前缀改写（不是简单收缩/增长）→ 全文快照覆盖，避免旧文本+新文本拼接重复
        acc.onVisible("第二版文本")
        val pending = acc.takePending()
        assertTrue(pending is ReplyFlush.Snapshot)
        assertEquals("第二版文本", (pending as ReplyFlush.Snapshot).text)
    }

    @Test fun snapshot_takes_priority_even_when_delta_buffer_had_data() {
        val acc = StreamingReplyAccumulator()
        acc.onVisible("ab")
        acc.onVisible("abc") // delta buffer 有 "abc" 未 flush
        acc.onVisible("a")   // 收缩 → 快照 "a"，清空 delta
        val pending = acc.takePending() as ReplyFlush.Snapshot
        assertEquals("a", pending.text)
        assertNull(acc.takePending())
    }
}
