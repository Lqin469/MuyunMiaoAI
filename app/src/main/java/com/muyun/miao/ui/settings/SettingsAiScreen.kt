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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CloudProvider
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

@Composable
fun SettingsAiScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var form by remember { mutableStateOf(state.config) }
    var showKey by remember { mutableStateOf(false) }
    var tempText by remember { mutableStateOf(state.config.temperature.toString()) }
    var maxTokText by remember { mutableStateOf(state.config.maxTokens.toString()) }

    fun syncParamTexts(cfg: com.muyun.miao.core.model.AiConfig) {
        tempText = cfg.temperature.toString()
        maxTokText = cfg.maxTokens.toString()
    }

    SettingsPage(
        title = "AI 引擎与参数",
        subtitle = "服务商、密钥、模型与生成参数（保存在本机，仅用于请求所选服务商）",
        onBack = onBack,
    ) {
        // ---------------- 引擎模式 ----------------
        SettingsGroupLabel("引擎模式")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(16.dp),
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
                text = "当前支持云端流式对话（OpenAI 兼容 / Anthropic / Gemini）；本地 MNN 引擎已预留接口。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        // ---------------- 云端 API 配置 ----------------
        SettingsGroupLabel("云端 API 配置")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            elevation = 6.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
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

            // ---------------- 生成参数 ----------------
            Text(text = "温度 temperature（0 ~ 2）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("0.2" to "稳定", "0.7" to "均衡", "1.0" to "发散", "1.5" to "创意").forEach { (value, label) ->
                    PillChip(
                        text = "$value · $label",
                        selected = tempText == value,
                        onClick = { tempText = value },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = tempText,
                onValueChange = { tempText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(4) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "0.7",
                minHeight = 48.dp,
                keyboardType = KeyboardType.Decimal,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "越低越稳定严谨，越高越发散有创意；默认 0.7。",
                color = palette.textFaint,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(12.dp))

            Text(text = "最大输出 tokens", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = maxTokText,
                onValueChange = { maxTokText = it.filter { ch -> ch.isDigit() }.take(6) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "2048",
                minHeight = 48.dp,
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "单次回复长度上限；Anthropic 必填，默认 2048。",
                color = palette.textFaint,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(12.dp))

            Text(text = "自定义指令（可选）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = form.customPrompt,
                onValueChange = { form = form.copy(customPrompt = it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：回答先给结论，尽量控制在 200 字内…",
                singleLine = false,
                minHeight = 88.dp,
                shape = RoundedCornerShape(18.dp),
                textStyle = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "会追加在内置人设之后，与用户记忆一起作为系统提示。",
                color = palette.textFaint,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(16.dp))

            PrimaryButton(
                text = "保存 AI 参数",
                icon = Icons.Rounded.Check,
                onClick = {
                    if (form.baseUrl.isBlank() || form.apiKey.isBlank() || form.model.isBlank()) {
                        vm.notify("请完整填写地址、API Key 与模型")
                    } else {
                        val temperature = tempText.toFloatOrNull()?.coerceIn(0f, 2f) ?: 0.7f
                        val maxTokens = maxTokText.toIntOrNull()?.coerceIn(1, 200_000) ?: 2048
                        val clean = form.copy(temperature = temperature, maxTokens = maxTokens)
                        syncParamTexts(clean)
                        vm.saveConfig(clean)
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
                        "当前生效：${state.config.provider.label} · ${state.config.model} · 温度 ${state.config.temperature} · 最大 ${state.config.maxTokens} tokens"
                    } else {
                        "尚未保存可用配置"
                    },
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
    }
}
