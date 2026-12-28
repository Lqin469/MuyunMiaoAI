package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecutionEvent
import com.muyun.miao.core.ai.exec.ExecutionUiReducer
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.ExecItem
import com.muyun.miao.core.ai.exec.ExecListBuilder
import com.muyun.miao.core.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecListBuilderTest {
    private fun msg(id: Long, role: String, content: String = "", toolCallId: String = "") =
        ChatMessage(id = id, role = role, content = content, toolCallId = toolCallId)

    private fun execWithTurn(turnId: String, running: Boolean): ExecutionUiState {
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted(turnId, 100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted(turnId, "c1", "read_file", at = 110L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted(turnId, "c2", "read_file", at = 120L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted(turnId, "c3", "write_file", at = 130L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c1", true, "ok", at = 140L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c2", false, "boom", at = 150L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c3", true, "ok", at = 160L))
        if (!running) st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished(turnId, 200L))
        return st
    }

    private fun sampleMessages() = listOf(
        msg(1, "user", "检查项目"),
        msg(2, "assistant", "正在处理"),
        msg(3, "tool", "读取", toolCallId = "c1"),
        msg(4, "tool", "读取", toolCallId = "c2"),
        msg(5, "tool", "写入", toolCallId = "c3"),
        msg(6, "assistant", "完成"),
    )

    @Test fun no_runtime_state_degrades_to_plain_order() {
        val items = ExecListBuilder.build(sampleMessages(), ExecutionUiState())
        assertEquals(6, items.size)
        assertTrue(items.all { it is ExecItem.Message })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), items.map { (it as ExecItem.Message).message.id })
    }

    @Test fun running_turn_expands_header_and_group_is_collapsed_by_default() {
        val exec = execWithTurn("turn-2", running = true)
        val items = ExecListBuilder.build(sampleMessages(), exec)
        // user, turn header, assistant(2), group header; collapsed group hides 3 tool messages; final assistant(6)
        val header = items.filterIsInstance<ExecItem.TurnHeader>().single()
        assertTrue(header.expanded)
        assertEquals(3, header.summary.toolCallCount)
        assertEquals(1, header.summary.failedCallCount)
        val group = items.filterIsInstance<ExecItem.GroupHeader>().single()
        assertEquals(3, group.count)
        assertEquals(1, group.failed)
        assertTrue(group.running)
        assertFalse(group.expanded)
        assertTrue(items.none { it is ExecItem.Message && it.message.role == "tool" })
        assertEquals(1L, (items[0] as ExecItem.Message).message.id)
    }

    @Test fun expanding_group_shows_tool_rows_and_finished_turn_collapses_body() {
        var exec = execWithTurn("turn-2", running = false)
        // 历史/已结束轮默认收起：只显示用户消息 + 标题头
        val collapsed = ExecListBuilder.build(sampleMessages(), exec)
        assertTrue(collapsed.filterIsInstance<ExecItem.TurnHeader>().single().expanded == false)
        assertTrue(collapsed.none { it is ExecItem.Message && it.message.role == "assistant" })
        assertTrue(collapsed.none { it is ExecItem.Message && it.message.role == "tool" })

        // 用户点开整轮 + 展开工具组
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleGroup("turn-2:g0"))
        val open = ExecListBuilder.build(sampleMessages(), exec)
        assertTrue(open.filterIsInstance<ExecItem.TurnHeader>().single().expanded)
        val group = open.filterIsInstance<ExecItem.GroupHeader>().single()
        assertTrue(group.expanded)
        assertEquals(3, open.count { it is ExecItem.Message && it.message.role == "tool" })
        assertEquals(2, open.count { it is ExecItem.Message && it.message.role == "assistant" })
    }

    @Test fun partial_change_stat_updates_turn_header() {
        var st = execWithTurn("turn-2", running = true)
        st = ExecutionUiReducer.reduce(
            st,
            ExecutionEvent.ToolFinished("c3", true, "ok", diff = null, changedFile = com.muyun.miao.core.ai.exec.FileChangeStat("app/Main.kt", 12, 3)),
        )
        val header = ExecListBuilder.build(sampleMessages(), st).filterIsInstance<ExecItem.TurnHeader>().single()
        assertEquals(1, header.summary.changedFiles.size)
        assertEquals(12, header.summary.changedFiles[0].added)
        assertEquals(3, header.summary.changedFiles[0].removed)
    }
}
