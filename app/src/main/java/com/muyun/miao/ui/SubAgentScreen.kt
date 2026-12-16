package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.SubAgents
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 子代理（参考 dsh-Go 子代理 / 智能体团队）：
 * 展示预设子代理角色与最近执行记录；主对话中 AI 通过 subagent 工具调用，
 * 子代理独立完成后把结果交回主对话，记录显示在此页。
 */
@Composable
fun SubAgentScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var expanded by remember { mutableStateOf<Set<Long>>(emptySet()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "子代理",
            subtitle = "独立分工 · 结果交回主对话",
            onBack = onBack,
            trailing = if (state.subAgentRuns.isNotEmpty()) {
                {
                    GlassIconButton(
                        icon = Icons.Rounded.Delete,
                        contentDescription = "清空子代理记录",
                        onClick = { vm.clearSubAgentRuns() },
                    )
                }
            } else null,
        )
        Spacer(Modifier.height(12.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text("如何使用", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "在 AI 对话中直接说「让子代理调研一下… / 用编码子代理实现…」，主模型会输出 subagent 工具调用（role + task），系统用同一套云端配置独立运行子代理并把结果交回主对话。也可让 AI 先用 browse 读取网页再交给子代理整理。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        SettingsSectionLabel("预设子代理")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubAgents.roles.forEach { role ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    elevation = 3.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = role.name.take(1),
                                color = palette.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(role.name, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(role.desc, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                        Text(
                            text = role.id,
                            color = palette.textFaint,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        SettingsSectionLabel("执行记录（${state.subAgentRuns.size}）")
        if (state.subAgentRuns.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                elevation = 2.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = "还没有子代理执行记录。去对话里让 AI 调用子代理试试，例如「让调研子代理总结一下 MCP 协议的要点」。",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.subAgentRuns.sortedByDescending { it.ts }.forEach { run ->
                    val isOpen = run.id in expanded
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        elevation = 3.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        (if (run.ok) palette.success else palette.danger).copy(alpha = 0.12f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = run.roleName.take(1).ifBlank { "代" },
                                    color = if (run.ok) palette.success else palette.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${run.roleName.ifBlank { run.role }} · ${if (run.ok) "已完成" else "失败"}",
                                    color = palette.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(run.ts)),
                                    color = palette.textFaint,
                                    fontSize = 10.5.sp,
                                )
                            }
                            PillChip(
                                text = if (isOpen) "收起" else "展开",
                                selected = false,
                                onClick = {
                                    expanded = if (isOpen) expanded - run.id else expanded + run.id
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "任务：${run.task}",
                            color = palette.textSub,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            maxLines = if (isOpen) 6 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = run.result.ifBlank { "（无结果）" },
                            color = if (run.ok) palette.text else palette.danger,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            maxLines = if (isOpen) 60 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
    )
}
