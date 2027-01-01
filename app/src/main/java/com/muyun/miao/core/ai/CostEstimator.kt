package com.muyun.miao.core.ai

import com.muyun.miao.core.model.TurnCost
import com.muyun.miao.core.model.UsageRecord
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 单轮对话费用估算与金额格式化。
 * 计价口径为各服务商公开标价（每 100 万 tokens，人民币/美元），仅作估算提示，实际以账单为准。
 */
object CostEstimator {

    private data class Price(val inputPerM: Double, val outputPerM: Double, val currency: String)

    // 按模型名关键字匹配（小写 contains），从上到下先命中先用
    private val table: List<Pair<String, Price>> = listOf(
        "deepseek-reasoner" to Price(4.0, 16.0, "CNY"),
        "deepseek-chat" to Price(2.0, 8.0, "CNY"),
        "deepseek" to Price(2.0, 8.0, "CNY"),
        "gpt-4o-mini" to Price(0.15, 0.60, "USD"),
        "gpt-4o" to Price(2.5, 10.0, "USD"),
        "gpt-4.1-mini" to Price(0.4, 1.6, "USD"),
        "gpt-4.1" to Price(2.0, 8.0, "USD"),
        "o3-mini" to Price(1.1, 4.4, "USD"),
        "o4-mini" to Price(1.1, 4.4, "USD"),
        "haiku" to Price(0.8, 4.0, "USD"),
        "claude" to Price(3.0, 15.0, "USD"),
        "flash" to Price(0.15, 0.60, "USD"),
        "gemini" to Price(1.25, 10.0, "USD"),
        "moonshot" to Price(12.0, 12.0, "CNY"),
        "glm" to Price(0.5, 0.5, "CNY"),
        "qwen-plus" to Price(0.8, 2.0, "CNY"),
        "qwen" to Price(0.8, 2.0, "CNY"),
    )

    private val defaultPrice = Price(2.0, 8.0, "CNY")

    private fun priceFor(model: String): Price {
        val m = model.trim().lowercase(Locale.ROOT)
        return table.firstOrNull { (key, _) -> m.contains(key) }?.second ?: defaultPrice
    }

    /** 依据模型与 token 用量估算费用（返回币种与金额）；有 token 消耗时不会算出 0 元。 */
    fun estimate(model: String, inputTokens: Int, outputTokens: Int): Pair<Double, String> {
        val price = priceFor(model)
        val inTok = inputTokens.coerceAtLeast(0)
        val outTok = outputTokens.coerceAtLeast(0)
        var cost = (inTok * price.inputPerM + outTok * price.outputPerM) / 1_000_000.0
        var currency = price.currency
        if (cost <= 0.0 && (inTok > 0 || outTok > 0)) {
            // 价格表缺失/误配为 0 时回退默认价，避免「余额已扣却显示本轮 -¥0.00」
            cost = (inTok * defaultPrice.inputPerM + outTok * defaultPrice.outputPerM) / 1_000_000.0
            currency = defaultPrice.currency
        }
        return cost to currency
    }

    /** 没有任何 usage 字段时的兜底估算：约 1.6 字符 / token。 */
    fun estimateTokens(chars: Int): Int = (chars.coerceAtLeast(0) / 1.6).roundToInt()

    fun buildTurnCost(
        conversationId: Long,
        model: String,
        inputTokens: Int,
        outputTokens: Int,
    ): TurnCost {
        val (cost, currency) = estimate(model, inputTokens, outputTokens)
        return TurnCost(
            conversationId = conversationId,
            cost = cost,
            currency = currency,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            model = model,
            ts = System.currentTimeMillis(),
        )
    }

    /** 金额符号 + 自适应小数（小额展示 4 位，余额展示 2 位）。 */
    /** v0.4.0：金额统一人民币符号 + 两位小数（对齐 Aiqyll 余额展示）。 */
    fun formatCost(amount: Double, currency: String): String {
        val symbol = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
        return symbol + String.format(Locale.US, "%.2f", amount)
    }

    fun formatBalance(amount: Double, currency: String): String {
        val symbol = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
        return symbol + String.format(Locale.US, "%.2f", amount)
    }

    /** v0.4.0：统计当前软件当天（本地时区自然日）累计消耗金额（人民币口径）。 */
    fun todayCost(
        records: List<UsageRecord>,
        now: Long = System.currentTimeMillis(),
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): Double {
        if (records.isEmpty()) return 0.0
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return records.asSequence()
            .filter { java.time.Instant.ofEpochMilli(it.ts).atZone(zone).toLocalDate() == today }
            .filter { it.currency.isBlank() || it.currency.equals("CNY", ignoreCase = true) }
            .sumOf { it.cost }
    }
}
