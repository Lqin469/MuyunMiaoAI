package com.muyun.miao.core.ai

import com.muyun.miao.core.model.UsageRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** v0.4.0：金额统一两位小数、今日累计消耗、网络错误分类与退避。 */
class CostAndRecoveryTest {
    @Test fun amountAlwaysUsesTwoDecimalsWithYuanSign() {
        assertEquals("¥0.00", CostEstimator.formatCost(0.0, "CNY"))
        assertEquals("¥0.01", CostEstimator.formatCost(0.0123, "CNY"))
        assertEquals("¥12.35", CostEstimator.formatBalance(12.345, "CNY"))
        assertEquals("$0.50", CostEstimator.formatCost(0.5, "USD"))
    }

    @Test fun todayCostCountsOnlyCurrentLocalDayAndCny() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = java.time.LocalDate.of(2027, 1, 1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val yesterday = now - 24L * 3600 * 1000
        val records = listOf(
            UsageRecord(id = 1, ts = now - 3_600_000, cost = 0.30, currency = "CNY"),
            UsageRecord(id = 2, ts = now - 60_000, cost = 0.45, currency = "CNY"),
            UsageRecord(id = 3, ts = yesterday, cost = 9.99, currency = "CNY"),
            UsageRecord(id = 4, ts = now - 1000, cost = 2.0, currency = "USD"),
        )
        assertEquals(0.75, CostEstimator.todayCost(records, now, zone), 0.0001)
    }

    @Test fun retryableAndFatalErrorsAreClassified() {
        assertTrue(StreamRecovery.isRetryable("流式传输中断：未收到结束标记"))
        assertTrue(StreamRecovery.isRetryable("网络异常"))
        assertTrue(StreamRecovery.isRetryable("服务端错误 502"))
        assertTrue(StreamRecovery.isRetryable("请求超时"))
        assertFalse(StreamRecovery.isRetryable("鉴权失败 401"))
        assertFalse(StreamRecovery.isRetryable("余额不足 402"))
        assertFalse(StreamRecovery.isRetryable("参数错误 400"))
        assertFalse(StreamRecovery.isRetryable("模型不存在 404"))
        assertTrue(StreamRecovery.isFatal("余额不足"))
        assertFalse(StreamRecovery.isFatal("网络断开"))
    }

    @Test fun statusCodesMatchAtWordBoundaryOnly() {
        // v0.4.8（Bug B1）：含 400/401/404 片段的数字不再被误判为不可重试
        assertTrue(StreamRecovery.isFatal("HTTP 401 Unauthorized"))
        assertTrue(StreamRecovery.isFatal("模型不存在 404"))
        assertFalse(StreamRecovery.isFatal("request code 14040 happened"))
        assertFalse(StreamRecovery.isFatal("task id 40400 retry"))
        assertTrue(StreamRecovery.isRetryable("code 14040 连接中断"))
    }

    @Test fun retryStatusCodesMatchAtWordBoundaryOnly() {
        // v0.5.2（B28）：重试侧数字码（429/500/502/503/504）同样词边界匹配
        assertTrue(StreamRecovery.isRetryable("HTTP 500 Internal Server Error"))
        assertTrue(StreamRecovery.isRetryable("rate limited 429"))
        assertTrue(StreamRecovery.isRetryable("HTTP 502 Bad Gateway"))
        assertFalse("15000 含 500 片段不应误判可重试", StreamRecovery.isRetryable("processed 15000 items"))
        assertFalse("14290 含 429 片段不应误判可重试", StreamRecovery.isRetryable("row 14290 skipped"))
        // 非数字码且无关键词 → 不可重试（如实呈现错误）
        assertFalse(StreamRecovery.isRetryable("completely unknown error"))
    }

    @Test fun backoffGrowsExponentiallyAndCaps() {
        assertEquals(400L, StreamRecovery.backoffMs(1))
        assertEquals(800L, StreamRecovery.backoffMs(2))
        assertEquals(1600L, StreamRecovery.backoffMs(3))
        assertEquals(12_000L, StreamRecovery.backoffMs(20))
    }

    @Test fun contextOverflowIsDetectedAndNotBlindlyRetried() {
        assertTrue(StreamRecovery.isContextOverflow("This model's maximum context length is 65536 tokens"))
        assertTrue(StreamRecovery.isContextOverflow("400 context_length_exceeded"))
        assertTrue(StreamRecovery.isContextOverflow("输入超出上下文窗口，请减少内容"))
        assertFalse(StreamRecovery.isRetryable("maximum context length exceeded"))
        assertFalse(StreamRecovery.isContextOverflow("网络连接重置"))
    }


    @Test fun deepseekCostUsesCacheHitPriceAndOffPeakDiscount() {
        // v0.5.3：修复「14 元用了 7 元却显示今日已耗 28」—— 旧计价忽略缓存命中价（命中价仅为未命中的 1/50）
        // 且未套用 DeepSeek 空闲时段半价，导致高缓存命中场景 4~6 倍高估。
        val tz = ZoneId.of("Asia/Shanghai")
        val offPeak = java.time.LocalDate.of(2027, 1, 2).atTime(8, 30).atZone(tz).toInstant().toEpochMilli()  // 周六 08:30 空闲
        val peak = java.time.LocalDate.of(2027, 1, 4).atTime(10, 0).atZone(tz).toInstant().toEpochMilli()     // 周一 10:00 高峰
        assertFalse(CostEstimator.isPeakTime(offPeak, tz))
        assertTrue(CostEstimator.isPeakTime(peak, tz))

        // deepseek-flash 高峰：缓存命中 0.04 / 未命中 2 / 输出 8（元/百万 tokens）
        val (offCost, offCur) = CostEstimator.estimate(
            "deepseek-flash", 1_000_000, 100_000, cachedTokens = 930_000, atMillis = offPeak,
        )
        assertEquals("CNY", offCur)
        // 空闲：(70k×2 + 930k×0.04 + 100k×8) / 1e6 × 0.5 = 0.4886
        assertEquals(0.4886, offCost, 0.0001)
        val (peakCost, _) = CostEstimator.estimate(
            "deepseek-flash", 1_000_000, 100_000, cachedTokens = 930_000, atMillis = peak,
        )
        assertEquals(0.9772, peakCost, 0.0001)
        // 修复前口径（全部输入按 2 元 + 输出 8 元）为 2.80，空闲时段高估约 5.7 倍
        val oldStyle = (1_000_000 * 2.0 + 100_000 * 8.0) / 1_000_000.0
        assertTrue("修复后应显著低于旧口径：$offCost vs $oldStyle", offCost < oldStyle / 4)
        // 缓存 token 超过输入时被钳制为全命中
        val (clamped, _) = CostEstimator.estimate("deepseek-flash", 1000, 0, cachedTokens = 5000, atMillis = peak)
        assertEquals(1000 * 0.04 / 1_000_000.0, clamped, 1e-9)
        // 其他模型不受 DeepSeek 分时影响
        val (claude1, _) = CostEstimator.estimate("claude-sonnet", 100_000, 10_000, cachedTokens = 0, atMillis = offPeak)
        assertEquals((100_000 * 3.0 + 10_000 * 15.0) / 1_000_000.0, claude1, 1e-9)
    }
}
