// 参考 dsh-Go 模型编辑页（provider_model_page）：基本信息 / Token 上限 / 能力（输入类型、思考、可选档位）
// 视觉与交互口径参考，Compose 代码独立实现。
package com.muyun.miao.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.AiModelConfig
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable

private val contextPresets = listOf(32_768, 65_536, 131_072, 204_800, 262_144, 1_048_576)
private val outputPresets = listOf(8_192, 16_384, 32_768, 65_536, 131_072)

private val levelOptions = listOf(
    "low" to "低",
    "medium" to "中",
    "high" to "高",
    "xhigh" to "超高",
    "max" to "最高",
)

internal fun formatTokensShort(tokens: Int): String = when {
    tokens <= 0 -> ""
    tokens % 1_048_576 == 0 -> "${tokens / 1_048_576}M"
    tokens % 1024 == 0 -> "${tokens / 1024}K"
    else -> tokens.toString()
}

internal fun parseTokensShort(raw: String): Int? {
    val s = raw.trim().uppercase().replace(",", "").replace(" ", "")
    if (s.isEmpty()) return 0
    val m = Regex("^(\\d+(?:\\.\\d+)?)([KM]?)$").find(s) ?: return null
    val num = m.groupValues[1].toDoubleOrNull() ?: return null
    val mult = when (m.groupValues[2]) {
        "M" -> 1_048_576.0
        "K" -> 1024.0
        else -> 1.0
    }
    val v = num * mult
    return if (v > Int.MAX_VALUE.toDouble()) null else v.toInt()
}

@Composable
fun SettingsModelEditScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    providerId: Long,
    modelId: String,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val provider = state.providers.firstOrNull { it.id == providerId }
    val baseConfig = remember(providerId, modelId) {
        provider?.modelConfig(modelId) ?: AiModelConfig(id = modelId, name = modelId)
    }
    var name by remember(providerId, modelId) { mutableStateOf(baseConfig.name) }
    var contextText by remember(providerId, modelId) { mutableStateOf(formatTokensShort(baseConfig.contextTokens)) }
    var maxOutputText by remember(providerId, modelId) { mutableStateOf(formatTokensShort(baseConfig.maxOutputTokens)) }
    var inputType by remember(providerId, modelId) { mutableStateOf(baseConfig.inputTypes) }
    var thinking by remember(providerId, modelId) { mutableStateOf(baseConfig.thinking) }
    var selectedLevels by remember(providerId, modelId) {
        mutableStateOf(
            if (baseConfig.thinkingLevels.isEmpty()) {
                levelOptions.map { it.first }.toSet()
            } else {
                baseConfig.thinkingLevels.toSet()
            },
        )
    }

    fun save() {
        val ctx = parseTokensShort(contextText)
        if (ctx == null) {
            vm.notify("上下文长度格式无效，例如 128K / 1M")
            return
        }
        val maxOut = parseTokensShort(maxOutputText)
        if (maxOut == null) {
            vm.notify("最大输出格式无效，例如 32K / 128K")
            return
        }
        val levels = levelOptions.map { it.first }.filter { it in selectedLevels }
        if (thinking && levels.isEmpty()) {
            vm.notify("请至少选择一个思考档位")
            return
        }
        vm.saveModelConfig(
            providerId,
            baseConfig.copy(
                id = modelId,
                name = name.trim(),
                contextTokens = ctx,
                maxOutputTokens = maxOut,
                inputTypes = if (inputType == "text_image") "text_image" else "text",
                thinking = thinking,
                thinkingLevels = levels,
            ),
        )
        onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = name.ifBlank { modelId },
            color = palette.text,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        if (modelId.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = modelId,
                color = palette.textFaint,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(18.dp))

        // ---------------- 基本信息 ----------------
        SectionLabel("基本信息")
        Spacer(Modifier.height(8.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "名称", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "模型显示名称",
                minHeight = 50.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
        }
        Spacer(Modifier.height(18.dp))

        // ---------------- Token 上限 ----------------
        SectionLabel("Token 上限")
        Spacer(Modifier.height(8.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "上下文长度", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = contextText,
                onValueChange = { contextText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "如 128K / 1M",
                minHeight = 50.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
            Spacer(Modifier.height(10.dp))
            PresetCapsuleGrid(
                presets = contextPresets,
                selectedText = contextText.trim(),
                onPick = { contextText = formatTokensShort(it) },
            )
            Spacer(Modifier.height(16.dp))
            Text(text = "最大输出", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = maxOutputText,
                onValueChange = { maxOutputText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "如 32K / 128K",
                minHeight = 50.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
            Spacer(Modifier.height(10.dp))
            PresetCapsuleGrid(
                presets = outputPresets,
                selectedText = maxOutputText.trim(),
                onPick = { maxOutputText = formatTokensShort(it) },
            )
        }
        Spacer(Modifier.height(18.dp))

        // ---------------- 能力 ----------------
        SectionLabel("能力")
        Spacer(Modifier.height(8.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "输入类型", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.06f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("text" to "文本", "text_image" to "文本和图片").forEach { (value, label) ->
                    val selected = inputType == value
                    val fg by animateColorAsState(
                        targetValue = if (selected) palette.text else palette.textSub,
                        animationSpec = tween(MiaoMotion.QUICK_MS),
                        label = "inputTypeFg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .pressable(
                                onClick = { inputType = value },
                                shape = RoundedCornerShape(999.dp),
                                scaleDown = 0.97f,
                            )
                            .then(
                                if (selected) {
                                    Modifier
                                        .shadow(2.dp, RoundedCornerShape(999.dp), clip = false)
                                        .background(palette.surface, RoundedCornerShape(999.dp))
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "思考",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                MiaoSwitch(
                    checked = thinking,
                    onCheckedChange = { enabled ->
                        thinking = enabled
                        if (enabled && selectedLevels.isEmpty()) {
                            selectedLevels = levelOptions.map { it.first }.toSet()
                        }
                    },
                )
            }
            if (thinking) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "可选档位",
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                levelOptions.forEach { (value, label) ->
                    val checked = value in selectedLevels
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = {
                                    selectedLevels = if (checked) {
                                        selectedLevels - value
                                    } else {
                                        selectedLevels + value
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                scaleDown = 0.98f,
                            )
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (checked) palette.primary else Color.Transparent)
                                .border(
                                    width = if (checked) 0.dp else 1.5.dp,
                                    color = if (checked) palette.primary else palette.textFaint,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = label,
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "开启思考后可选择推理档位（低 / 中 / 高 / 超高 / 最高）",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton(
            text = "保存",
            onClick = { save() },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun PresetCapsuleGrid(
    presets: List<Int>,
    selectedText: String,
    onPick: (Int) -> Unit,
) {
    val palette = MiaoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { value ->
                    val label = formatTokensShort(value)
                    val selected = selectedText.equals(label, ignoreCase = true) ||
                        selectedText.equals(value.toString(), ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .pressable(
                                onClick = { onPick(value) },
                                shape = RoundedCornerShape(999.dp),
                                scaleDown = 0.95f,
                            )
                            .background(
                                if (selected) palette.primary else palette.text.copy(alpha = 0.06f),
                                RoundedCornerShape(999.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else palette.textSub,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
