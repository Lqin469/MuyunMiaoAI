package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.93：上下文滑动窗口 / 摘要压缩 / 阶段切换新上下文。 */
class ContextWindowPolicyTest {
    private fun user(id: Long, text: String) = ChatMessage(id = id, role = "user", content = text)
    private fun assistant(id: Long, text: String, error: Boolean = false) =
        ChatMessage(id = id, role = "assistant", content = text, error = error)
    private fun tool(id: Long, text: String, files: List<String> = emptyList()) =
        ChatMessage(id = id, role = "tool", content = text, toolName = "read_file", toolDetail = files.firstOrNull().orEmpty(), files = files)

    @Test
    fun shortConversationIsNotCompressed() {
        val msgs = listOf(user(1, "你好"), assistant(2, "你好呀"))
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 500, config = AiConfig(contextTokens = 64_000))
        assertFalse(plan.compressed)
        assertEquals(msgs, plan.kept)
        assertEquals("", plan.summary)
    }

    @Test
    fun manyRoundsKeepRecentSixAndSummarizeOld() {
        val msgs = mutableListOf<ChatMessage>()
        var id = 1L
        for (i in 1..12) {
            msgs += user(id++, "第${i}轮目标：修复页面样式")
            msgs += tool(id++, "原始工具输出 " + "x".repeat(500), files = listOf("应用/Demo/page$i.html"))
            msgs += assistant(id++, if (i == 3) "已修复完成，结论：保留现有布局" else "第${i}轮说明")
        }
        // 给一个小窗口迫使触发 70% 压缩
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 2000, config = AiConfig(contextTokens = 8_000, maxTokens = 2048))
        assertTrue(plan.compressed)
        assertTrue(plan.summary.contains("早期上下文摘要"))
        assertTrue(plan.summary.contains("第1轮目标") || plan.summary.contains("涉及文件"))
        assertFalse(plan.summary.contains("原始工具输出 xxxx"))
        // 最近一轮必须完整保留
        assertTrue(plan.kept.any { it.content.contains("第12轮说明") })
        assertTrue(plan.kept.size < msgs.size)
    }

    @Test
    fun completedStageSwitchesNewContextKeepingSummary() {
        val msgs = listOf(
            user(1, "开发一个记事本页面"),
            tool(2, "写入大量原始日志 " + "z".repeat(2000), files = listOf("应用/记事本/index.html")),
            assistant(3, "全部完成，已交付应用/记事本/index.html"),
            user(4, "再帮我改一下标题颜色"),
        )
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 500, config = AiConfig(contextTokens = 64_000))
        assertTrue(plan.compressed)
        assertTrue(plan.summary.contains("应用/记事本/index.html"))
        assertFalse(plan.summary.contains("zzzzzz"))
        assertEquals(listOf("再帮我改一下标题颜色"), plan.kept.map { it.content })
    }

    @Test
    fun calibratedTokenRatioShrinksBudget() {
        val msgs = (1..5).flatMap { i ->
            listOf(user(i * 10L, "第${i}轮需求"), assistant(i * 10L + 1, "说明 " + "x".repeat(1200)))
        }
        // 未校准（1.6 字符/token）时窗口足够；校准为 1 字符/token 后触发压缩
        val loose = ContextWindowPolicy.plan(msgs, systemChars = 200, config = AiConfig(contextTokens = 8_000, maxTokens = 1024), tokenPerChar = 0f)
        val tight = ContextWindowPolicy.plan(msgs, systemChars = 200, config = AiConfig(contextTokens = 8_000, maxTokens = 1024), tokenPerChar = 1.0f)
        assertFalse(loose.compressed)
        assertTrue(tight.compressed)
        assertTrue(ContextWindowPolicy.estimateTokensFor(1600, 1.0f) == 1600)
    }

    @Test
    fun toolReplayPayloadCountsTowardBudget() {
        // v0.4.1：真实回放的是 toolModelResult/toolResultJson，旧实现只按 content 估算会低估上下文
        val bigModelText = "模型投影工具结果 " + "y".repeat(9000)
        val msgs = mutableListOf<ChatMessage>()
        var id = 1L
        for (round in 1..5) {
            msgs += user(id++, "第${round}轮：检查项目")
            if (round == 1) {
                msgs += ChatMessage(
                    id = id++, role = "tool", content = "短内容", toolName = "read_file",
                    toolCallId = "c1", toolModelResult = bigModelText, toolResultJson = bigModelText,
                )
            }
            msgs += assistant(id++, "第${round}轮说明")
        }
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 500, config = AiConfig(contextTokens = 8_000, maxTokens = 1024))
        assertTrue(plan.compressed)
        // 大体积工具投影文本被折叠/压缩，不再完整进入后续请求
        assertFalse(plan.kept.any { it.toolModelResult.length > 500 })
    }

    @Test
    fun aggressivePlanKeepsOnlyLatestRoundForOverflowRecovery() {
        val msgs = mutableListOf<ChatMessage>()
        var id = 1L
        for (i in 1..6) {
            msgs += user(id++, "第${i}轮")
            msgs += assistant(id++, "第${i}轮结果：已处理")
        }
        val aggressive = ContextWindowPolicy.plan(
            msgs, systemChars = 500,
            config = AiConfig(contextTokens = 64_000),
            aggressive = true,
        )
        assertTrue(aggressive.compressed)
        // 仅保留最近 1 轮（最后一条用户消息起）
        assertTrue(aggressive.kept.all { it.content.contains("第6轮") || it.role == "assistant" && it.content.contains("第6轮") })
        assertTrue(aggressive.kept.size <= 2)
        assertTrue(aggressive.summary.contains("第1轮") || aggressive.summary.contains("早期上下文摘要"))
        // 未超限 + 非 aggressive 时仍不压缩（回归）
        val normal = ContextWindowPolicy.plan(msgs, systemChars = 500, config = AiConfig(contextTokens = 64_000))
        assertFalse(normal.compressed)
    }

    @Test
    fun singleLongTurnOverBudgetStillCompresses() {
        // v0.4.6：单个用户轮内连续几十次工具调用（oldMessages 为空）也必须触发压缩，旧实现直接跳过
        val msgs = mutableListOf<ChatMessage>()
        var id = 1L
        msgs += user(id++, "实现一个带联网功能的射击游戏")
        for (round in 1..30) {
            msgs += ChatMessage(
                id = id++, role = "assistant", content = "", reasoning = "思考 $round " + "r".repeat(2000),
            )
            msgs += ChatMessage(
                id = id++, role = "tool", content = "工具输出 $round " + "t".repeat(3000),
                toolName = "read_file", toolCallId = "c$round",
            )
        }
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 1000, config = AiConfig(contextTokens = 16_000, maxTokens = 2048))
        assertTrue(plan.compressed)
        assertEquals(16_000, plan.windowTokens)
        assertTrue(plan.estimatedTokens in 1 until 16_000)
        assertTrue(plan.kept.size < msgs.size)
        // 实际保留字符数压到预算内（约 0.92 * 可用字符）
        assertTrue(plan.estimatedChars < 21_000)
    }

    @Test
    fun oversizedNewestMessageIsClippedInsteadOfKeptWhole() {
        // v0.4.6：最新一条自身超预算时按剩余预算裁剪大字段，不再整条塞入导致超窗
        val msgs = listOf(
            user(1, "读取大文件"),
            assistant(2, "已执行"),
            user(3, "继续"),
            ChatMessage(
                id = 4, role = "tool", content = "超长工具结果 " + "x".repeat(50_000),
                toolName = "read_file", toolCallId = "c1",
            ),
        )
        val plan = ContextWindowPolicy.plan(msgs, systemChars = 500, config = AiConfig(contextTokens = 4_000, maxTokens = 512))
        assertTrue(plan.compressed)
        val big = plan.kept.last()
        assertTrue(big.content.length < 20_000)
        assertTrue(big.content.contains("已截断"))
        assertTrue(plan.estimatedTokens < 4_000)
    }

    @Test
    fun summaryCacheReusesPrefixAndMergesNewOldMessages() {
        fun rounds(n: Int): List<ChatMessage> {
            val out = mutableListOf<ChatMessage>()
            var id = 1L
            for (i in 1..n) {
                out += user(id++, "第${i}轮目标：开发 A$i")
                out += tool(id++, "原始输出 x", files = listOf("应用/A$i.kt"))
                out += assistant(id++, "第${i}轮说明，已生成 应用/A$i.kt")
            }
            return out
        }
        val cache = ContextWindowPolicy.SummaryCache()
        val cfg = AiConfig(contextTokens = 2_000, maxTokens = 512)
        val p1 = ContextWindowPolicy.plan(rounds(6), systemChars = 2500, config = cfg, summaryCache = cache)
        assertTrue(p1.compressed)
        assertTrue(p1.summary.contains("应用/A1.kt"))
        assertFalse(p1.summary.contains("应用/A3.kt"))
        // 追加两轮后旧消息扩展到第 1..3 轮：缓存前缀保留 A1，只合并增量（A2/A3）
        val p2 = ContextWindowPolicy.plan(rounds(8), systemChars = 2500, config = cfg, summaryCache = cache)
        assertTrue(p2.compressed)
        assertTrue(p2.summary.contains("应用/A1.kt"))
        assertTrue(p2.summary.contains("应用/A3.kt"))
    }

    @Test fun exhaustedBudgetStillClipsInsteadOfBypassingBudget() {
        // v0.4.8（Bug B2）：预算耗尽时保留最近 1 条并裁剪，不再整条塞入 2 条超长消息绕过预算
        val big = "x".repeat(50_000)
        val msgs = listOf(
            ChatMessage(id = 1, role = "user", content = big),
            ChatMessage(id = 2, role = "assistant", content = big),
        )
        val cfg = AiConfig(contextTokens = 1024, maxTokens = 128)
        val p = ContextWindowPolicy.plan(msgs, systemChars = 5_000, config = cfg, aggressive = true)
        assertTrue(p.compressed)
        assertEquals(1, p.kept.size)
        assertTrue("裁剪后单条应远小于原始 50k：${p.kept[0].content.length}", p.kept[0].content.length < 2_000)
    }

    @Test fun clipMessage_respects_total_budget_strictly() {
        // v0.5.0（Bug B3）：三字段都超长时，裁剪后 chars() 不得超过预算（旧实现每字段保底 24 字符会溢出）
        val big = "y".repeat(80_000)
        val msgs = listOf(
            ChatMessage(id = 1, role = "user", content = "继续"),
            ChatMessage(id = 2, role = "assistant", content = big, reasoning = big, toolOutput = big),
        )
        val cfg = AiConfig(contextTokens = 1024, maxTokens = 128)
        val p = ContextWindowPolicy.plan(msgs, systemChars = 2_000, config = cfg, aggressive = true)
        assertTrue(p.compressed)
        // 被裁剪后的消息总字符应落在窗口量级（远小于原始 240k），且三个字段合计不超过预算允许范围
        val clipped = p.kept.last()
        val total = clipped.content.length + clipped.reasoning.length + maxOf(clipped.toolOutput.length, clipped.toolModelResult.length, clipped.toolResultJson.length)
        assertTrue("裁剪后 total=$total 仍超出预算范围", total <= 2_200)
    }


    @Test fun summaryCache_incremental_uses_position_anchor_for_non_monotonic_ids() {
        // v0.5.6（Bug B4）：会话恢复后消息 id 可能不严格单调；增量摘要按锚点位置取后续消息，
        // 旧实现 `id > boundaryId` 会漏掉 id 更小的新消息。
        fun round(uid: Long, tag: String): List<ChatMessage> = listOf(
            user(uid, "第 $tag 轮目标：开发 A$tag"),
            ChatMessage(id = uid + 1, role = "tool", content = "原始输出 x", toolName = "read_file", files = listOf("应用/A$tag.kt")),
            assistant(uid + 2, "第 $tag 轮说明，已生成 应用/A$tag.kt"),
        )
        val r1 = round(100, "1")
        val r2 = round(200, "2")
        // 第 3 轮 id（50..52）小于前两轮的边界 id（202），模拟恢复/合并后的非单调 id
        val r3 = round(50, "3")
        val r4 = round(300, "4")
        val r5 = round(400, "5")
        val r6 = round(500, "6")
        val r7 = round(600, "7")
        val r8 = round(700, "8")
        val cache = ContextWindowPolicy.SummaryCache()
        val cfg = AiConfig(contextTokens = 2_000, maxTokens = 512)
        val p1 = ContextWindowPolicy.plan(r1 + r2 + r3 + r4 + r5 + r6, systemChars = 2500, config = cfg, summaryCache = cache)
        assertTrue(p1.compressed)
        assertTrue(p1.summary.contains("应用/A1.kt"))
        assertFalse(p1.summary.contains("应用/A3.kt"))
        assertEquals(202L, cache.boundaryId)
        // 增加两轮后旧消息扩展到第 1..4 轮：增量必须包含非单调 id 的第 3 轮
        val p2 = ContextWindowPolicy.plan(r1 + r2 + r3 + r4 + r5 + r6 + r7 + r8, systemChars = 2500, config = cfg, summaryCache = cache)
        assertTrue(p2.compressed)
        assertTrue("缓存应保留前缀 A1", p2.summary.contains("应用/A1.kt"))
        assertTrue("增量应包含非单调 id 的 A3（不能按 id 大小比较漏摘）", p2.summary.contains("应用/A3.kt"))
        assertTrue(p2.summary.contains("应用/A4.kt"))
        // 锚点丢失（历史被重写）→ 回退全量重摘，仍能拿到新历史
        val rewritten = round(900, "9") + round(901, "10") + r5 + r6 + r7 + r8
        val p3 = ContextWindowPolicy.plan(rewritten, systemChars = 2500, config = cfg, summaryCache = cache)
        assertTrue(p3.compressed)
        assertTrue(p3.summary.contains("应用/A9.kt"))
        assertTrue(p3.summary.contains("应用/A10.kt"))
    }
}