package com.muyun.miao.ui.exec

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.muyun.miao.core.ai.autorun.RunState
import com.muyun.miao.core.ai.exec.DiffSummary
import com.muyun.miao.core.ai.exec.TurnStatus
import com.muyun.miao.core.ai.exec.TurnSummary
import com.muyun.miao.core.ai.exec.TransientStatus
import com.muyun.miao.core.ui.MiaoColors

/**
 * v0.3.01（13 执行展示优化）：整轮折叠头 / 工具调用分组头 / 差异卡 / 自动任务提示。
 * 仅借用 13-Qyaill 交互模式（整轮折叠、N 次工具调用分组、差异卡），Compose 实现为本项目独立编写。
 */

/**
 * v0.5.4：平滑计时器（0.1 秒粒度）。
 * 旧的计时按 1 秒跳变；现每 100ms 刷新一次返回值，配合 "%.1f 秒" 格式实现 0.1 秒级连续跳动。
 * 仅在 running=true 且 startedAtMs>0 时启动计时协程，结束后停表。
 */
@Composable
fun rememberSmoothElapsed(startedAtMs: Long?, running: Boolean, intervalMs: Long = 100L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMs, running) {
        if (!running || startedAtMs == null || startedAtMs <= 0L) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(intervalMs)
        }
    }
    if (startedAtMs == null || startedAtMs <= 0L) return 0L
    val ref = if (running) now else System.currentTimeMillis()
    return (ref - startedAtMs).coerceAtLeast(0L)
}

/** v0.5.4：把毫秒格式化为「总耗时 12.3 秒 / 2.1 分钟」（与语音播报同行的展示格式）。 */
fun formatElapsedLabel(ms: Long): String =
    if (ms >= 60_000L) "%.1f 分钟".format(ms / 60_000.0) else "%.1f 秒".format(ms / 1000.0)

@Composable
fun TurnCollapseHeader(
    summary: TurnSummary,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    // v0.5.3（修复截图「正在执行 88 步 · 用时 0.0 秒」）：运行中 endedAt 为空 → durationMs 恒为 0；
    // v0.5.4：改为 0.1 秒粒度平滑计时（每 100ms 刷新，不再 1 秒一跳）。
    val liveMs = rememberSmoothElapsed(summary.startedAt, summary.status == TurnStatus.RUNNING)
    val elapsedMs = if (summary.status == TurnStatus.RUNNING) liveMs else summary.durationMs
    val secs = "%.1f".format(elapsedMs / 1000.0)
    val filesCount = summary.changedFiles.size
    // v0.5.5：本轮有失败（失败工具/报错）时折叠头整体标红，一眼能看出哪一轮出过问题
    val hasFailure = summary.failedCallCount > 0 || summary.status == TurnStatus.FAILED
    val label = buildString {
        append(if (summary.status == TurnStatus.RUNNING) "正在执行 " else "已执行 ")
        append(summary.toolCallCount).append(" 步 · 用时 ").append(secs).append(" 秒")
        if (filesCount > 0) append(" · 修改 ").append(filesCount).append(" 个文件")
        if (summary.failedCallCount > 0) append(" · 失败 ").append(summary.failedCallCount).append(" 次")
        else if (summary.status == TurnStatus.FAILED) append(" · 失败")
    }
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "turnChevron",
    )
    // v0.3.15：对齐 Aiqyll 整轮折叠头 —— 无底色的轻量单行（文字 + 可旋转箭头），展开/收起整轮过程
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .semantics { contentDescription = "本轮执行，$label，${if (expanded) "已展开" else "已折叠"}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (hasFailure) palette.danger else palette.textSub,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "›",
            color = palette.textFaint,
            fontSize = 15.sp,
            lineHeight = 17.sp,
            modifier = Modifier.graphicsLayer { rotationZ = chevron },
        )
    }
}

@Composable
fun ToolCallGroupHeader(
    count: Int,
    failed: Int,
    expanded: Boolean,
    running: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val pulse = if (running) {
        val t = rememberInfiniteTransition(label = "tool_group_pulse")
        val a by t.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "tool_group_alpha",
        )
        a
    } else 1f
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "groupChevron",
    )
    // v0.3.15：对齐 Aiqyll 工具分组头 —— 无底色轻量行，运行中文字呼吸，右侧可旋转箭头
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .semantics {
                contentDescription = "$count 次工具调用" +
                    (if (failed > 0) "，失败 $failed 次" else "") +
                    (if (running) "，运行中" else "") +
                    "，${if (expanded) "已展开" else "已折叠"}"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$count 次工具调用" + if (running) " · 运行中" else "",
            color = palette.textSub.copy(alpha = pulse),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (failed > 0) {
            Text(text = "失败 $failed", color = palette.danger, fontSize = 10.sp)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = "›",
            color = palette.textFaint,
            fontSize = 16.sp,
            lineHeight = 16.sp,
            modifier = Modifier.graphicsLayer { rotationZ = chevron },
        )
    }
}

@Composable
fun DiffCard(summary: DiffSummary, modifier: Modifier = Modifier) {
    if (summary.identical || (summary.added == 0 && summary.removed == 0)) return
    val palette = MiaoColors.current
    var expanded by remember(summary.added, summary.removed, summary.lines.size) {
        mutableStateOf(!summary.collapsedByDefault)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.glassSoft)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "差异 +${summary.added} / -${summary.removed}",
                color = palette.textSub,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (summary.lines.size > DIFF_PREVIEW_LINES) {
                Text(
                    text = if (expanded) "收起" else "展开全部",
                    color = palette.primary,
                    fontSize = 10.5.sp,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
        }
        val shown = if (expanded) summary.lines else summary.lines.take(DIFF_PREVIEW_LINES)
        Column(
            modifier = Modifier
                .heightIn(max = 240.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            shown.forEach { line ->
                val prefix = when (line.type) {
                    '+' -> "+ "
                    '-' -> "- "
                    else -> "  "
                }
                Text(
                    text = prefix + line.text,
                    color = when (line.type) {
                        '+' -> palette.success
                        '-' -> palette.danger
                        else -> palette.textSub
                    },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (summary.truncated) {
            Text(text = "差异已截断（最多显示 200 行）", color = palette.warning, fontSize = 9.5.sp)
        } else if (!expanded && summary.lines.size > DIFF_PREVIEW_LINES) {
            Text(text = "… 还有 ${summary.lines.size - DIFF_PREVIEW_LINES} 行", color = palette.textFaint, fontSize = 9.5.sp)
        }
    }
}

private const val DIFF_PREVIEW_LINES = 20

/** 自动执行预算到顶 / 验收阻断 / 暂停时的内联决策卡（停靠输入框上方）。 */
@Composable
fun AutoBudgetPromptCard(
    run: RunState,
    suspendedBudget: Boolean,
    onExtend: () -> Unit,
    onPartial: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val title = when {
        suspendedBudget -> "自动执行 · 任务级预算到顶（第 ${run.segmentIndex + 1} 段 / 共 20 段）"
        run.status.name == "BLOCKED" -> "自动执行 · 验收连续 ${run.completionFailCount} 次未通过"
        else -> "自动执行已暂停（第 ${run.segmentIndex + 1} 段）"
    }
    val gaps = run.lastCheckpoint?.openGaps.orEmpty()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.glass)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { contentDescription = title },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = title, color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        if (gaps.isNotEmpty()) {
            Text(
                text = "未完成项：" + gaps.take(3).joinToString("；") + if (gaps.size > 3) " …" else "",
                color = palette.warning,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = "需求：" + run.spec.requirement.replace("\n", " ").take(80),
                color = palette.textSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PromptAction(
                text = if (suspendedBudget) "追加 10 段继续" else "继续",
                primary = true,
                onClick = onExtend,
            )
            PromptAction(text = "接受部分交付", primary = false, onClick = onPartial)
            PromptAction(text = "放弃", primary = false, onClick = onCancel)
        }
    }
}

@Composable
private fun PromptAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (primary) palette.primary else palette.hairline)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) palette.onPrimary else palette.textSub,
            fontSize = 11.5.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** v0.3.02（13/EX-05）：瞬时状态行 —— 重试 / 切换 Key / 上下文压缩 / 敏感暂停；仅当前轮内存可见，不落库。 */
@Composable
fun TransientStatusRow(
    status: TransientStatus,
    modifier: Modifier = Modifier,
    /** v0.4.1：重试等待期间的真实可用操作（立即重试跳过退避 / 取消本轮）；其它瞬态状态不显示。 */
    onRetryNow: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    val (text, tint) = when (status) {
        is TransientStatus.Retrying ->
            "重试中 ${status.attempt}/${status.max} · ${status.reason}" to palette.warning
        is TransientStatus.KeySwitched ->
            "已切换 Key：${status.from} → ${status.to}" to palette.primary
        is TransientStatus.Compaction ->
            // v0.4.6：压缩是发起请求前的本地动作，提示用完成态文案，不再写「正在压缩」误导为与工具并发
            status.phase to palette.textSub
        is TransientStatus.SensitivePaused ->
            "敏感操作已暂停：${status.reason}" to palette.warning
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.glassSoft)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (status is TransientStatus.Retrying) {
            if (onRetryNow != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "立即重试",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onRetryNow)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (onCancel != null) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "取消",
                    color = palette.textSub,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}


/**
 * v0.4.0：结果摘要下方的任务完成操作条 —— 总耗时 + 复制正文（带「已复制」轻量反馈）。
 * 对齐 Aiqyll 轮末元信息行，不遮挡输入框。
 */
@Composable
fun ResultFooterRow(
    durationMs: Long,
    content: String,
    modifier: Modifier = Modifier,
    /** v0.4.2：本轮实际命中模型标签（会话模型 / 轻量模型 / 已回退），为空不显示。 */
    modelLabel: String? = null,
) {
    val palette = MiaoColors.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember(content) { androidx.compose.runtime.mutableStateOf(false) }
    val secs = if (durationMs >= 60_000L) {
        val totalSec = durationMs / 1000.0
        "%.1f 分钟".format(totalSec / 60.0)
    } else {
        "%.1f 秒".format(durationMs / 1000.0)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp, start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "总耗时 $secs", color = palette.textFaint, fontSize = 10.5.sp, lineHeight = 14.sp)
        if (!modelLabel.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = modelLabel,
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (copied) "已复制" else "复制",
            color = if (copied) palette.success else palette.textSub,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(enabled = content.isNotBlank()) {
                    clipboard.setText(AnnotatedString(content))
                    copied = true
                    scope.launch {
                        delay(1500L)
                        copied = false
                    }
                }
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .background(palette.text.copy(alpha = 0.05f), RoundedCornerShape(999.dp)),
        )
    }
}
