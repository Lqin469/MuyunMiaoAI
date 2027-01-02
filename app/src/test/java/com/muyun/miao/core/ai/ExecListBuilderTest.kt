package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecutionEvent
import com.muyun.miao.core.ai.exec.ExecutionUiReducer
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.ExecItem
import com.muyun.miao.core.ai.exec.ExecListBuilder
import com.muyun.miao.core.ai.exec.MessagePart
import com.muyun.miao.core.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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

    @Test fun running_turn_with_failure_collapses_process_but_keeps_failed_tool_visible() {
        // v0.6.0：出现报错时默认折叠思考/工具过程；失败工具仍常显标红
        val exec = execWithTurn("turn-2", running = true)
        val msgs = sampleMessages().map { if (it.id == 4L) it.copy(error = true) else it }
        val items = ExecListBuilder.build(msgs, exec)
        val header = items.filterIsInstance<ExecItem.TurnHeader>().single()
        assertFalse("有失败调用时运行轮默认折叠", header.expanded)
        assertEquals(3, header.summary.toolCallCount)
        assertEquals(1, header.summary.failedCallCount)
        // 失败工具直接可见（不藏进过程/分组），其他工具与中间思考过程隐藏
        val visibleTools = items.filterIsInstance<ExecItem.Message>().filter { it.message.role == "tool" }
        assertEquals(listOf(4L), visibleTools.map { it.message.id })
        assertTrue(items.none { it is ExecItem.GroupHeader })
        assertTrue(items.none { it is ExecItem.Message && it.message.id == 2L })
        assertEquals(1L, (items[0] as ExecItem.Message).message.id)
    }

    @Test fun running_turn_without_failure_still_expands_by_default() {
        var exec = ExecutionUiState()
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnStarted("turn-2", 100L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToolStarted("turn-2", "c1", "read_file", at = 110L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToolFinished("c1", true, "ok", at = 120L))
        assertTrue(exec.isTurnExpanded("turn-2"))
        val items = ExecListBuilder.build(sampleMessages(), exec)
        val header = items.filterIsInstance<ExecItem.TurnHeader>().single()
        assertTrue(header.expanded)
        assertEquals(0, header.summary.failedCallCount)
    }

    @Test fun expanding_group_shows_tool_rows_and_finished_turn_keeps_result_outside_steps() {
        var exec = execWithTurn("turn-2", running = false)
        // 历史/已结束轮默认收起：过程项（中间助手/工具）隐藏，但轮结果摘要(6)始终常显在步骤之外
        val collapsed = ExecListBuilder.build(sampleMessages(), exec)
        assertTrue(collapsed.filterIsInstance<ExecItem.TurnHeader>().single().expanded == false)
        val collapsedAssistants = collapsed.filterIsInstance<ExecItem.Message>().filter { it.message.role == "assistant" }
        assertEquals(listOf(6L), collapsedAssistants.map { it.message.id })
        assertEquals("完成", collapsedAssistants.single().message.content)
        assertTrue(collapsed.none { it is ExecItem.Message && it.message.role == "tool" })
        // 顺序：用户消息 → 折叠头 → 结果（结果在折叠头之后，不在步骤内）
        val idxHeader = collapsed.indexOfFirst { it is ExecItem.TurnHeader }
        val idxResult = collapsed.indexOfFirst { it is ExecItem.Message && it.message.id == 6L }
        assertTrue(idxHeader in 0 until idxResult)

        // 用户点开整轮 + 展开工具组：过程项展开，结果仍保留一条且位于最后
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleGroup("turn-2:g0"))
        val open = ExecListBuilder.build(sampleMessages(), exec)
        assertTrue(open.filterIsInstance<ExecItem.TurnHeader>().single().expanded)
        val group = open.filterIsInstance<ExecItem.GroupHeader>().single()
        assertTrue(group.expanded)
        assertEquals(3, open.count { it is ExecItem.Message && it.message.role == "tool" })
        assertEquals(2, open.count { it is ExecItem.Message && it.message.role == "assistant" })
        assertEquals(6L, open.filterIsInstance<ExecItem.Message>().last().message.id)
    }

    @Test fun finished_turn_result_reasoning_moves_into_steps_and_body_stays_visible() {
        val msgs = listOf(
            msg(1, "user", "检查项目"),
            msg(2, "assistant", "正在处理"),
            msg(3, "tool", "读取", toolCallId = "c1"),
            msg(4, "tool", "读取", toolCallId = "c2"),
            msg(5, "tool", "写入", toolCallId = "c3"),
            ChatMessage(id = 6, role = "assistant", content = "结果摘要：已完成", reasoning = "先想一下", skillName = "破甲"),
        )
        var exec = execWithTurn("turn-2", running = false)
        val collapsed = ExecListBuilder.build(msgs, exec)
        // 折叠态：结果正文常显（CONTENT_ONLY），思考链收在步骤里不显示
        val result = collapsed.filterIsInstance<ExecItem.Message>().last()
        assertEquals(6L, result.message.id)
        assertEquals(MessagePart.CONTENT_ONLY, result.part)
        assertTrue(collapsed.none { it is ExecItem.Message && it.part == MessagePart.REASONING_ONLY })

        // 展开态：结果消息的思考链以 REASONING_ONLY 形式进入步骤，正文仍单独常显
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        val open = ExecListBuilder.build(msgs, exec)
        val reasoning = open.filterIsInstance<ExecItem.Message>().single { it.part == MessagePart.REASONING_ONLY }
        assertEquals(6L, reasoning.message.id)
        val openResult = open.filterIsInstance<ExecItem.Message>().last()
        assertEquals(6L, openResult.message.id)
        assertEquals(MessagePart.CONTENT_ONLY, openResult.part)
        assertEquals(1, open.count { it is ExecItem.Message && it.message.id == 6L && it.part == MessagePart.CONTENT_ONLY })
    }

    @Test fun pure_qa_turn_without_tools_has_no_empty_step_header() {
        val msgs = listOf(
            msg(1, "user", "你好"),
            ChatMessage(id = 2, role = "assistant", content = "你好，有什么可以帮你？"),
        )
        var exec = ExecutionUiState()
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnStarted("turn-2", 100L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnFinished("turn-2", 200L))
        val items = ExecListBuilder.build(msgs, exec)
        assertTrue(items.none { it is ExecItem.TurnHeader })
        val assistants = items.filterIsInstance<ExecItem.Message>().filter { it.message.role == "assistant" }
        assertEquals(1, assistants.size)
        assertEquals("你好，有什么可以帮你？", assistants.single().message.content)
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

    @Test fun finished_turn_emits_result_footer_with_duration_and_merges_consecutive_thinking() {
        val msgs = listOf(
            msg(1, "user", "安装 skill"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先确认附件路径"),
            ChatMessage(id = 3, role = "assistant", content = "", reasoning = "再检查文件是否存在"),
            ChatMessage(id = 4, role = "tool", content = "ok", toolCallId = "c1"),
            ChatMessage(id = 5, role = "tool", content = "ok", toolCallId = "c2"),
            ChatMessage(id = 6, role = "assistant", content = "结果摘要：已安装", reasoning = "整理结果"),
        )
        var exec = execWithTurn("turn-2", running = false)
        // 展开整轮：连续纯思考消息合并为一条步骤项；结果正文常显；下方带耗时 footer
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        val items = ExecListBuilder.build(msgs, exec)
        val reasoningItems = items.filterIsInstance<ExecItem.Message>().filter { it.part == MessagePart.REASONING_ONLY || (it.message.role == "assistant" && it.part == MessagePart.FULL && it.message.content.isBlank()) }
        assertEquals(1, reasoningItems.count { it.message.reasoning.contains("先确认附件路径") })
        assertTrue(reasoningItems.first { it.message.reasoning.contains("先确认附件路径") }.message.reasoning.contains("再检查文件是否存在"))
        val footer = items.filterIsInstance<ExecItem.ResultFooter>().single()
        assertEquals(6L, footer.messageId)
        assertEquals("结果摘要：已安装", footer.content)
        assertEquals(100L, footer.durationMs)
    }

    @Test
    fun interleavedReasoningAcrossToolStepsMergesIntoOneChainItem() {
        // v0.4.6：被工具调用隔开的纯思考消息 + 结果思考合并为同一条思考链，避免几十行「思考 X 秒」刷屏
        val msgs = listOf(
            msg(1, "user", "开发射击游戏"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先看项目结构"),
            ChatMessage(id = 3, role = "tool", content = "ok", toolCallId = "c1"),
            ChatMessage(id = 4, role = "assistant", content = "", reasoning = "再读 GameView"),
            ChatMessage(id = 5, role = "tool", content = "ok", toolCallId = "c2"),
            ChatMessage(id = 6, role = "assistant", content = "", reasoning = "开始修改"),
            ChatMessage(id = 7, role = "tool", content = "ok", toolCallId = "c3"),
            ChatMessage(id = 8, role = "assistant", content = "已完成", reasoning = "整理结果"),
        )
        var exec = execWithTurn("turn-2", running = false)
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        val items = ExecListBuilder.build(msgs, exec)
        val reasoning = items.filterIsInstance<ExecItem.Message>().filter { it.part == MessagePart.REASONING_ONLY }
        assertEquals(1, reasoning.size)
        val text = reasoning.single().message.reasoning
        assertTrue(text.contains("先看项目结构"))
        assertTrue(text.contains("再读 GameView"))
        assertTrue(text.contains("开始修改"))
        assertTrue(text.contains("整理结果"))
        // 结果正文仍作为 CONTENT_ONLY 常显在步骤之外
        assertTrue(items.any { it is ExecItem.Message && it.message.id == 8L && it.part == MessagePart.CONTENT_ONLY })
    }

    @Test fun merged_reasoning_sums_elapsed_ms_across_segments() {
        // v0.4.8：合并后的思考链显示各段思考耗时之和（修复「思考时间一直不变/只有 0.x 秒」）
        val msgs = listOf(
            msg(1, "user", "继续开发"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先看项目结构"),
            ChatMessage(id = 3, role = "tool", content = "ok", toolCallId = "c1"),
            ChatMessage(id = 4, role = "assistant", content = "", reasoning = "再改代码"),
            ChatMessage(id = 5, role = "tool", content = "ok", toolCallId = "c2"),
            ChatMessage(id = 6, role = "assistant", content = "完成", reasoning = "总结"),
        )
        var exec = execWithTurn("turn-2", running = false)
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ReasoningStarted("msg-2", 1_000L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ReasoningStopped("msg-2", 1_300L)) // 0.3s
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ReasoningStarted("msg-4", 2_000L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ReasoningStopped("msg-4", 4_500L)) // 2.5s
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        val items = ExecListBuilder.build(msgs, exec)
        val reasoning = items.filterIsInstance<ExecItem.Message>().single { it.part == MessagePart.REASONING_ONLY }
        assertEquals(2_800L, reasoning.reasoningElapsedMs)
    }

    @Test fun reasoning_chains_split_after_max_segments() {
        // v0.4.9：不再一条思考链包揽整轮，超过上限自动另起一条
        val msgs = ArrayList<ChatMessage>()
        msgs += msg(1, "user", "继续开发")
        var id = 2L
        repeat(6) { i ->
            msgs += ChatMessage(id = id++, role = "assistant", content = "", reasoning = "第${i + 1}段思考")
            msgs += msg(id++, "tool", "ok", toolCallId = "c${i + 1}")
        }
        msgs += ChatMessage(id = id, role = "assistant", content = "完成")
        var exec = ExecutionUiState()
        val turnId = "turn-2"
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnStarted(turnId, 100L))
        repeat(6) { exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToolStarted(turnId, "c${it + 1}", "run", at = 110L + it)) }
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnFinished(turnId, 300L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn(turnId))
        val items = ExecListBuilder.build(msgs, exec)
        val chains = items.filterIsInstance<ExecItem.Message>().filter { it.part == MessagePart.REASONING_ONLY }
        assertEquals(2, chains.size)
        assertTrue(chains[0].message.reasoning.contains("第1段思考"))
        assertTrue(chains[0].message.reasoning.contains("第4段思考"))
        assertFalse(chains[0].message.reasoning.contains("第5段思考"))
        assertTrue(chains[1].message.reasoning.contains("第5段思考"))
        assertTrue(chains[1].message.reasoning.contains("第6段思考"))
    }

    @Test fun substantive_intermediate_content_is_shown_even_when_collapsed() {
        // v0.4.9：中间「重要正文段」作为正文始终可见，不随步骤折叠隐藏
        val longMid = "现在开始修改移动碰撞与重生点的部分："
        val msgs = listOf(
            msg(1, "user", "继续开发"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先看代码"),
            msg(3, "tool", "ok", toolCallId = "c1"),
            ChatMessage(id = 4, role = "assistant", content = longMid, reasoning = ""),
            msg(5, "tool", "ok", toolCallId = "c2"),
            ChatMessage(id = 6, role = "assistant", content = "全部完成"),
        )
        val exec = execWithTurn("turn-2", running = false)
        val items = ExecListBuilder.build(msgs, exec)
        val promoted = items.filterIsInstance<ExecItem.Message>().filter { it.message.id == 4L }
        assertEquals(1, promoted.size)
        // v0.5.0：中间正文段标记为 INTERMEDIATE（只显示正文，不显示时间/语音播报）；最终结果才是 FULL/CONTENT_ONLY
        assertEquals(MessagePart.INTERMEDIATE, promoted.single().part)
        assertTrue(promoted.single().message.content.contains("移动碰撞"))
        val finalMsg = items.filterIsInstance<ExecItem.Message>().first { it.message.id == 6L }
        assertNotEquals(MessagePart.INTERMEDIATE, finalMsg.part)
        // 折叠态下过程（思考链）仍隐藏，但重要正文段与结果可见
        val ids = items.filterIsInstance<ExecItem.Message>().map { it.message.id }
        assertTrue(4L in ids)
        assertTrue(6L in ids)
        assertFalse(2L in ids)
    }

    @Test fun large_tool_group_previews_recent_calls_and_has_collapse_footer() {
        // v0.4.9：大工具组展开默认只预览最近 12 条 + 底部操作条；切换「显示全部」后全部可见
        val n = 15
        val msgs = ArrayList<ChatMessage>()
        msgs += msg(1, "user", "跑很多工具")
        msgs += ChatMessage(id = 2, role = "assistant", content = "")
        var id = 3L
        repeat(n) { i ->
            msgs += msg(id++, "tool", "ok", toolCallId = "c${i + 1}")
        }
        msgs += ChatMessage(id = id, role = "assistant", content = "完成")
        var exec = ExecutionUiState()
        val turnId = "turn-2"
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnStarted(turnId, 100L))
        repeat(n) { exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToolStarted(turnId, "c${it + 1}", "run", at = 110L + it)) }
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.TurnFinished(turnId, 400L))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn(turnId))
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleGroup("$turnId:g0"))
        val items = ExecListBuilder.build(msgs, exec)
        val footer = items.filterIsInstance<ExecItem.GroupFooter>().single()
        assertEquals(n, footer.total)
        assertEquals(ExecListBuilder.GROUP_PREVIEW_LIMIT, footer.shown)
        assertEquals(n - ExecListBuilder.GROUP_PREVIEW_LIMIT, footer.hidden)
        assertFalse(footer.allExpanded)
        assertEquals(ExecListBuilder.GROUP_PREVIEW_LIMIT, items.count { it is ExecItem.Message && it.message.role == "tool" })

        val allState = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleGroupAll("$turnId:g0"))
        val itemsAll = ExecListBuilder.build(msgs, allState)
        val footerAll = itemsAll.filterIsInstance<ExecItem.GroupFooter>().single()
        assertTrue(footerAll.allExpanded)
        assertEquals(0, footerAll.hidden)
        assertEquals(n, itemsAll.count { it is ExecItem.Message && it.message.role == "tool" })
    }


    @Test fun mixed_assistant_reasoning_is_merged_into_chains_and_promoted_content_has_no_reasoning() {
        // v0.5.3：中间正文段各自带 reasoning 时，旧实现每条都渲染一行「思考 X 秒」造成刷屏；
        // 现在思考并入统一思考链（步骤内），正文段不带 reasoning，降低列表长度与重复思考行。
        val msgs = listOf(
            msg(1, "user", "继续开发"),
            ChatMessage(id = 2, role = "assistant", content = "先检查一下项目结构与入口。", reasoning = "第一段思考：先看目录"),
            msg(3, "tool", "ok", toolCallId = "c1"),
            ChatMessage(id = 4, role = "assistant", content = "现在修改主界面布局与逻辑。", reasoning = "第二段思考：定位布局文件"),
            msg(5, "tool", "ok", toolCallId = "c2"),
            ChatMessage(id = 6, role = "assistant", content = "全部完成，已通过单元测试验证。", reasoning = "第三段思考：汇总结果"),
        )
        var exec = execWithTurn("turn-2", running = false)
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ToggleTurn("turn-2"))
        val items = ExecListBuilder.build(msgs, exec)
        val promoted = items.filterIsInstance<ExecItem.Message>().filter { it.part == MessagePart.INTERMEDIATE }
        assertEquals(2, promoted.size)
        assertTrue("中间正文段不应再带 reasoning", promoted.all { it.message.reasoning.isBlank() })
        val chains = items.filterIsInstance<ExecItem.Message>().filter { it.part == MessagePart.REASONING_ONLY }
        // 2..6 的思考应被合并（正文段作为分段边界，但仍合并进链）→ 至多 1 条链
        assertTrue("思考应被聚合而不是每条正文各一行", chains.size <= 1)
        assertTrue(chains.firstOrNull()?.message?.reasoning?.contains("第一段思考") == true)
        assertTrue(chains.firstOrNull()?.message?.reasoning?.contains("第二段思考") == true)
        // 最终结果仍带正文并作为结果渲染
        val result = items.filterIsInstance<ExecItem.Message>().first { it.message.id == 6L }
        assertTrue(result.part == MessagePart.FULL || result.part == MessagePart.CONTENT_ONLY)
        assertTrue(result.message.content.contains("全部完成"))
    }


    @Test fun failed_tool_and_error_assistant_stay_visible_when_turn_collapsed() {
        // v0.5.5：调用失败的工具与报错助手消息不再被归纳进折叠的思考过程，始终可见（界面标红）
        val msgs = listOf(
            msg(1, "user", "跑一下构建"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先构建"),
            msg(3, "tool", "ok", toolCallId = "c1"),
            ChatMessage(id = 4, role = "tool", content = "工具调用失败\nNo such file", toolCallId = "c2", error = true, toolName = "run"),
            ChatMessage(id = 5, role = "assistant", content = "编译失败：找不到文件", error = true),
            msg(6, "tool", "ok", toolCallId = "c3"),
            ChatMessage(id = 7, role = "assistant", content = "已修复并通过"),
        )
        val exec = execWithTurn("turn-2", running = false)
        val items = ExecListBuilder.build(msgs, exec)
        val header = items.filterIsInstance<ExecItem.TurnHeader>().single()
        assertFalse("历史轮默认折叠", header.expanded)
        val visible = items.filterIsInstance<ExecItem.Message>()
        // 失败的 tool 行直接出现（未藏进分组）
        val failedTool = visible.firstOrNull { it.message.id == 4L }
        assertNotNull("失败工具必须始终可见", failedTool)
        assertEquals(MessagePart.FULL, failedTool!!.part)
        // 报错的助手消息以 ERROR_VISIBLE 常显（标红、不算思考过程）
        val errMsg = visible.firstOrNull { it.message.id == 5L }
        assertNotNull("报错助手消息必须始终可见", errMsg)
        assertEquals(MessagePart.ERROR_VISIBLE, errMsg!!.part)
        assertTrue(errMsg.message.reasoning.isBlank())
        // 正常工具/思考仍折叠隐藏
        assertTrue(visible.none { it.message.id == 2L || it.message.id == 3L || it.message.id == 6L })
        // 最终结果照常显示
        assertTrue(visible.any { it.message.id == 7L })
        // 失败计数在轮次摘要里
        assertEquals(1, header.summary.failedCallCount)
    }

    @Test fun pending_reasoning_chain_carries_live_start_time_for_smooth_timer() {
        // v0.5.5：思考进行中合并链仍能拿到实时起始时间（修复思考时间不动）
        val start = 5000L
        val msgs = listOf(
            msg(1, "user", "继续"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "第一段思考"),
            ChatMessage(id = 3, role = "assistant", content = "", reasoning = "正在继续思考", pending = true, ts = start),
        )
        var exec = ExecutionUiState()
        exec = ExecutionUiReducer.reduce(exec, ExecutionEvent.ReasoningStarted("msg-3", start))
        val items = ExecListBuilder.build(msgs, exec)
        val chain = items.filterIsInstance<ExecItem.Message>().first { it.part == MessagePart.REASONING_ONLY }
        assertTrue("合并链应保持进行中状态", chain.message.pending)
        assertEquals(start, chain.reasoningStartedAtMs)
        assertTrue(chain.message.reasoning.contains("第一段思考"))
        assertTrue(chain.message.reasoning.contains("正在继续思考"))
    }
}