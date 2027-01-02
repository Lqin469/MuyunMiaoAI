package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.ChatMessage

/**
 * v0.1.93：上下文滑动窗口与确定性摘要（控制 Token 消耗，且不破坏 Prompt Cache 前缀）。
 *
 * 策略：
 * - 只保留最近 [recentRounds] 轮完整对话（user/assistant/tool）；更早历史压缩为确定性摘要；
 * - v0.1.94（参考 Aiqyll 校准估算 + dsh-Go compact history）：按实际 usage 校准 token/字符比例，预算更保守；
 * - 当估算上下文达到窗口的 [TRIGGER_RATIO]（70%）或上一阶段任务已完成时触发摘要压缩；
 * - 摘要只保留关键决策、文件改动与用户目标，丢弃原始工具输出；
 * - 摘要从原始消息实时生成、绝不把旧摘要再次喂入摘要器（避免“对摘要再摘要”）；
 * - 摘要/知识等动态内容由调用方放在**最后一条用户消息**前（动态尾），稳定系统提示与历史保持在前以命中 Prompt Cache；
 * - 若压缩后仍超窗口，则继续收缩完整轮数，最终只保留摘要 + 最近 1 轮。
 */
/**
 * v0.4.6：单会话最近一次请求实际发送的上下文占用（压缩后的真实 payload，而非会话累计字数）。
 * 供开发工作台「上下文」与使用统计页展示，避免用整段历史（含已压缩掉的思考/工具输出）误报 100%。
 */
data class ContextUsage(
    val usedTokens: Int,
    val windowTokens: Int,
    val compressed: Boolean,
    val keptMessages: Int,
    val totalMessages: Int,
)

object ContextWindowPolicy {
    const val RECENT_ROUNDS = 4
    const val TRIGGER_RATIO = 0.70
    const val MAX_SUMMARY_CHARS = 1400
    const val DEFAULT_CONTEXT_TOKENS = 64_000

    data class Plan(
        /** 需要保留原文的消息（recent full turns）。 */
        val kept: List<ChatMessage>,
        /** 早期历史的确定性摘要；未触发压缩时为空字符串。 */
        val summary: String,
        /** 估算的保留字符数（含 system）。 */
        val estimatedChars: Int,
        /** 是否发生了压缩。 */
        val compressed: Boolean,
        /** v0.4.6：按校准比例换算的本轮实际占用 token 数（含 system + 摘要 + 保留消息）。 */
        val estimatedTokens: Int = 0,
        /** v0.4.6：模型上下文窗口（tokens）。 */
        val windowTokens: Int = 0,
    )

    private fun windowTokensOf(config: AiConfig): Int =
        config.contextTokens.takeIf { it > 0 } ?: DEFAULT_CONTEXT_TOKENS

    /** 估算一段文本的 token 数：未校准按 1.6 字符/token，校准后按真实 usage 比例。 */
    fun estimateTokensFor(chars: Int, tokenPerChar: Float = 0f): Int {
        if (chars <= 0) return 0
        return if (tokenPerChar > 0.05f) (chars * tokenPerChar).toInt() else (chars / 1.6f).toInt()
    }

    /**
     * 可用字符预算：默认 1 token ≈ 1.6 字符；拿到真实 usage 后按校准后的 token/字符比换算（更保守，避免超窗）。
     */
    private fun availableChars(config: AiConfig, systemChars: Int, tokenPerChar: Float = 0f): Int {
        val ctxTokens = config.contextTokens.takeIf { it > 0 } ?: DEFAULT_CONTEXT_TOKENS
        val inputCap = config.inputTokens.takeIf { it > 0 }?.coerceAtMost(ctxTokens) ?: ctxTokens
        val outReserve = config.maxTokens.coerceAtLeast(0).coerceAtMost(ctxTokens / 4)
        val tokens = (inputCap - outReserve).coerceAtLeast((ctxTokens / 5).coerceAtLeast(1024))
        val chars = if (tokenPerChar > 0.05f) {
            (tokens / tokenPerChar).toInt()
        } else {
            (tokens * 1.6).toInt()
        }
        return chars - systemChars.coerceAtLeast(0) - 512
    }

    /** v0.4.5：结构化摘要数据（便于增量合并，避免每次全量重算）。 */
    internal data class SummaryData(
        val goals: List<String> = emptyList(),
        val decisions: List<String> = emptyList(),
        val pending: List<String> = emptyList(),
        val errors: List<String> = emptyList(),
        val files: List<String> = emptyList(),
    )

    /** v0.4.5：滚动增量摘要缓存（同一会话复用已摘要前缀，只摘增量消息）。 */
    class SummaryCache {
        internal var boundaryId: Long = 0L
        internal var data: SummaryData = SummaryData()
    }

    private fun extractSummary(messages: List<ChatMessage>): SummaryData {
        if (messages.isEmpty()) return SummaryData()
        val userGoals = messages.asSequence()
            .filter { it.role == "user" && it.content.isNotBlank() }
            .map { it.content.lineSequence().firstOrNull().orEmpty().trim().take(90) }
            .filter { it.isNotBlank() }
            .toList().takeLast(4)
        val decisions = messages.asSequence()
            .filter { it.role == "assistant" && it.content.isNotBlank() && !it.error && !it.pending }
            .flatMap { it.content.lineSequence().asSequence() }
            .map { it.trim() }
            .filter { line ->
                line.length >= 6 && Regex("(决定|采用|结论|方案|完成|已修复|已构建|已生成|已写入|改造|保留|确认|实现)").containsMatchIn(line)
            }
            .map { it.take(110) }
            .toList().takeLast(6)
        val files = LinkedHashSet<String>()
        messages.forEach { m ->
            m.files.forEach { if (it.isNotBlank()) files.add(it.take(100)) }
            if (m.role == "tool" && m.toolDetail.isNotBlank()) {
                val detail = m.toolDetail.trim()
                if (Regex("[\\w./-]+\\.(kt|java|xml|gradle|kts|sh|js|ts|html|css|json|md|py|apk|dex)", RegexOption.IGNORE_CASE).containsMatchIn(detail)) {
                    files.add(detail.take(100))
                }
            }
        }
        val pendingItems = LinkedHashSet<String>()
        val errorLines = LinkedHashSet<String>()
        messages.forEach { m ->
            if (m.role == "assistant" && m.content.isNotBlank()) {
                m.content.lineSequence().map { it.trim() }.forEach { line ->
                    if (line.length in 4..120 && Regex("(待办|TODO|未完成|下一步|待确认|未解决|继续|尚未)").containsMatchIn(line)) {
                        pendingItems.add(line.take(100))
                    }
                }
            }
            if (m.role == "tool") {
                val text = m.content.ifBlank { m.toolDetail }
                val firstErr = text.lineSequence().map { it.trim() }.firstOrNull {
                    it.isNotBlank() && Regex("(失败|错误|不存在|不可读|异常|error|failed)", RegexOption.IGNORE_CASE).containsMatchIn(it)
                }
                if (!firstErr.isNullOrBlank()) errorLines.add(firstErr.take(90))
            }
        }
        return SummaryData(
            goals = userGoals,
            decisions = decisions,
            pending = pendingItems.toList(),
            errors = errorLines.toList(),
            files = files.toList(),
        )
    }

    private fun mergeSummary(a: SummaryData, b: SummaryData): SummaryData = SummaryData(
        goals = (a.goals + b.goals).distinct().takeLast(4),
        decisions = (a.decisions + b.decisions).distinct().takeLast(6),
        pending = (a.pending + b.pending).distinct().takeLast(4),
        errors = (a.errors + b.errors).distinct().takeLast(3),
        files = (a.files + b.files).distinct().takeLast(12),
    )

    private fun renderSummary(d: SummaryData): String {
        val sb = StringBuilder("【早期上下文摘要（系统确定性生成；仅保留目标/决策/待办/报错/文件，原始工具输出已丢弃）】")
        if (d.goals.isNotEmpty()) sb.append("\n- 近期目标：").append(d.goals.joinToString("；"))
        if (d.decisions.isNotEmpty()) sb.append("\n- 关键决策/结果：").append(d.decisions.joinToString("；"))
        if (d.pending.isNotEmpty()) sb.append("\n- 未完成/待办：").append(d.pending.joinToString("；"))
        if (d.errors.isNotEmpty()) sb.append("\n- 最近报错：").append(d.errors.joinToString("；"))
        if (d.files.isNotEmpty()) sb.append("\n- 涉及文件：").append(d.files.joinToString("、"))
        val out = sb.toString().trim()
        return if (out.length > MAX_SUMMARY_CHARS) out.take(MAX_SUMMARY_CHARS) + "…" else out
    }

    private fun summarizeOld(messages: List<ChatMessage>, cache: SummaryCache? = null): String {
        if (messages.isEmpty()) return ""
        if (cache != null && cache.boundaryId > 0L) {
            val lastId = messages.last().id
            if (lastId == cache.boundaryId) return renderSummary(cache.data)
            // v0.5.6（Bug B4）：增量摘要改为按「锚点消息在列表中的位置」取其后增量，不再用 id 大小比较——
            // 会话恢复/合并后消息 id 可能不严格单调（新消息 id 更小），旧 `it.id > boundaryId` 会漏摘增量。
            // 锚点消息已不在列表（历史被裁剪/重写）时回退全量重摘并重置缓存。
            val anchorIdx = messages.indexOfLast { it.id == cache.boundaryId }
            if (anchorIdx >= 0 && anchorIdx < messages.size - 1) {
                val delta = messages.subList(anchorIdx + 1, messages.size)
                val merged = mergeSummary(cache.data, extractSummary(delta))
                cache.data = merged
                cache.boundaryId = lastId
                return renderSummary(merged)
            }
        }
        val data = extractSummary(messages)
        if (cache != null) {
            cache.data = data
            cache.boundaryId = messages.last().id
        }
        return renderSummary(data)
    }

    private fun looksCompletedStage(msg: ChatMessage): Boolean {
        if (msg.role != "assistant" || msg.pending || msg.error) return false
        val t = msg.content
        if (t.isBlank()) return false
        return Regex("(全部完成|已完成|已交付|已构建|BUILD SUCCESSFUL|任务完成|已修复完成)").containsMatchIn(t)
    }

    private fun recentStartIndex(messages: List<ChatMessage>, rounds: Int): Int {
        var seen = 0
        for (i in messages.indices.reversed()) {
            if (messages[i].role == "user" && messages[i].content.isNotBlank()) {
                seen++
                if (seen >= rounds) return i
            }
        }
        return 0
    }

    // v0.4.1：实际回放给模型的是 toolModelResult/toolResultJson（通常比截断后的 content 更长），
    // 旧实现只按 content 估算导致真实上下文被低估、超窗后被服务端截断或断流而误报「未完整生成」
    private fun charsOf(messages: List<ChatMessage>): Int = messages.sumOf { it.chars() }

    private fun ChatMessage.chars(): Int =
        content.length + reasoning.length +
            maxOf(toolModelResult.length, toolResultJson.length, toolOutput.length) + 16

    /**
     * 生成压缩计划。注意 summary 不参与后续压缩输入（只读取原始历史消息）。
     */
    fun plan(
        messages: List<ChatMessage>,
        systemChars: Int,
        config: AiConfig,
        recentRounds: Int = RECENT_ROUNDS,
        tokenPerChar: Float = 0f,
        /** v0.4.1：服务端报上下文超限后强制激进压缩（仅留最近 1 轮 + 强摘要），用于自动恢复重试。 */
        aggressive: Boolean = false,
        /** v0.4.5：滚动增量摘要缓存（同会话传入同一实例复用已摘要前缀）。 */
        summaryCache: SummaryCache? = null,
    ): Plan {
        if (messages.isEmpty()) return Plan(emptyList(), "", systemChars, false, 0, windowTokensOf(config))
        val windowTokens = windowTokensOf(config)
        fun result(kept: List<ChatMessage>, summary: String, est: Int, compressed: Boolean): Plan =
            Plan(kept, summary, est, compressed, estimateTokensFor(est, tokenPerChar), windowTokens)
        val effRounds = if (aggressive) 1 else recentRounds
        val budget = availableChars(config, systemChars, tokenPerChar).coerceAtLeast(4096) *
            (if (aggressive) 0.55 else 1.0)
        val totalChars = systemChars + charsOf(messages)
        val oldBoundary = recentStartIndex(messages, effRounds)
        val oldMessages = if (oldBoundary > 0) messages.subList(0, oldBoundary) else emptyList()

        // v0.1.93：阶段任务完成后（最后一条完成态助手消息之后开始了新的用户请求）→ 立即切换新上下文：
        // 旧阶段只保留确定性摘要（决策/文件改动），新阶段消息完整保留，避免下一阶段继续重发旧工具输出。
        val lastUserIdx = messages.indexOfLast { it.role == "user" && it.content.isNotBlank() }
        val completedBeforeTurn = if (lastUserIdx > 0) {
            messages.subList(0, lastUserIdx).indexOfLast { looksCompletedStage(it) }
        } else -1
        if (completedBeforeTurn >= 0) {
            val oldStage = messages.subList(0, completedBeforeTurn + 1)
            val newStage = messages.subList(completedBeforeTurn + 1, messages.size)
            val newEst = systemChars + charsOf(newStage)
            if (newEst <= budget * TRIGGER_RATIO) {
                val stageSummary = summarizeOld(oldStage, summaryCache)
                return result(newStage, stageSummary, newEst + stageSummary.length, true)
            }
        }

        // 触发条件：达到窗口 70%、较早窗口里存在已完成阶段，或服务端已报上下文超限（aggressive）。
        // v0.4.6：不再要求 oldMessages 非空——单个用户轮内连续几十次工具调用同样会撑爆窗口，必须照样裁剪。
        val completedBoundary = oldMessages.isNotEmpty() && oldMessages.any { looksCompletedStage(it) }
        val shouldCompress = aggressive || completedBoundary || totalChars > budget * TRIGGER_RATIO
        if (!shouldCompress) {
            return result(messages, "", totalChars, false)
        }
        val summary = summarizeOld(oldMessages, summaryCache)
        // 逐步收缩完整轮数，避免再次对摘要摘要（摘要始终来自 oldMessages 原文）
        var rounds = effRounds
        var kept = messages.subList(oldBoundary, messages.size)
        while (rounds > 1) {
            val est = systemChars + summary.length + charsOf(kept)
            if (est <= budget * 0.92) break
            rounds = (rounds / 2).coerceAtLeast(1)
            val newStart = recentStartIndex(messages, rounds)
            kept = messages.subList(newStart, messages.size)
        }
        val finalSummary = if (rounds < effRounds) summarizeOld(messages.subList(0, messages.size - kept.size), null) else summary
        val finalKept = charBudgetTrim(kept, (budget * 0.92).toInt() - systemChars - finalSummary.length)
        val est = systemChars + finalSummary.length + charsOf(finalKept)
        return result(finalKept, finalSummary, est, true)
    }

    /** 极端超长消息兜底：保留最近消息，超长单条按剩余预算裁剪（仍保留最新用户意图）。 */
    private fun charBudgetTrim(messages: List<ChatMessage>, budget: Int): List<ChatMessage> {
        // v0.4.8（Bug B2）：预算耗尽时不再整条塞入 takeLast(2) 绕过预算，改为保留最近 1 条并裁剪到最小预算内
        if (budget <= 0) {
            val last = messages.lastOrNull() ?: return emptyList()
            return listOf(clipMessage(last, 512))
        }
        var used = 0
        val out = ArrayList<ChatMessage>()
        for (m in messages.asReversed()) {
            val len = m.chars() + 16
            if (used + len <= budget) {
                out.add(m)
                used += len
                continue
            }
            // v0.4.6：最新一条自身就超出预算时按剩余预算裁剪大字段，而不是整条塞进去导致超窗
            if (out.isEmpty()) out.add(clipMessage(m, budget - 16))
            break
        }
        out.reverse()
        return if (out.isEmpty()) messages.takeLast(2) else out
    }

    private fun clipText(text: String, max: Int): String {
        if (text.length <= max) return text
        if (max <= 0) return ""
        val marker = "…（已截断 ${text.length - max} 字符）…"
        if (max <= marker.length + 8) return text.take(max)
        val head = (max - marker.length) * 2 / 3
        val tail = max - marker.length - head
        return text.take(head) + marker + (if (tail > 0) text.takeLast(tail) else "")
    }

    /** 按比例裁剪单条消息的正文 / 思考 / 工具回放文本，保证 chars() 不超过 maxChars。 */
    private fun clipMessage(m: ChatMessage, maxChars: Int): ChatMessage {
        val budget = (maxChars - 16).coerceAtLeast(64)
        val toolLen = maxOf(m.toolModelResult.length, m.toolResultJson.length, m.toolOutput.length)
        val total = m.content.length + m.reasoning.length + toolLen
        if (total <= budget) return m
        // v0.5.0（Bug B3）：严格按总预算分配（旧实现每字段保底 24 字符，裁剪后仍可能超出 maxChars）。
        // 分配额一旦给出即从 remain 扣减，保证 cCap + rCap + tCap <= budget，即 chars() <= maxChars。
        var remain = budget
        fun capOf(n: Int): Int {
            if (n <= 0 || remain <= 0) return 0
            val cap = ((n.toLong() * budget) / total).toInt().coerceAtMost(n).coerceAtMost(remain)
            remain -= cap
            return cap
        }
        val cCap = capOf(m.content.length)
        val rCap = capOf(m.reasoning.length)
        val tCap = capOf(toolLen)
        return m.copy(
            content = clipText(m.content, cCap),
            reasoning = clipText(m.reasoning, rCap),
            toolModelResult = clipText(m.toolModelResult, tCap),
            toolResultJson = clipText(m.toolResultJson, tCap),
            toolOutput = clipText(m.toolOutput, tCap),
        )
    }
}
