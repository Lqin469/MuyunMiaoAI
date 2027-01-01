package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecutionEvent
import com.muyun.miao.core.ai.exec.ExecutionUiReducer
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.TransientStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalAndExecStateTest {
    @Test fun approval_memory_prefix_rules() {
        assertEquals("device_ui:open", ApprovalMemory.patternFor("device_ui", JSONObject().put("action", "Open").put("app", "QQ")))
        assertEquals("device_ui:click", ApprovalMemory.patternFor("device_ui", JSONObject().put("action", "click").put("text", "发送")))
        assertEquals("mcp:search", ApprovalMemory.patternFor("mcp:search", JSONObject()))
        assertEquals("read_file", ApprovalMemory.patternFor("read_file", JSONObject().put("path", "a.txt")))
        // 命令前缀：程序名 + 子命令
        assertEquals("git status", ApprovalMemory.patternFor("run", JSONObject().put("command", "git status --short")))
        // 与 CommandPolicyEngine 前缀口径一致：程序名 + 子命令（示例参数：ls 无子命令、cat 子命令 a.txt）
        assertEquals("ls && cat a.txt", ApprovalMemory.patternFor("run", JSONObject().put("command", "ls -la && cat a.txt")))
        // 含命令替换/绝对重定向：退回工具名（保守，不记忆细粒度命令）
        assertEquals("run", ApprovalMemory.patternFor("run", JSONObject().put("command", "cat \$(rm -rf /)")))
        val stored = setOf("device_ui:open")
        assertTrue(ApprovalMemory.matches(stored, "device_ui", JSONObject().put("action", "open")))
        assertFalse(ApprovalMemory.matches(stored, "device_ui", JSONObject().put("action", "click")))
        assertFalse(ApprovalMemory.matches(emptySet(), "device_ui", JSONObject().put("action", "open")))
        assertEquals(24, ApprovalMemory.labelOf("x".repeat(50)).length)
    }

    @Test fun reasoning_timer_starts_stops_and_clamps() {
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStarted("msg-1", 1000L))
        // 重复 Started 不重置起点
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStarted("msg-1", 1500L))
        assertEquals(1000L, st.reasonings["msg-1"]?.startedAt)
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStopped("msg-1", 3200L))
        assertEquals(2200L, st.reasoningElapsedMs("msg-1"))
        // 重复 Stopped 不覆盖结束时间
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStopped("msg-1", 9000L))
        assertEquals(2200L, st.reasoningElapsedMs("msg-1"))
        // 未开始就 Stop 不产生记录
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStopped("msg-x", 100L))
        assertEquals(null, st.reasoningElapsedMs("msg-x"))
        // 结束时间早于开始时间按 0 处理
        var st2 = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.ReasoningStarted("msg-2", 500L))
        st2 = ExecutionUiReducer.reduce(st2, ExecutionEvent.ReasoningStopped("msg-2", 100L))
        assertEquals(0L, st2.reasoningElapsedMs("msg-2"))
    }

    @Test fun turn_finish_clears_transients_and_tool_toggle_persists_in_overrides() {
        var st = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.TurnStarted("t1", 100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("t1", "c1", "write_file", at = 110L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.KeySwitched("Key #1", "Key #2")))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Compaction("已折叠")))
        assertEquals(2, st.transients.size)
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToggleTool("c1"))
        assertTrue(st.isToolExpanded("c1"))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToggleTool("c1"))
        assertFalse(st.isToolExpanded("c1"))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToggleTool("c1"))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("t1", 900L))
        // 轮结束瞬时状态自动清空，但展开覆盖保留
        assertTrue(st.transients.isEmpty())
        assertTrue(st.isToolExpanded("c1"))
        // 保留思考计时等历史数据
        assertEquals("t1", st.turns["t1"]?.turnId)
    }

    @Test
    fun duplicateTransientStatusesAreDedupedKeepingLatest() {
        // v0.4.2：同类瞬时状态只保留最新一条，避免重试/压缩重复刷屏
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Retrying(1, 4, "网络中断，重连中")))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Compaction("压缩历史")))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Retrying(2, 4, "请求超时，重试中")))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Retrying(3, 4, "服务端错误，重试中")))
        val retrying = st.transients.filterIsInstance<TransientStatus.Retrying>()
        assertEquals(1, retrying.size)
        assertEquals(3, retrying.single().attempt)
        assertEquals(1, st.transients.count { it is TransientStatus.Compaction })
        assertEquals(2, st.transients.size)
    }

    @Test
    fun compactionNoticeClearsWhenStreamStartsOrToolRuns() {
        // v0.4.6：压缩提示不与「模型开始输出 / 工具执行」同屏
        var st = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.TurnStarted("t1", 100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Compaction("已压缩早期历史")))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TransientAdded(TransientStatus.Retrying(1, 4, "网络中断，重连中")))
        val cleared = ExecutionUiReducer.reduce(st, ExecutionEvent.CompactionCleared)
        assertTrue(cleared.transients.none { it is TransientStatus.Compaction })
        assertEquals(1, cleared.transients.count { it is TransientStatus.Retrying })
        val toolStarted = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("t1", "c9", "read_file", at = 200L))
        assertTrue(toolStarted.transients.none { it is TransientStatus.Compaction })
    }
}
