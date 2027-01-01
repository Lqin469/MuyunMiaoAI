package com.muyun.miao.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.muyun.miao.BuildConfig
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.ContextWindowPolicy
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.UsageRecord
import com.muyun.miao.core.net.WebcatManager
import com.muyun.miao.core.net.WebcatStore
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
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
    val context = LocalContext.current
    var localStats by remember { mutableStateOf(WebcatStore.snapshot(context)) }
    var statsRefreshing by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf("今天") }
    // v0.1.95：按功能分页按钮显示，避免统计页内容堆叠杂乱
    var tab by remember { mutableStateOf("概览") }
    val tabs = listOf("概览", "用量明细", "时长统计", "上下文缓存", "余额预警")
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
                .map { (currency, list) -> CostEstimator.formatCost(list.sumOf { it.cost }, currency) }
                .joinToString(" · ")
        }
    }
    // v0.4.1：全应用余额消耗显示统一——今日累计消耗（当前软件当天 usageRecords 汇总，¥ 两位小数）
    val todayCostText = remember(allRecords) {
        CostEstimator.formatCost(CostEstimator.todayCost(allRecords), "CNY")
    }
    val daily = remember(records, now) {
        records.groupBy { startOfDay(it.ts) }.toSortedMap(compareByDescending { it })
    }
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
    val modelRows = remember(records) {
        records.groupBy { it.model.ifBlank { "默认模型" } }.map { (model, list) ->
            ModelUsageRow(
                model = model,
                calls = list.size,
                input = list.sumOf { it.inputTokens },
                output = list.sumOf { it.outputTokens },
                costText = list.groupBy { it.currency.ifBlank { "CNY" } }
                    .map { (cur, items) -> CostEstimator.formatCost(items.sumOf { it.cost }, cur) }
                    .joinToString(" · "),
                avgDurationMs = if (list.isNotEmpty()) list.sumOf { it.durationMs.coerceAtLeast(0L) } / list.size else 0L,
            )
        }.sortedByDescending { it.input + it.output }
    }
    val avgTokens = if (records.isNotEmpty()) totalTokens / records.size else 0
    val avgDurationMs = if (records.isNotEmpty()) totalDurationMs / records.size else 0L
    val balanceText = state.balance?.let { CostEstimator.formatBalance(it.amount, it.currency) } ?: "未获取"
    val isDeepSeek = listOf(
        state.config.baseUrl,
        state.config.model,
        state.effectiveProvider?.name.orEmpty(),
    ).any { it.contains("deepseek", true) }
    // v0.4.6：与开发工作台同口径 —— 显示最近一次请求实际发送的上下文（压缩后），无请求记录时为 0
    val contextUsage = state.contextUsage[state.currentConversationId]
    val contextWindow = contextUsage?.windowTokens?.takeIf { it > 0 }
        ?: state.config.contextTokens.takeIf { it > 0 }
        ?: ContextWindowPolicy.DEFAULT_CONTEXT_TOKENS
    val estimatedContextTokens = contextUsage?.usedTokens ?: 0
    val contextPercent = ((estimatedContextTokens * 100f) / contextWindow.coerceAtLeast(1)).coerceIn(0f, 100f)
    val cacheRateText = (state.cacheHitRateByConv[state.currentConversationId] ?: state.cacheHitRate)?.let { "${(it * 100).roundToInt()}%" } ?: "—"
    // v0.2.01：思考 Token 占输出成本比例（监控 output_tokens_details.thinking_tokens，避免被可见回答短误导）
    val thinkingText = if (state.lastRoundOutputTokens > 0) {
        val pct = (state.lastThinkingTokens * 100f / state.lastRoundOutputTokens).roundToInt().coerceIn(0, 100)
        "${formatTokens(state.lastThinkingTokens)} · $pct%"
    } else "—"
    val calibratedText = if (state.tokenPerChar > 0.05f) {
        String.format(Locale.US, "%.2f token/字符", state.tokenPerChar)
    } else {
        "默认 1 token ≈ 1.6 字符（收到 usage 后自动校准）"
    }
    val alertLow = state.features.balanceAlertLow
    var alertText by remember(alertLow) {
        mutableStateOf(
            if (alertLow > 0.0) String.format(Locale.US, "%.2f", alertLow).trimEnd('0').trimEnd('.') else "",
        )
    }

    SettingsPage(
        title = "使用统计",
        subtitle = "按功能分页查看 · Token / 用量明细 / 时长 / 上下文 / 余额",
        onBack = onBack,
        tourAnchor = "settings.usage",
    ) {
        // 功能分页按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { label ->
                PillChip(text = label, selected = tab == label, onClick = { tab = label })
            }
        }
        // 时间范围（仅与用量/时长相关的分页显示）
        if (tab == "概览" || tab == "用量明细" || tab == "时长统计") {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("今天", "昨天", "本月", "上月", "全部").forEach { label ->
                    PillChip(text = label, selected = range == label, onClick = { range = label })
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            "概览" -> {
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
                            "按每次 AI 对话实际 Token / 估算金额 / 使用时长统计"
                        } else {
                            "暂无新记录，已按历史对话消息估算 Token 与金额"
                        },
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = formatTokens(totalTokens), label = "Tokens", modifier = Modifier.weight(1f))
                        UsageTile(value = costText, label = "金额", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = formatDuration(totalDurationMs), label = "AI 使用时间", modifier = Modifier.weight(1f))
                        UsageTile(value = formatDuration(totalAppMs), label = "应用使用时间", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "共 ${records.size} 轮 · 输入 ${formatTokens(records.sumOf { it.inputTokens })} · 输出 ${formatTokens(records.sumOf { it.outputTokens })}",
                        color = palette.textSub,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "点上方「用量明细 / 时长统计 / 上下文缓存 / 余额预警」查看对应内容。",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            "用量明细" -> {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(text = "Token 与余额消耗", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "当前余额与区间消耗对照 · 按模型拆分 · 逐轮明细（$range）",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = balanceText, label = "当前余额", modifier = Modifier.weight(1f))
                        UsageTile(value = todayCostText, label = "今日累计消耗", modifier = Modifier.weight(1f))
                        UsageTile(value = costText, label = "区间估算消耗", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "总 Tokens ${formatTokens(totalTokens)} · 输入 ${formatTokens(records.sumOf { it.inputTokens })} · 输出 ${formatTokens(records.sumOf { it.outputTokens })}\n" +
                            "轮次 ${records.size} · 平均每轮 ${formatTokens(avgTokens)} · 平均耗时 ${formatDuration(avgDurationMs)}",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    Spacer(Modifier.height(10.dp))
                    Text(text = "按模型消耗", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    if (modelRows.isEmpty()) {
                        Text("${range}还没有模型消耗记录", color = palette.textFaint, fontSize = 12.sp)
                    } else {
                        modelRows.take(10).forEachIndexed { index, row ->
                            if (index > 0) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 7.dp).height(1.dp).background(palette.hairline))
                            }
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = row.model,
                                        color = palette.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(text = row.costText.ifBlank { "¥0.00" }, color = palette.primary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${row.calls} 轮 · 输入 ${formatTokens(row.input)} · 输出 ${formatTokens(row.output)} · 合计 ${formatTokens(row.input + row.output)} · 平均 ${formatDuration(row.avgDurationMs)}",
                                    color = palette.textSub,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    Spacer(Modifier.height(10.dp))
                    Text(text = "逐轮明细（最近 ${minOf(12, records.size)} 条）", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    if (records.isEmpty()) {
                        Text("${range}还没有逐轮记录", color = palette.textFaint, fontSize = 12.sp)
                    } else {
                        val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }
                        records.take(12).forEachIndexed { index, rec ->
                            if (index > 0) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(palette.hairline))
                            }
                            val recCost = CostEstimator.formatCost(rec.cost, rec.currency.ifBlank { "CNY" })
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${timeFmt.format(Date(rec.ts))} · ${rec.model.ifBlank { "默认模型" }}",
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "输入 ${formatTokens(rec.inputTokens)} · 输出 ${formatTokens(rec.outputTokens)} · ${formatDuration(rec.durationMs.coerceAtLeast(0L))}",
                                        color = palette.textFaint,
                                        fontSize = 10.5.sp,
                                    )
                                }
                                Text(text = recCost, color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            "时长统计" -> {
                // AI 每日使用时长
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(text = "每日 AI 使用时间", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(text = "按天汇总 AI 对话时长、Token 与金额（$range）", color = palette.textFaint, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    if (daily.isEmpty()) {
                        Text("${range}还没有使用记录", color = palette.textFaint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        daily.keys.take(31).forEachIndexed { index, day ->
                            if (index > 0) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(palette.hairline))
                            }
                            val dayRecords = daily[day].orEmpty()
                            val dayCost = dayRecords.groupBy { it.currency.ifBlank { "CNY" } }
                                .map { (currency, list) -> CostEstimator.formatCost(list.sumOf { it.cost }, currency) }
                                .joinToString(" · ")
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(dayLabel(day, now), color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Text(formatDuration(dayRecords.sumOf { it.durationMs.coerceAtLeast(0L) }), color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                Spacer(Modifier.height(14.dp))
                // 应用每日使用时长
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(text = "每日使用应用时间", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(text = "应用在前台使用的实际时长（$range）· 合计 ${formatDuration(totalAppMs)}", color = palette.textFaint, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    val hasAnyApp = appDays.any { it.second > 0L }
                    if (appDays.isEmpty()) {
                        Text("${range}还没有使用记录", color = palette.textFaint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        appDays.forEachIndexed { index, (key, ms) ->
                            if (index > 0) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(palette.hairline))
                            }
                            val dayStart = parseDayKey(key)
                            val aiMs = dayStart?.let { aiDurationByDay[it] } ?: 0L
                            val fraction = (ms.toFloat() / maxAppMs.toFloat()).coerceIn(0f, 1f)
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(dayKeyLabel(key, now), color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Text(
                                        text = if (ms > 0L) formatDuration(ms) else if (hasAnyApp) "未使用" else "0秒",
                                        color = if (ms > 0L) palette.primary else palette.textFaint,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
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
                                    Text("其中 AI 对话 ${formatDuration(aiMs)}", color = palette.textSub, fontSize = 11.sp)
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
                Spacer(Modifier.height(14.dp))
                // 启动与本机使用
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "启动与本机使用", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(text = "本机统计 · 版本 v${BuildConfig.VERSION_NAME} · 不上传任何个人信息", color = palette.textFaint, fontSize = 11.5.sp)
                        }
                        GhostActionButton(
                            text = if (statsRefreshing) "刷新中…" else "刷新",
                            enabled = !statsRefreshing,
                            onClick = {
                                if (statsRefreshing) return@GhostActionButton
                                statsRefreshing = true
                                WebcatManager.refresh(context) { ok ->
                                    statsRefreshing = false
                                    localStats = WebcatStore.snapshot(context)
                                    Toast.makeText(context, if (ok) "已刷新" else "网络不可用", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = localStats.todayLaunches.toString(), label = "今日启动（次）", modifier = Modifier.weight(1f))
                        UsageTile(value = localStats.totalLaunches.toString(), label = "累计启动（次）", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = localStats.totalMinutes.toString(), label = "累计使用（分钟）", modifier = Modifier.weight(1f))
                        UsageTile(
                            value = localStats.lastUseDate.ifBlank { "0" },
                            label = "最近使用（日期）",
                            modifier = Modifier.weight(1f),
                            valueFontSize = if (localStats.lastUseDate.isBlank()) 16 else 13,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "仅统计本机启动次数与前台使用时长；刷新只重新检查云控配置，不涉及账号与设备标识。",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                }
            }

            "上下文缓存" -> {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(text = "上下文与缓存（省 Token）", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = formatTokens(estimatedContextTokens), label = "本轮实际发送上下文", modifier = Modifier.weight(1f))
                        UsageTile(value = "${contextPercent.roundToInt()}%", label = "占窗口比例", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = formatTokens(contextWindow), label = "上下文窗口", modifier = Modifier.weight(1f))
                        UsageTile(value = cacheRateText, label = "上次缓存命中率", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UsageTile(value = thinkingText, label = "思考 Token / 占输出", modifier = Modifier.weight(1f))
                        UsageTile(value = formatTokens(state.lastRoundOutputTokens), label = "上轮输出 Token", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "预算校准：$calibratedText。最近一次请求实际发送：${if (contextUsage?.compressed == true) "已压缩早期历史（保留 ${contextUsage.keptMessages}/${contextUsage.totalMessages} 条消息）" else if (contextUsage != null) "未触发压缩（${contextUsage.keptMessages} 条消息）" else "尚无请求记录"}。上下文达到窗口约 70% 或阶段任务完成后自动生成摘要并切换新上下文；只保留最近 4 轮完整对话，较早工具结果折叠为 240 字摘要；单个超长消息按剩余预算裁剪。",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "省 Token 策略（参考 Aiqyll / dsh-Go）：工具输出按类型投影并限制长度（错误行/路径保留、重复日志折叠）；稳定系统提示与基础工具 schema 放前缀（Prompt Cache），知识库/摘要/按需工具放动态尾；Anthropic 自动打缓存断点；简单任务可在 AI 设置启用轻量模型路由。历史轮次不发送 thinking/reasoning 内容块，流式 reasoning 与 reasoning_content 去重写入，Claude budget_tokens 受单次输出上限约束，OpenAI 系使用 reasoning_effort 限制单次推理。",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            else -> {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "云端余额", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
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
                        state.balanceLoading && state.balance == null -> Text("正在查询云端余额…", color = palette.textSub, fontSize = 13.sp)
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
                Spacer(Modifier.height(14.dp))
                if (isDeepSeek) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        elevation = 5.dp,
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        // v0.4.0：只展示当前余额 / 预警阈值 / 是否触发；快捷档位 + 校验 + 防抖保存，去掉冗余说明
                        val triggered = alertLow > 0.0 && state.balance != null && state.balance.amount <= alertLow
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            UsageTile(value = balanceText, label = "当前余额", modifier = Modifier.weight(1f))
                            UsageTile(
                                value = if (alertLow > 0.0) CostEstimator.formatBalance(alertLow, "CNY") else "未开启",
                                label = "预警阈值",
                                modifier = Modifier.weight(1f),
                            )
                            UsageTile(
                                value = if (triggered) "已触发" else "未触发",
                                label = "状态",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(0.0, 5.0, 10.0, 20.0, 50.0, 100.0).forEach { preset ->
                                val selected = ((alertText.trim().toDoubleOrNull() ?: alertLow) == preset)
                                PillChip(
                                    text = if (preset <= 0.0) "关闭" else "¥${preset.toInt()}",
                                    selected = selected,
                                    onClick = {
                                        alertText = if (preset <= 0.0) "" else preset.toInt().toString()
                                        vm.setBalanceAlertLow(preset)
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val parsed = alertText.trim().toDoubleOrNull()
                        val invalid = alertText.isNotBlank() && (parsed == null || parsed < 0.0 || parsed > 1_000_000.0)
                        val validValue = when {
                            alertText.isBlank() -> 0.0
                            invalid -> null
                            else -> parsed?.let { Math.round(it * 100.0) / 100.0 }
                        }
                        LaunchedEffect(alertText) {
                            if (validValue == null) return@LaunchedEffect
                            delay(450L)
                            if (validValue != alertLow) vm.setBalanceAlertLow(validValue)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiaoInput(
                                value = alertText,
                                onValueChange = { v ->
                                    if (v.length <= 10 && v.all { it.isDigit() || it == '.' }) alertText = v
                                },
                                modifier = Modifier.weight(1f),
                                placeholder = "自定义阈值（元），留空关闭",
                                singleLine = true,
                                minHeight = 44.dp,
                                shape = RoundedCornerShape(14.dp),
                                containerColor = palette.surface.copy(alpha = 0.72f),
                            )
                            Spacer(Modifier.width(8.dp))
                            PillChip(
                                text = "去充值",
                                selected = false,
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/top_up"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }.onFailure { Toast.makeText(context, "无法打开充值页", Toast.LENGTH_SHORT).show() }
                                },
                            )
                        }
                        if (invalid) {
                            Spacer(Modifier.height(4.dp))
                            Text("请输入 0–1000000 的金额", color = palette.danger, fontSize = 11.sp)
                        }
                    }
                } else {
                    Text(
                        text = "余额预警目前仅支持 DeepSeek；当前模型/服务商不是 DeepSeek，可在「设置 → AI 设置」切换后再设置预警值。",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueFontSize: Int = 16,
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
            fontSize = valueFontSize.sp,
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


private data class ModelUsageRow(
    val model: String,
    val calls: Int,
    val input: Int,
    val output: Int,
    val costText: String,
    val avgDurationMs: Long,
)
