package com.muyun.miao.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.util.FileLogger

/**
 * 运行日志（v0.1.74；v0.1.92 参考 Aiqyll 日志分级改为只记录报错与异常）：
 * - 实时展示 FileLogger 写入的报错/异常与未捕获崩溃堆栈；正常发消息、记忆、引导、环境导入导出等操作不再记录；
 * - 每次写入自动刷新，无需手动刷新；支持按「全部 / 错误 / 崩溃」筛选；
 * - 一键复制全部运行日志（持久化文件尾部 + 当前会话）交给开发者定位修复，支持清空（二次确认）。
 */
@Composable
fun RunLogScreen(onBack: () -> Unit) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val version by FileLogger.version.collectAsState()
    var refreshTick by remember { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var filter by remember { mutableStateOf("全部") }
    var copied by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(version, refreshTick) {
        val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FileLogger.copySnapshot(context) }
        lines = text.lines().filter { it.isNotBlank() }.takeLast(400)
        if (copied) copied = false
    }

    val filtered = remember(lines, filter) {
        when (filter) {
            "错误" -> lines.filter { it.contains(" E/") || it.contains(" W/") || it.contains("CRASH") || it.contains("Exception") || it.contains("Error") }
            "崩溃" -> lines.filter { it.contains("CRASH") || it.contains("Exception") || it.contains("FATAL") }
            else -> lines
        }
    }
    val errorCount = remember(lines) { lines.count { it.contains(" E/") || it.contains("CRASH") } }
    val crashCount = remember(lines) { lines.count { it.contains("CRASH") } }

    SettingsPage(
        title = "运行日志",
        subtitle = "仅记录报错与异常 · 支持一键复制",
        onBack = onBack,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "异常日志 · 最近 ${lines.size} 条",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "错误 $errorCount 条 · 崩溃 $crashCount 条；只记录报错/异常，正常聊天等操作不记录；闪退前自动写入完整堆栈。",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillChip(text = "全部", selected = filter == "全部", onClick = { filter = "全部" })
                PillChip(text = "错误", selected = filter == "错误", onClick = { filter = "错误" })
                PillChip(text = "崩溃", selected = filter == "崩溃", onClick = { filter = "崩溃" })
                PillChip(text = if (copied) "已复制" else "复制全部", selected = copied, onClick = {
                    val text = FileLogger.copySnapshot(context)
                    clipboard.setText(AnnotatedString(text))
                    copied = true
                    Toast.makeText(context, "已复制 ${text.length} 字日志，可直接粘贴发送", Toast.LENGTH_SHORT).show()
                })
                PillChip(text = "刷新", selected = false, onClick = {
                    refreshTick++
                    Toast.makeText(context, "已刷新", Toast.LENGTH_SHORT).show()
                })
                PillChip(text = "清空", selected = false, onClick = { confirmClear = true })
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "日志自动滚动保存在应用私有目录（单文件 512KB，保留 2 个备份）；不会记录 API Key。",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.text.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
                .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            if (filtered.isEmpty()) {
                Text(
                    text = if (lines.isEmpty()) "暂无异常日志。发生报错、异常或崩溃后会在这里记录；正常操作不会写入，点击「复制全部」可复制给开发者定位。" else "当前筛选条件下没有日志",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    filtered.forEach { line ->
                        val isError = line.contains(" E/") || line.contains(" W/") || line.contains("CRASH") || line.contains("Exception")
                        Text(
                            text = line,
                            color = if (isError) palette.danger else palette.textSub,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            softWrap = false,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "定位建议：先复制全部日志，搜索「CRASH」或「E/」查看异常类型与行号（MainActivity / SpotlightTour / MiaoViewModel 等）。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("清空运行日志", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "将清空当前运行日志与备份日志文件，清空后无法恢复。需要保留请先点「复制全部」。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    FileLogger.clear(context)
                    confirmClear = false
                    refreshTick++
                    Toast.makeText(context, "运行日志已清空", Toast.LENGTH_SHORT).show()
                }) {
                    Text("清空", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}
