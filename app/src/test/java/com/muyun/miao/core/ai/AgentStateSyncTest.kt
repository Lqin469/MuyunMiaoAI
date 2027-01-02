package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecItem
import com.muyun.miao.core.ai.exec.ExecListBuilder
import com.muyun.miao.core.ai.exec.ExecutionEvent
import com.muyun.miao.core.ai.exec.ExecutionUiReducer
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.MessagePart
import com.muyun.miao.core.ai.exec.ToolCallStatus
import com.muyun.miao.core.ai.exec.TurnStatus
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.util.AccessibilitySettingsNavigator
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.6.0 回归：
 * - 流式异常中断 / 会话待重试 / 后端结束事件丢失或延迟 → 前端执行状态机同步（不残留运行中）；
 * - 报错时默认折叠思考与工具过程（失败卡片仍可见）；
 * - 玻璃液态主题解析与可读性；
 * - 无障碍设置跳转候选顺序（不测试真实 startActivity）。
 */
class AgentStateSyncTest {

    private fun runningTurn(): ExecutionUiState {
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("turn-1", 1_000L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("turn-1", "c1", "run", "运行", "python probe.py", 1_100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ReasoningStarted("msg-1", 1_050L))
        return st
    }

    @Test fun stream_exception_closes_running_turn_and_tools() {
        var st = runningTurn()
        assertTrue(st.hasRunningTurn())
        assertEquals(ToolCallStatus.RUNNING, st.tools["c1"]!!.status)
        // 模拟主循环异常/流式失败后的收尾事件（failed=true）
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("turn-1", 2_000L, failed = true))
        assertEquals(TurnStatus.FAILED, st.turns["turn-1"]!!.status)
        assertEquals(ToolCallStatus.ERROR, st.tools["c1"]!!.status)
        assertEquals(2_000L, st.tools["c1"]!!.endedAt)
        assertFalse("失败后不得残留运行中轮次", st.hasRunningTurn())
        assertFalse("失败轮默认折叠", st.isTurnExpanded("turn-1"))
        assertTrue(st.reasonings["msg-1"]?.endedAt != null)
        // 迟到/重复的结束事件不得覆盖已收口的状态
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("turn-1", 3_000L, cancelled = true))
        assertEquals(TurnStatus.FAILED, st.turns["turn-1"]!!.status)
        assertEquals(2_000L, st.turns["turn-1"]!!.endedAt)
    }

    @Test fun cancelled_turn_marks_tool_cancelled_and_collapses() {
        var st = runningTurn()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("turn-1", 2_100L, cancelled = true))
        assertEquals(TurnStatus.CANCELLED, st.turns["turn-1"]!!.status)
        assertEquals(ToolCallStatus.CANCELLED, st.tools["c1"]!!.status)
        assertFalse(st.hasRunningTurn())
        assertFalse(st.isTurnExpanded("turn-1"))
        assertTrue(st.transients.isEmpty())
    }

    @Test fun reconcile_stale_turns_when_backend_end_event_lost_or_delayed() {
        val st = runningTurn()
        // 后端结束事件丢失/延迟：本地已无活跃轮次，补发取消收口，禁止 UI 永远显示运行中
        val reconciled = ExecutionUiReducer.reconcileStaleTurns(st, activeTurnIds = emptySet(), now = 5_000L, cancelled = true)
        assertEquals(TurnStatus.CANCELLED, reconciled.turns["turn-1"]!!.status)
        assertEquals(ToolCallStatus.CANCELLED, reconciled.tools["c1"]!!.status)
        assertFalse(reconciled.hasRunningTurn())
        assertFalse(reconciled.isTurnExpanded("turn-1"))
        // 仍活跃的轮次不受影响
        val kept = ExecutionUiReducer.reconcileStaleTurns(st, activeTurnIds = setOf("turn-1"), now = 5_000L)
        assertTrue(kept.hasRunningTurn())
        assertEquals(TurnStatus.RUNNING, kept.turns["turn-1"]!!.status)
    }

    @Test fun reconcile_keeps_active_turn_and_closes_orphan_running_turn_in_other_conversation() {
        // 会话 A 的 turn-1 仍活跃，会话 B 的 turn-2 结束事件丢失（已无活跃任务）→ 只收口 turn-2
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("turn-1", 1_000L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("turn-2", 1_100L))
        val reconciled = ExecutionUiReducer.reconcileStaleTurns(st, activeTurnIds = setOf("turn-1"), now = 9_000L, cancelled = true)
        assertEquals(TurnStatus.RUNNING, reconciled.turns["turn-1"]!!.status)
        assertEquals(TurnStatus.CANCELLED, reconciled.turns["turn-2"]!!.status)
        assertEquals(9_000L, reconciled.turns["turn-2"]!!.endedAt)
        assertTrue("仍存在活跃轮次时 hasRunningTurn 必须为真", reconciled.hasRunningTurn())
    }

    @Test fun error_collapses_turn_but_failed_tool_and_error_assistant_stay_visible() {
        // ExecListBuilder 以首条助手消息 id 映射 turnId：首条助手 id=2 → turn-2
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("turn-2", 1_000L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("turn-2", "c1", "run", "运行", "python probe.py", 1_100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c1", false, "boom", 1_200L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("turn-2", 2_000L, failed = true))
        val msgs = listOf(
            ChatMessage(id = 1, role = "user", content = "分析固件"),
            ChatMessage(id = 2, role = "assistant", content = "", reasoning = "先解析 ELF 节表…"),
            ChatMessage(id = 3, role = "tool", content = "工具调用失败\nValueError: subsection not found", toolCallId = "c1", error = true, toolName = "run", ts = 1_100),
            ChatMessage(id = 4, role = "assistant", content = "解析失败：filesize 与头信息不一致", error = true),
        )
        val items = ExecListBuilder.build(msgs, st)
        val header = items.filterIsInstance<ExecItem.TurnHeader>().single()
        assertFalse("报错后默认折叠思考与工具过程", header.expanded)
        assertEquals(1, header.summary.failedCallCount)
        val vis = items.filterIsInstance<ExecItem.Message>()
        val failedTool = vis.firstOrNull { it.message.id == 3L }
        assertTrue("失败工具卡片必须常显", failedTool != null && failedTool.part == MessagePart.FULL)
        // 末条报错助手消息会作为轮结果常显（error=true 标红）；非结果位的报错助手则以 ERROR_VISIBLE 常显
        val errVisible = vis.firstOrNull { it.message.id == 4L }
        assertTrue("报错助手消息必须常显", errVisible != null && errVisible.message.error && errVisible.part != MessagePart.REASONING_ONLY)
        assertTrue("普通思考过程折叠隐藏", vis.none { it.message.id == 2L })
    }

    @Test fun waiting_retry_state_uses_desync_diagnosis_and_interrupted_ui() {
        val d = ToolFailureDiagnosis.diagnoseStateDesync("app", "后端结束事件丢失，12s 无新输出")
        assertEquals(ToolFailureDiagnosis.DECISION_WAIT_RETRY, d.decision)
        assertEquals(ToolFailureDiagnosis.UI_INTERRUPTED, d.uiState)
        assertEquals(ToolFailureDiagnosis.ORIGIN_SOFTWARE, d.originLabel())
    }

    @Test fun glass_liquid_theme_resolves_for_all_presets_and_keeps_text_contrast() {
        val normal = MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = false)
        val liquid = MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = false, glassLiquid = true)
        assertFalse(normal.glassLiquid)
        assertTrue(liquid.glassLiquid)
        assertTrue("液态模式玻璃表面更通透", liquid.glass.alpha < normal.glass.alpha)
        assertEquals("文字前景色保持原语义色以保证可读性", normal.text, liquid.text)
        assertEquals(normal.primary, liquid.primary)

        val darkLiquid = MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = true, glassLiquid = true)
        assertTrue(darkLiquid.glassLiquid && darkLiquid.isDark)
        assertTrue(darkLiquid.glass.alpha < MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = true).glass.alpha)

        MiaoPalettes.all.forEach { preset ->
            val l = MiaoPalettes.resolve(preset.id, 0xFF4F6BEDL, dark = false, glassLiquid = true)
            assertTrue("${preset.id} 应启用液态", l.glassLiquid)
            assertTrue("${preset.id} 玻璃透明度需保持可读", l.glass.alpha >= 0.55f)
            assertTrue("${preset.id} 卡片表面需保持可读", l.glassSoft.alpha >= 0.40f)
        }
        // 关闭开关恢复原主题
        assertEquals(normal, MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = false, glassLiquid = false))
    }

    @Test fun white_preset_stays_pure_white_and_swatch_is_white() {
        val whiteNormal = MiaoPalettes.resolve("white", 0xFF4F6BEDL, dark = false)
        assertEquals(Color(0xFFFFFFFF), whiteNormal.bgTop)
        assertEquals(Color(0xFFFFFFFF), whiteNormal.bgBottom)
        assertEquals(MiaoPalettes.mist.primary, whiteNormal.primary)

        // v0.6.2：纯白 + 玻璃液态模式仍必须是纯白底，不能被主色/强调色染成淡蓝
        val whiteLiquid = MiaoPalettes.resolve("white", 0xFF4F6BEDL, dark = false, glassLiquid = true)
        assertTrue(whiteLiquid.glassLiquid)
        assertEquals("纯白 + 液态背景顶必须保持 #FFFFFF", Color(0xFFFFFFFF), whiteLiquid.bgTop)
        assertEquals("纯白 + 液态背景底必须保持 #FFFFFF", Color(0xFFFFFFFF), whiteLiquid.bgBottom)
        assertEquals("纯白预设主色不应被改写", whiteNormal.primary, whiteLiquid.primary)

        // 非纯白预设的液态模式：v0.6.5 起背景改为中性灰阶（不再沿用彩色主题底 / 不向主色染色），玻璃表面为中性无色
        val mistLiquid = MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = false, glassLiquid = true)
        assertEquals("液态模式背景顶必须为中性灰（R=G=B）", 0f, mistLiquid.bgTop.red - mistLiquid.bgTop.blue, 1e-3f)
        assertEquals("液态模式背景顶必须为中性灰（R=G=B）", 0f, mistLiquid.bgTop.red - mistLiquid.bgTop.green, 1e-3f)
        assertEquals("液态模式背景底必须为中性灰（R=G=B）", 0f, mistLiquid.bgBottom.red - mistLiquid.bgBottom.blue, 1e-3f)
        val duskLiquid = MiaoPalettes.resolve("dusk", 0xFF4F6BEDL, dark = false, glassLiquid = true)
        assertEquals("暮霞等彩色预设开启液态后背景也应为中性灰", 0f, duskLiquid.bgTop.red - duskLiquid.bgTop.blue, 1e-3f)
        assertEquals("浅色玻璃表面必须为中性白", Color.White, mistLiquid.glass.copy(alpha = 1f))
        assertEquals("浅色卡片玻璃必须为中性白", Color.White, mistLiquid.glassSoft.copy(alpha = 1f))
        assertEquals("玻璃透明度须 ≤ 0.70 以便中心完全清透", 0f, com.muyun.miao.core.ui.liquidCenterAlpha(mistLiquid.glass.alpha), 1e-6f)
        val darkMistLiquid = MiaoPalettes.resolve("mist", 0xFF4F6BEDL, dark = true, glassLiquid = true)
        assertEquals("深色背景顶必须为中性黑（R=G=B）", 0f, darkMistLiquid.bgTop.red - darkMistLiquid.bgTop.blue, 1e-3f)
        assertEquals("深色玻璃表面必须为中性深灰（去蓝调）", 0f, darkMistLiquid.glass.red - darkMistLiquid.glass.blue, 1e-3f)
        assertEquals("深色卡片玻璃必须为中性深灰", 0f, darkMistLiquid.glassSoft.red - darkMistLiquid.glassSoft.blue, 1e-3f)

        // 色环展示：纯白预设显示纯白本身，其余显示主色
        assertEquals(Color.White, MiaoPalettes.swatchColor(MiaoPalettes.white))
        assertEquals(MiaoPalettes.mist.primary, MiaoPalettes.swatchColor(MiaoPalettes.mist))
        assertEquals(MiaoPalettes.jade.primary, MiaoPalettes.swatchColor(MiaoPalettes.jade))
    }

    @Test fun liquid_glass_clear_center_alpha_and_tab_tokens_match_reference_demo() {
        // clear 材质：卡片 / 胶囊 / 常规输入框中心完全清透（alpha=0，背景 1:1 可读）
        assertEquals(0f, com.muyun.miao.core.ui.liquidCenterAlpha(0.44f), 1e-6f)
        assertEquals(0f, com.muyun.miao.core.ui.liquidCenterAlpha(0.60f), 1e-6f)
        // 聊天输入区（0.86/0.94）与弹窗底板（1.0）保留极薄色调，保证文字可读且不发闷
        val composer = com.muyun.miao.core.ui.liquidCenterAlpha(0.94f)
        assertTrue("输入区应保留可读薄雾", composer in 0.15f..0.26f)
        val dialog = com.muyun.miao.core.ui.liquidCenterAlpha(1.0f)
        assertTrue("弹窗底板薄雾上限 0.26", dialog <= 0.26f && dialog >= composer)
        // 液态 Tabs：凸透镜 uZoom 固定 1.38、spring 0.42
        assertEquals(1.38f, com.muyun.miao.core.ui.LiquidTabsTokens.LENS_ZOOM, 1e-6f)
        assertEquals(0.42f, com.muyun.miao.core.ui.LiquidTabsTokens.SPRING_DAMPING, 1e-6f)
        assertEquals(420f, com.muyun.miao.core.ui.LiquidTabsTokens.SPRING_STIFFNESS, 1e-6f)
    }

    @Test fun accessibility_settings_targets_fall_back_in_correct_order() {
        val targets = AccessibilitySettingsNavigator.targets("com.muyun.miao")
        assertEquals(
            listOf(
                "android.settings.ACCESSIBILITY_SETTINGS",
                "android.settings.ACCESSIBILITY_DETAILS_SETTINGS",
                "android.settings.SETTINGS",
            ),
            targets.map { it.action },
        )
        // 详情页候选携带本应用包名
        assertEquals("package:com.muyun.miao", targets[1].dataUri)
        // 包名为空时不生成详情页候选（避免无效 package:）但仍保留通用无障碍页与设置首页
        val emptyPkg = AccessibilitySettingsNavigator.targets("   ")
        assertEquals(2, emptyPkg.size)
        assertEquals("android.settings.ACCESSIBILITY_SETTINGS", emptyPkg.first().action)
    }
}
