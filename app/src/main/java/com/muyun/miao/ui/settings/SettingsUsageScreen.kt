package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.UsageRecord
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 使用统计：Token / 金额 / 使用时间（每日使用时间），按 今天 / 昨天 / 本月 / 上月 / 全部 区分。 */
@Composable
fun SettingsUsageScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var range by remember { mutableStateOf("今天") }
    val now = remember { System.currentTimeMillis() }
    val allRecords = remember(state.usageRecords, state.conversations, state.config.model) {
        if (state.usageRecords.isNotEmpty()) state.usageRecords else fallbackUsageRecords(state)
    }
    val (start, end) = remember(range, now) { rangeBounds(range, now) }
    val records = remember(allRecords, start, end) {
        allRecords.filter { it.ts in start until end }.sortedByDescending { it.ts }
    }

    val totalTokens = records.sumOf { it.totalTokens }
    val totalDurationMs = records.sumOf { it.durationMs.coerceAtLeast(0L) }
    val costText = remember(records) {
        if (records.isEmpty()) "¥0.00" else {
            records.groupBy { it.currency.ifBlank { "CNY" } }
                .map { (currency, list) ->
                    CostEstimator.formatCost(list.sumOf { it.cost }, currency)
                }
                .joinToString(" · ")
        }
    }
    val daily = remember(records, now) {
        records.groupBy { startOfDay(it.ts) }.toSortedMap(compareByDescending { it })
    }
    // 每日应用使用时间（前台使用时长，按天累计）
    val appUsage = state.appUsage
    val rangeKeys = remember(range, now) { rangeDayKeys(range, now) }
    val appDays = remember(appUsage, rangeKeys) {
        val entries = if (rangeKeys == null) {
            appUsage.entries.map { it.key to it.value }
        } else {
            rangeKeys.map { key -> key to (appUsage[key] ?: 0L) }
        }
        entries.sortedByDescending { it.first }.take(31)
    }
    val totalAppMs = remember(appUsage, rangeKeys) {
        if (rangeKeys == null) appUsage.values.sum() else rangeKeys.sumOf { appUsage[it] ?: 0L }
    }
    val maxAppMs = remember(appDays) { appDays.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L }
    val aiDurationByDay = remember(daily) {
        daily.map { (day, list) -> day to list.sumOf { it.durationMs.coerceAtLeast(0L) } }.toMap()
    }

    SettingsPage(
        title = "使用统计",
        subtitle = "Token · 金额 · 每日使用时间（AI 与应用）",
        onBack = onBack,
    ) {
        // 时间范围：今天 / 昨天 / 本月 / 上月 / 全部
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("今天", "昨天", "本月", "上月", "全部").forEach { label ->
                PillChip(
                    text = label,
                    selected = range == label,
                    onClick = { range = label },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(text = "使用统计 · $range", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (state.usageRecords.isNotEmpty()) {
                    "按每次 AI 对话实际 Token / 估算金额 / 使用时长，以及应用前台使用时长统计"
                } else {
                    "暂无新记录，已按历史对话消息估算 Token 与金额；应用使用时间按实际前台计时"
                },
                color = palette.textFaint,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UsageTile(value = formatTokens(totalTokens), label = "Tokens", modifier = Modifier.weight(1f))
                UsageTile(value = costText, label = "金额", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UsageTile(value = formatDuration(totalDurationMs), label = "AI 使用时间", modifier = Modifier.weight(1f))
                UsageTile(value = formatDuration(totalAppMs), label = "应用使用时间", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "共 ${records.size} 轮对话 · 输入 ${formatTokens(records.sumOf { it.inputTokens })} · 输出 ${formatTokens(records.sumOf { it.outputTokens })}",
                color = palette.textSub,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        // 每日使用时间
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(text = "每日使用时间", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "按天汇总使用时长、Token 与金额（$range）",
                color = palette.textFaint,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(10.dp))
            if (daily.isEmpty()) {
                Text(
                    text = "${range}还没有使用记录",
                    color = palette.textFaint,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                val oldestShown = daily.keys.take(31)
                oldestShown.forEachIndexed { index, day ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .height(1.dp)
                                .background(palette.hairline),
                        )
                    }
                    val dayRecords = daily[day].orEmpty()
                    val dayCost = dayRecords.groupBy { it.currency.ifBlank { "CNY" } }
                        .map { (currency, list) -> CostEstimator.formatCost(list.sumOf { it.cost }, currency) }
                        .joinToString(" · ")
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = dayLabel(day, now),
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatDuration(dayRecords.sumOf { it.durationMs.coerceAtLeast(0L) }),
                                color = palette.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Token ${formatTokens(dayRecords.sumOf { it.totalTokens })} · 金额 ${dayCost.ifBlank { "¥0.00" }} · ${dayRecords.size} 轮",
                            color = palette.textSub,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // 每日使用应用时间
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "每日使用应用时间", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "应用在前台使用的实际时长（$range）· 合计 ${formatDuration(totalAppMs)}",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val hasAnyApp = appDays.any { it.second > 0L }
            if (appDays.isEmpty()) {
                Text(
                    text = "${range}还没有使用记录",
                    color = palette.textFaint,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                appDays.forEachIndexed { index, (key, ms) ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .height(1.dp)
                                .background(palette.hairline),
                        )
                    }
                    val dayStart = parseDayKey(key)
                    val aiMs = dayStart?.let { aiDurationByDay[it] } ?: 0L
                    val fraction = (ms.toFloat() / maxAppMs.toFloat()).coerceIn(0f, 1f)
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = dayKeyLabel(key, now),
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (ms > 0L) formatDuration(ms) else if (hasAnyApp) "未使用" else "0秒",
                                color = if (ms > 0L) palette.primary else palette.textFaint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        // 使用时长占比条
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.primary.copy(alpha = 0.10f)),
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction.coerceAtLeast(0.04f))
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.primaryBrush()),
                                )
                            }
                        }
                        if (aiMs > 0L) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "其中 AI 对话 ${formatDuration(aiMs)}",
                                color = palette.textSub,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
            if (!hasAnyApp) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "打开应用后会自动累计当天前台使用时长（每 20 秒落盘一次，退到后台时补齐）。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "云端余额",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                val refreshShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .pressable(onClick = { vm.refreshBalance() }, shape = refreshShape, scaleDown = 0.94f)
                        .background(palette.primary.copy(alpha = 0.10f), refreshShape)
                        .border(1.dp, palette.primary.copy(alpha = 0.22f), refreshShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (state.balanceLoading) "刷新中…" else "刷新余额",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                !state.config.isConfigured -> Text(
                    text = "尚未配置 AI。保存 API 地址、Key 与模型后，这里会显示账户余额。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                state.balanceLoading && state.balance == null -> Text(
                    text = "正在查询云端余额…",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
                state.balance != null -> Text(
                    text = CostEstimator.formatBalance(state.balance.amount, state.balance.currency),
                    color = palette.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                state.balanceError.isNotBlank() -> Text(
                    text = "暂无法查询余额：${state.balanceError}",
                    color = palette.danger,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "支持自动查询余额：DeepSeek、Moonshot、SiliconFlow、OpenRouter；其它服务商暂无公开接口。对话完成后会自动刷新余额。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }
    }
}

@Composable
private fun UsageTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    Column(
        modifier = modifier
            .background(palette.primary.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = palette.primary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = palette.textSub, fontSize = 11.sp, maxLines = 1)
    }
}

/** 无持久化记录时的兜底：按历史对话消息估算 Token / 金额 / 时长。 */
private fun fallbackUsageRecords(state: MiaoUiState): List<UsageRecord> {
    val list = mutableListOf<UsageRecord>()
    var id = -1L
    state.conversations.forEach { conv ->
        val msgs = conv.messages
        for (i in msgs.indices) {
            val m = msgs[i]
            if (m.role != "assistant" || m.pending) continue
            if (m.content.isBlank()) continue
            val user = msgs.subList(0, i).lastOrNull { it.role == "user" }
            val inTok = CostEstimator.estimateTokens(user?.content?.length ?: 0)
            val outTok = CostEstimator.estimateTokens(m.content.length)
            val cost = CostEstimator.buildTurnCost(conv.id, state.config.model, inTok, outTok)
            val dur = if (user != null) (m.ts - user.ts).coerceIn(1000L, 10 * 60 * 1000L) else 3000L
            list.add(
                UsageRecord(
                    id = id--,
                    ts = m.ts,
                    model = cost.model,
                    inputTokens = inTok,
                    outputTokens = outTok,
                    cost = cost.cost,
                    currency = cost.currency,
                    durationMs = dur,
                ),
            )
        }
    }
    return list
}

private fun startOfDay(ts: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = ts
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun startOfMonth(ts: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = ts
    c.set(Calendar.DAY_OF_MONTH, 1)
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun rangeBounds(range: String, now: Long): Pair<Long, Long> {
    val today = startOfDay(now)
    return when (range) {
        "今天" -> today to now + 1
        "昨天" -> (today - 86_400_000L) to today
        "本月" -> startOfMonth(now) to now + 1
        "上月" -> {
            val thisMonth = startOfMonth(now)
            val c = Calendar.getInstance()
            c.timeInMillis = thisMonth
            c.add(Calendar.MONTH, -1)
            val prevMonth = c.timeInMillis
            prevMonth to thisMonth
        }
        else -> 0L to Long.MAX_VALUE
    }
}

private fun dayLabel(day: Long, now: Long): String {
    val today = startOfDay(now)
    return when (day) {
        today -> "今天"
        today - 86_400_000L -> "昨天"
        else -> SimpleDateFormat("M月d日 E", Locale.CHINA).format(Date(day))
    }
}

private fun formatTokens(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.2fM", n / 1_000_000.0)
    n >= 10_000 -> String.format(Locale.US, "%.1fK", n / 1000.0)
    else -> n.toString()
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000.0).roundToInt().coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> "${h}时${m}分"
        m > 0 -> "${m}分${s}秒"
        else -> "${s}秒"
    }
}

private fun dateKeyOf(ts: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))

private fun parseDayKey(key: String): Long? = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key)?.time
}.getOrNull()

private fun dayKeyLabel(key: String, now: Long): String {
    val ts = parseDayKey(key) ?: return key
    val today = startOfDay(now)
    return when (startOfDay(ts)) {
        today -> "今天"
        startOfDay(today - 86_400_000L) -> "昨天"
        else -> SimpleDateFormat("M月d日 E", Locale.CHINA).format(Date(ts))
    }
}

/** 当前范围对应的日期 key 列表（yyyy-MM-dd）；「全部」返回 null 表示不过滤。 */
private fun rangeDayKeys(range: String, now: Long): List<String>? {
    fun shiftDay(ts: Long, delta: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        c.add(Calendar.DAY_OF_YEAR, delta)
        return c.timeInMillis
    }
    return when (range) {
        "今天" -> listOf(dateKeyOf(now))
        "昨天" -> listOf(dateKeyOf(shiftDay(now, -1)))
        "本月" -> {
            val c = Calendar.getInstance()
            c.timeInMillis = now
            c.set(Calendar.DAY_OF_MONTH, 1)
            val days = c.getActualMaximum(Calendar.DAY_OF_MONTH)
            val todayDom = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH)
            (1..todayDom.coerceAtMost(days)).map { dom ->
                val d = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.DAY_OF_MONTH, dom)
                }
                dateKeyOf(d.timeInMillis)
            }
        }
        "上月" -> {
            val c = Calendar.getInstance()
            c.timeInMillis = now
            c.set(Calendar.DAY_OF_MONTH, 1)
            c.add(Calendar.MONTH, -1)
            val days = c.getActualMaximum(Calendar.DAY_OF_MONTH)
            (1..days).map { dom ->
                val d = Calendar.getInstance().apply {
                    timeInMillis = c.timeInMillis
                    set(Calendar.DAY_OF_MONTH, dom)
                }
                dateKeyOf(d.timeInMillis)
            }
        }
        else -> null
    }
}
