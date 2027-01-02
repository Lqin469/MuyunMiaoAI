package com.muyun.miao.core.ai

import com.muyun.miao.core.model.TurnCost
import com.muyun.miao.core.model.UsageRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 单轮对话费用估算与金额格式化。
 * 计价口径为各服务商公开标价（每 100 万 tokens，人民币/美元），仅作估算提示，实际以账单为准。
 *
 * v0.5.3（修复「14 元用了 7 元却显示今日消耗 28」）：
 * - 旧实现把所有输入 token 按缓存未命中价计费、且输出按旧高价计费，忽略了「缓存命中」价格（DeepSeek 命中价
 *   仅为未命中的 1/50~1/20，截图命中率 93%）与 DeepSeek 空闲时段半价 → 实际 7 元被算成 28 元；
 * - 现按官方计价（deepseek-flash：缓存命中 0.04 元 / 未命中 2 元 / 输出 8 元，空闲时段半价）分项计算：
 *   `missTokens * inputMiss + cachedTokens * inputHit + output * outputPrice`；
 * - 价格来源：DeepSeek API 文档「模型 & 价格」（2027-01-02 核实，以官方最新文档为准）。
 */
object CostEstimator {

    /**
     * @param inputPerM 缓存未命中输入价（高峰时段价）
     * @param outputPerM 输出价（高峰时段价）
     * @param cachedInputPerM 缓存命中输入价（< 0 表示未配置，按未命中价的 10% 估算）
     * @param offPeakHalf 空闲时段（高峰之外）三项价格减半（DeepSeek V4 系列规则）
     */
    private data class Price(
        val inputPerM: Double,
        val outputPerM: Double,
        val currency: String,
        val cachedInputPerM: Double = -1.0,
        val offPeakHalf: Boolean = false,
    )

    // 按模型名关键字匹配（小写 contains），从上到下先命中先用；具体型号在前、泛化关键字在后
    private val table: List<Pair<String, Price>> = listOf(
        // DeepSeek V4 系列（官方「模型 & 价格」：高峰价为下表，空闲时段半价）
        "deepseek-flash" to Price(2.0, 8.0, "CNY", cachedInputPerM = 0.04, offPeakHalf = true),
        "deepseek-v4-flash" to Price(2.0, 8.0, "CNY", cachedInputPerM = 0.04, offPeakHalf = true),
        "deepseek-v4-pro" to Price(9.0, 27.0, "CNY", cachedInputPerM = 0.30, offPeakHalf = true),
        "deepseek-reasoner" to Price(4.0, 16.0, "CNY", cachedInputPerM = 1.0),
        "deepseek-chat" to Price(2.0, 8.0, "CNY", cachedInputPerM = 0.2),
        "deepseek" to Price(2.0, 8.0, "CNY", cachedInputPerM = 0.04, offPeakHalf = true),
        "gpt-4o-mini" to Price(0.15, 0.60, "USD", cachedInputPerM = 0.075),
        "gpt-4o" to Price(2.5, 10.0, "USD", cachedInputPerM = 1.25),
        "gpt-4.1-mini" to Price(0.4, 1.6, "USD", cachedInputPerM = 0.1),
        "gpt-4.1" to Price(2.0, 8.0, "USD", cachedInputPerM = 0.5),
        "o3-mini" to Price(1.1, 4.4, "USD", cachedInputPerM = 0.55),
        "o4-mini" to Price(1.1, 4.4, "USD", cachedInputPerM = 0.275),
        "haiku" to Price(0.8, 4.0, "USD", cachedInputPerM = 0.08),
        "claude" to Price(3.0, 15.0, "USD", cachedInputPerM = 0.3),
        "flash" to Price(0.15, 0.60, "USD", cachedInputPerM = 0.0375),
        "gemini" to Price(1.25, 10.0, "USD", cachedInputPerM = 0.31),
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

    /**
     * DeepSeek 高峰时段判定（北京时间，周一至周五 9:00–12:00、14:00–18:00；周末/其余时段为空闲半价；
     * 法定节假日官方另有规则，此处按周末近似，以官方最新文档为准）。
     */
    fun isPeakTime(atMillis: Long, zone: ZoneId = ZoneId.of("Asia/Shanghai")): Boolean {
        val z = Instant.ofEpochMilli(atMillis).atZone(zone)
        val dow = z.dayOfWeek
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false
        val minutes = z.hour * 60 + z.minute
        return minutes in 9 * 60 until 12 * 60 || minutes in 14 * 60 until 18 * 60
    }

    /** 依据模型、token 用量与缓存命中 token 估算费用（高峰/空闲时段自动套价）；有消耗时不会算出 0 元。 */
    fun estimate(
        model: String,
        inputTokens: Int,
        outputTokens: Int,
        cachedTokens: Int = 0,
        atMillis: Long = System.currentTimeMillis(),
    ): Pair<Double, String> {
        val price = priceFor(model)
        val inTok = inputTokens.coerceAtLeast(0)
        val outTok = outputTokens.coerceAtLeast(0)
        val hitTok = cachedTokens.coerceIn(0, inTok)
        val missTok = inTok - hitTok
        val hitPrice = if (price.cachedInputPerM >= 0.0) price.cachedInputPerM else price.inputPerM * 0.1
        val factor = if (price.offPeakHalf && !isPeakTime(atMillis)) 0.5 else 1.0
        var cost = (missTok * price.inputPerM + hitTok * hitPrice + outTok * price.outputPerM) * factor / 1_000_000.0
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
        cachedTokens: Int = 0,
        atMillis: Long = System.currentTimeMillis(),
    ): TurnCost {
        val (cost, currency) = estimate(model, inputTokens, outputTokens, cachedTokens, atMillis)
        return TurnCost(
            conversationId = conversationId,
            cost = cost,
            currency = currency,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            model = model,
            ts = System.currentTimeMillis(),
            cachedTokens = cachedTokens,
        )
    }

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
        zone: ZoneId = ZoneId.systemDefault(),
    ): Double {
        if (records.isEmpty()) return 0.0
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return records.asSequence()
            .filter { Instant.ofEpochMilli(it.ts).atZone(zone).toLocalDate() == today }
            .filter { it.currency.isBlank() || it.currency.equals("CNY", ignoreCase = true) }
            .sumOf { it.cost }
    }
}
