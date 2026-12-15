package com.muyun.miao.ui

import com.muyun.miao.core.ui.MiaoIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CloudProvider
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.MiaoPalette
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable

@Composable
fun SettingsScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var form by remember { mutableStateOf(state.config) }
    var showKey by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "设置", subtitle = "外观主题、云端 API 与数据管理", onBack = onBack)
        Spacer(Modifier.height(18.dp))

        // ---------------- 外观主题 ----------------
        SectionLabel("外观主题")
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MiaoPalettes.all.forEach { item ->
                ThemeSwatch(
                    palette = item,
                    selected = state.themeId == item.id,
                    modifier = Modifier.weight(1f),
                    onClick = { vm.setTheme(item.id) },
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 对话与记忆（参考 Aiqyll 偏好设置分组） ----------------
        SectionLabel("对话与记忆")
        Spacer(Modifier.height(10.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "笔记记忆", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "开启后对话会把最近 5 条笔记摘要作为上下文参考",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(checked = state.memoryEnabled, onCheckedChange = { vm.setMemoryEnabled(it) })
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "显示思考过程", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "在 AI 回复上方以可折叠区域展示模型推理内容",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(checked = state.showReasoning, onCheckedChange = { vm.setShowReasoning(it) })
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- AI 引擎 ----------------
        SectionLabel("AI 引擎")
        Spacer(Modifier.height(10.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            elevation = 6.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMode.entries.forEach { mode ->
                    val active = state.engineMode == mode
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pressable(onClick = { vm.setEngineMode(mode) }, shape = shape, scaleDown = 0.96f)
                            .background(
                                if (active) palette.primary.copy(alpha = 0.12f) else Color.Transparent,
                                shape,
                            )
                            .border(
                                1.dp,
                                if (active) palette.primary.copy(alpha = 0.35f) else palette.hairline,
                                shape,
                            )
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (mode == EngineMode.LOCAL) "${mode.label} · 预留" else mode.label,
                            color = if (active) palette.primary else palette.textSub,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "当前版本支持云端流式对话（OpenAI 兼容 / Anthropic / Gemini）；本地 MNN 引擎已预留接口，将在后续版本独立接入。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(14.dp))

        // 云端 API 配置卡
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            elevation = 6.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "云端 API 配置",
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "密钥只保存在本机应用私有存储中，仅用于向所选服务商发起请求。",
                color = palette.textFaint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(text = "服务协议", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CloudProvider.entries.forEach { provider ->
                    PillChip(
                        text = provider.label,
                        selected = form.provider == provider,
                        onClick = {
                            if (form.provider != provider) {
                                form = form.copy(
                                    provider = provider,
                                    baseUrl = provider.defaultBaseUrl,
                                    model = provider.defaultModel,
                                )
                                vm.resetModels()
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = form.provider.hint,
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(14.dp))

            Text(text = "API 地址", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = form.baseUrl,
                onValueChange = { form = form.copy(baseUrl = it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "https://api.example.com/v1",
                minHeight = 48.dp,
                keyboardType = KeyboardType.Uri,
            )
            Spacer(Modifier.height(12.dp))

            Text(text = "API Key", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = form.apiKey,
                onValueChange = { form = form.copy(apiKey = it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "粘贴你的 API Key",
                minHeight = 48.dp,
                password = !showKey,
                trailing = {
                    Text(
                        text = if (showKey) "隐藏" else "显示",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .pressable(
                                onClick = { showKey = !showKey },
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                },
            )
            Spacer(Modifier.height(12.dp))

            Text(text = "模型", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiaoInput(
                    value = form.model,
                    onValueChange = { form = form.copy(model = it) },
                    modifier = Modifier.weight(1f),
                    placeholder = "模型名，如 deepseek-chat",
                    minHeight = 48.dp,
                )
                Spacer(Modifier.width(8.dp))
                val fetchShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .pressable(
                            onClick = { vm.fetchModels(form) },
                            shape = fetchShape,
                            enabled = !state.modelsLoading,
                            scaleDown = 0.94f,
                        )
                        .background(palette.primary.copy(alpha = 0.10f), fetchShape)
                        .border(1.dp, palette.primary.copy(alpha = 0.25f), fetchShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.modelsLoading) "拉取中…" else "拉取模型",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (state.modelsError.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.modelsError,
                    color = palette.danger,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            if (state.models.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.models.forEach { model ->
                        PillChip(
                            text = model,
                            selected = form.model == model,
                            onClick = { form = form.copy(model = model) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "共 ${state.models.size} 个模型，点选后记得保存配置",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "保存配置",
                icon = Icons.Rounded.Check,
                onClick = {
                    if (form.baseUrl.isBlank() || form.apiKey.isBlank() || form.model.isBlank()) {
                        vm.notify("请完整填写地址、API Key 与模型")
                    } else {
                        vm.saveConfig(form)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (state.config.isConfigured) palette.success else palette.warning),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.config.isConfigured) {
                        "当前生效：${state.config.provider.label} · ${state.config.model}"
                    } else {
                        "尚未保存可用配置"
                    },
                    color = palette.textSub,
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 用量统计（参考 Aiqyll usage） ----------------
        SectionLabel("用量统计")
        Spacer(Modifier.height(10.dp))
        val totalMessages = state.conversations.sumOf { it.messages.size }
        val totalChars = state.conversations.sumOf { c -> c.messages.sumOf { it.content.length } }
        val estTokens = (totalChars / 1.6).roundToInt()
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(text = "累计对话用量", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "本机粗估（约 1.6 字符 / token），仅作参考",
                color = palette.textFaint,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UsageTile(value = state.conversations.size.toString(), label = "会话", modifier = Modifier.weight(1f))
                UsageTile(value = totalMessages.toString(), label = "消息", modifier = Modifier.weight(1f))
                UsageTile(value = estTokens.toString(), label = "约 Tokens", modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 数据 ----------------
        SectionLabel("数据")
        Spacer(Modifier.height(10.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "清空当前对话", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "删除当前会话的消息，保留会话本身",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = "清空",
                    color = palette.danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .pressable(onClick = { vm.clearChat() }, shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "清空全部会话历史", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "删除全部会话与消息，不影响笔记、待办与配置",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = "清空",
                    color = palette.danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .pressable(onClick = { vm.clearAllConversations() }, shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 关于 ----------------
        SectionLabel("关于")
        Spacer(Modifier.height(10.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Spark,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "沐云杪AI",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "版本 0.1.0（MVP 全新重写）",
                        color = palette.textSub,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "安静的个人 AI 笔记与对话应用：界面设计沿用沐云杪风格，页面转场与微动效参考 dsh-Go 与 Aiqyll，代码全部重新实现；多供应商协议参考 Aiqyll（GPL-3.0）。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ThemeSwatch(
    palette: MiaoPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    val border by animateColorAsState(
        targetValue = if (selected) current.primary else current.hairline,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "themeBorder",
    )
    Column(
        modifier = modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f)
            .background(if (selected) current.primary.copy(alpha = 0.08f) else current.glassSoft, shape)
            .border(if (selected) 1.5.dp else 1.dp, border, shape)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = palette.name,
            color = if (selected) current.primary else current.textSub,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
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
            .clip(RoundedCornerShape(16.dp))
            .background(palette.primary.copy(alpha = 0.06f))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = palette.primary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = palette.textSub, fontSize = 11.sp, maxLines = 1)
    }
}
