package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecItem
import com.muyun.miao.core.ai.exec.ExecListBuilder
import com.muyun.miao.core.ai.exec.ExecStateHydrator
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.ToolCallStatus
import com.muyun.miao.core.ai.exec.TurnStatus
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.7：重启后从落盘消息还原执行状态（工具调用像思考链一样收纳、状态/内容/结果不丢）。 */
class ExecStateHydratorTest {

    private fun conv(messages: List<ChatMessage>) = listOf(Conversation(id = 1L, title = "t", messages = messages))

    @Test
    fun hydrate_builds_turn_group_and_tool_states_from_messages() {
        val messages = listOf(
            ChatMessage(id = 1, role = "user", content = "帮我看看", ts = 1000),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先读文件", ts = 1100),
            ChatMessage(id = 3, role = "tool", content = "read_file\nhello", toolName = "read_file", toolDetail = "a.txt", toolOutput = "hello", toolCallId = "c3", ts = 1200),
            ChatMessage(id = 4, role = "tool", content = "run\nfail", toolName = "run", toolDetail = "ls", toolOutput = "err", toolCallId = "c4", error = true, ts = 1300),
            ChatMessage(id = 5, role = "assistant", content = "完成", ts = 1400),
        )
        val state = ExecStateHydrator.hydrate(ExecutionUiState(), conv(messages))

        val turnId = "turn-2"
        val turn = state.turns[turnId]
        assertTrue("还原出轮次摘要", turn != null)
        assertEquals(TurnStatus.DONE, turn!!.status)
        assertEquals(2, turn.toolCallCount)
        assertEquals(1, turn.failedCallCount)
        assertEquals(ToolCallStatus.OK, state.tools["c3"]?.status)
        assertEquals("hello", state.tools["c3"]?.outputPreview)
        assertEquals(ToolCallStatus.ERROR, state.tools["c4"]?.status)
        assertEquals(turnId, state.toolTurns["c3"])
        val group = state.groups["$turnId:g0"]
        assertTrue("≥2 个工具归入分组", group != null)
        assertEquals(listOf("c3", "c4"), group!!.callIds)

        // 还原后 ExecListBuilder 能正常折叠收纳（不再是平铺退化的逐条渲染）
        val collapsed = ExecListBuilder.build(messages, state)
        assertTrue(collapsed.any { it is ExecItem.TurnHeader && it.turnId == turnId })
        // 历史轮默认收起时只显示折叠头与结果，不展开普通子工具行；
        // v0.5.5：失败的工具有 error 标记 → 始终可见（不藏进折叠过程），但仍在分组内计失败数
        assertTrue(collapsed.none { it is ExecItem.Message && it.message.role == "tool" && !it.message.error })
        assertTrue(collapsed.any { it is ExecItem.Message && it.message.id == 4L && it.message.error })
        // 手动展开整轮后出现工具分组头；再展开分组才显示各工具行
        val expandedState = state.copy(overrides = state.overrides.copy(turns = mapOf(turnId to true)))
        val expanded = ExecListBuilder.build(messages, expandedState)
        assertTrue(expanded.any { it is ExecItem.GroupHeader && it.count == 2 })
        val groupExpandedState = expandedState.copy(overrides = expandedState.overrides.copy(groups = mapOf("$turnId:g0" to true)))
        val groupExpanded = ExecListBuilder.build(messages, groupExpandedState)
        assertEquals(2, groupExpanded.count { it is ExecItem.Message && it.message.role == "tool" })
    }

    @Test
    fun hydrate_marks_interrupted_pending_tool_as_running_and_keeps_live_state() {
        val messages = listOf(
            ChatMessage(id = 1, role = "user", content = "go", ts = 1000),
            ChatMessage(id = 2, role = "assistant", content = "", ts = 1100),
            ChatMessage(id = 3, role = "tool", content = "run\nworking", toolName = "run", toolCallId = "c3", pending = true, ts = 1200),
        )
        val base = ExecutionUiState()
        val state = ExecStateHydrator.hydrate(base, conv(messages))
        assertEquals(TurnStatus.RUNNING, state.turns["turn-2"]?.status)
        assertEquals(ToolCallStatus.RUNNING, state.tools["c3"]?.status)
        // 无 toolInput/toolDetail 时输入预览为空，输出预览回退为消息正文
        assertEquals("run\nworking", state.tools["c3"]?.outputPreview)
    }

    @Test
    fun hydrate_skips_turn_already_present_in_live_state() {
        val messages = listOf(
            ChatMessage(id = 1, role = "user", content = "go", ts = 1000),
            ChatMessage(id = 2, role = "assistant", content = "done", ts = 1100),
        )
        val live = ExecutionUiState(turns = mapOf("turn-2" to com.muyun.miao.core.ai.exec.TurnSummary("turn-2", 1000, 1100)))
        val state = ExecStateHydrator.hydrate(live, conv(messages))
        assertEquals(1, state.turns.size)
        assertEquals(live.turns["turn-2"], state.turns["turn-2"])
    }
}
