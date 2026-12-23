// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/settings/presentation/component/ProvidersAndLogSection.kt 的供应商列表卡片
//    （左侧品牌容器 + 名称 + 协议/模型数胶囊 + 右侧启用状态与箭头）
// Modified by MuyunMiaoAI 2026-12-15: 适配本项目主题/单模块状态管理，独立重写。
package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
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
import com.muyun.miao.core.ai.ModelRouter
import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.ui.manual.tourAnchor
import com.muyun.miao.core.ui.pressable

/**
 * AI 设置：仅供应商列表（已移除本地模型入口）。
 * 列表卡片参考 Aiqyll 供应商管理页：品牌容器、名称、协议/模型数胶囊、启用状态与箭头。
 */
@Composable
fun SettingsAiScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (Long) -> Unit,
) {
    val palette = MiaoColors.current
    val active = state.activeProvider

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        // 顶栏：返回 + 标题 + 添加供应商
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "AI 设置",
                color = palette.text,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            GlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "添加供应商",
                onClick = onAddProvider,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .tourAnchor("settings.ai")
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            // v0.1.77：聚光灯「配置 API」教学步锚点（覆盖供应商列表与添加入口区域）
            Text(
                text = if (active != null) {
                    "当前使用：${active.name} · ${active.model}"
                } else {
                    "尚未配置可用的供应商：点右上角 ＋ 添加并填入 API Key"
                },
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(14.dp))

            SettingsGroupLabel("AI 供应商")
            if (state.providers.isEmpty()) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = onAddProvider, shape = RoundedCornerShape(22.dp), scaleDown = 0.98f),
                    shape = RoundedCornerShape(22.dp),
                    elevation = 4.dp,
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "还没有供应商",
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "添加 DeepSeek / OpenAI / Anthropic / Gemini 等供应商，填入 API Key 后拉取模型即可使用",
                                color = palette.textFaint,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.providers.forEach { provider ->
                        ProviderCard(
                            provider = provider,
                            isActive = active?.id == provider.id,
                            onClick = { onOpenProvider(provider.id) },
                        )
                    }
                }
            }

            // v0.1.93：模型路由（省 Token）：简单任务/日志分诊/错误归类 → 轻量小模型；复杂推理/开发 → 云端大模型
            Spacer(Modifier.height(18.dp))
            SettingsGroupLabel("模型路由（省 Token）")
            var simpleModelDraft by remember(state.features.modelRouteSimple) {
                mutableStateOf(state.features.modelRouteSimple)
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 4.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "按任务复杂度分层调用",
                            color = palette.text,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = ModelRouter.describe(state.features.modelRouteEnabled, state.features.modelRouteSimple),
                            color = palette.textFaint,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    MiaoSwitch(
                        checked = state.features.modelRouteEnabled,
                        onCheckedChange = { vm.setModelRoute(it, simpleModelDraft) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                MiaoInput(
                    value = simpleModelDraft,
                    onValueChange = { if (it.length <= 80) simpleModelDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "轻量小模型 ID（如 deepseek-chat / qwen2.5:3b / llama3.2:3b）",
                    singleLine = true,
                    minHeight = 44.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.surface.copy(alpha = 0.72f),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillChip(
                        text = "保存轻量模型",
                        selected = true,
                        onClick = { vm.setModelRoute(state.features.modelRouteEnabled, simpleModelDraft) },
                    )
                    PillChip(
                        text = if (state.features.modelRouteEnabled) "关闭路由" else "开启路由",
                        selected = state.features.modelRouteEnabled,
                        onClick = { vm.setModelRoute(!state.features.modelRouteEnabled, simpleModelDraft) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "规则：短问答/翻译/总结/分类/日志分诊/错误归类走轻量模型；开发、调试、多步工具调用等复杂推理始终走当前云端大模型。手动开关随时可关闭；本地 1–7B 推理引擎未接入时可填写轻量云端模型 ID。",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }
}

/** 供应商行：品牌容器 + 名称 + [协议] [N 个模型] + 已启用/已停用 + 箭头。 */
@Composable
private fun ProviderCard(
    provider: AiProvider,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(22.dp)
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.98f),
        shape = shape,
        elevation = 4.dp,
        color = palette.glass,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 品牌图标容器（按协议显示：Spark / 渐变首字母）
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.09f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name.ifBlank { "未命名供应商" },
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderTag(text = provider.protocol.label)
                    ProviderTag(text = "${provider.models.size} 个模型")
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderStatusBadge(enabled = provider.enabled)
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textFaint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ProviderTag(text: String) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(palette.text.copy(alpha = 0.06f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = palette.textSub,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProviderStatusBadge(enabled: Boolean) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val fg = if (enabled) palette.success else palette.textFaint
    val bg = if (enabled) palette.success.copy(alpha = 0.12f) else palette.text.copy(alpha = 0.06f)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = if (enabled) "已启用" else "已停用",
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
