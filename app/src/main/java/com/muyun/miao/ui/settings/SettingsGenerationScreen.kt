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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

/** 生成参数子页：温度 / 最大输出 tokens / 自定义指令（对所有供应商全局生效）。 */
@Composable
fun SettingsGenerationScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var tempText by remember(state.temperature) { mutableStateOf(state.temperature.toString()) }
    var maxTokText by remember(state.maxTokens) { mutableStateOf(state.maxTokens.toString()) }
    var prompt by remember(state.customPrompt) { mutableStateOf(state.customPrompt) }

    SettingsPage(
        title = "生成参数",
        subtitle = "控制模型采样与回复风格，对当前及所有供应商生效",
        onBack = onBack,
    ) {
        // 恢复：引擎模式（云端 / 本地预留）
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "引擎模式", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineMode.entries.forEach { mode ->
                    val active = state.engineMode == mode
                    val chipShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .pressable(onClick = { vm.setEngineMode(mode) }, shape = chipShape, scaleDown = 0.96f)
                            .background(
                                if (active) palette.primary.copy(alpha = 0.12f) else Color.Transparent,
                                chipShape,
                            )
                            .border(
                                1.dp,
                                if (active) palette.primary.copy(alpha = 0.35f) else palette.hairline,
                                chipShape,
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
            Spacer(Modifier.height(8.dp))
            Text(
                text = "当前支持云端流式对话（OpenAI 兼容 / Anthropic / Gemini）；本地 MNN 引擎仅预留接口。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(text = "温度 temperature（0 ~ 2）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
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
            Spacer(Modifier.height(14.dp))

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
            Spacer(Modifier.height(14.dp))

            Text(text = "自定义指令（可选）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：回答先给结论，尽量控制在 200 字内…",
                singleLine = false,
                minHeight = 96.dp,
                shape = RoundedCornerShape(18.dp),
                textStyle = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "会追加在内置人设之后，与用户记忆一起作为系统提示。",
                color = palette.textFaint,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "保存生成参数",
            icon = Icons.Rounded.Check,
            onClick = {
                val temperature = tempText.toFloatOrNull()?.coerceIn(0f, 2f) ?: 0.7f
                val maxTokens = maxTokText.toIntOrNull()?.coerceIn(1, 200_000) ?: 2048
                vm.setAiParams(temperature, maxTokens, prompt)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "当前生效：温度 ${state.temperature} · 最大 ${state.maxTokens} tokens" +
                if (state.customPrompt.isNotBlank()) " · 已填写自定义指令" else "",
            color = palette.textSub,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
