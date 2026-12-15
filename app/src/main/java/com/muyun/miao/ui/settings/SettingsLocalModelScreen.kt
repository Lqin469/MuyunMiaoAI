// 本地模型参数设置（替换原「生成参数」入口）：
// 模型文件（SAF 选择，持久授权）、推理后端、线程数、上下文长度、最大输出、温度与 Top-P。
// 当前版本本地推理引擎仍是预留接口，参数会立即保存，接入后生效。
package com.muyun.miao.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.LocalModelConfig
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable
import java.util.Locale
import kotlin.math.roundToInt

private val LocalContextOptions = listOf(512, 1024, 2048, 4096, 8192)
private val LocalOutputOptions = listOf(256, 512, 1024, 2048, 4096)

@Composable
fun SettingsLocalModelScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val cfg = state.localModel
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            vm.setLocalModelPath(uri.toString())
            vm.notify("已选择模型文件")
        }
    }

    SettingsPage(
        title = "本地模型参数",
        subtitle = "模型文件、线程、上下文与采样参数",
        onBack = onBack,
    ) {
        // —— 模型文件 ——
        SettingsGroupLabel("模型文件")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = if (cfg.isConfigured) localModelDisplayName(cfg.path) else "未选择模型文件",
                color = if (cfg.isConfigured) palette.text else palette.textFaint,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LocalModelButton(
                    text = if (cfg.isConfigured) "更换文件" else "选择模型文件",
                    primary = true,
                    onClick = {
                        runCatching { picker.launch(arrayOf("*/*")) }
                            .onFailure { vm.notify("无法打开文件选择器") }
                    },
                )
                if (cfg.isConfigured) {
                    LocalModelButton(
                        text = "清除",
                        primary = false,
                        onClick = { vm.setLocalModelPath("") },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // —— 推理设置 ——
        SettingsGroupLabel("推理设置")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            LabeledRow(label = "推理后端") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PillChip(
                        text = "CPU",
                        selected = cfg.backend == "cpu",
                        onClick = { vm.setLocalModel(cfg.copy(backend = "cpu")) },
                    )
                    PillChip(
                        text = "GPU",
                        selected = cfg.backend == "gpu",
                        onClick = { vm.setLocalModel(cfg.copy(backend = "gpu")) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LocalParamSlider(
                label = "线程数",
                valueText = "${cfg.threads} 线程",
                value = cfg.threads.toFloat(),
                range = 1f..8f,
                steps = 6,
                onChange = { vm.setLocalModel(cfg.copy(threads = it.roundToInt())) },
            )
            Spacer(Modifier.height(8.dp))
            Text("上下文长度", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LocalContextOptions.forEach { tokens ->
                    PillChip(
                        text = formatK(tokens),
                        selected = cfg.contextTokens == tokens,
                        onClick = { vm.setLocalModel(cfg.copy(contextTokens = tokens)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("最大输出", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LocalOutputOptions.forEach { tokens ->
                    PillChip(
                        text = formatK(tokens),
                        selected = cfg.maxTokens == tokens,
                        onClick = { vm.setLocalModel(cfg.copy(maxTokens = tokens)) },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // —— 采样参数 ——
        SettingsGroupLabel("采样参数")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            LocalParamSlider(
                label = "温度",
                valueText = String.format(Locale.US, "%.2f", cfg.temperature),
                value = cfg.temperature,
                range = 0f..1.5f,
                onChange = { vm.setLocalModel(cfg.copy(temperature = it)) },
            )
            Spacer(Modifier.height(6.dp))
            LocalParamSlider(
                label = "Top-P",
                valueText = String.format(Locale.US, "%.2f", cfg.topP),
                value = cfg.topP,
                range = 0.1f..1f,
                onChange = { vm.setLocalModel(cfg.copy(topP = it)) },
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "参数自动保存；当前版本本地引擎尚未接入，接入后生效。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

private fun localModelDisplayName(path: String): String {
    if (path.isBlank()) return ""
    return if (path.startsWith("content://")) {
        val raw = path.substringAfterLast("/").substringAfterLast("%2F")
        Uri.decode(raw).ifBlank { path }
    } else {
        path.substringAfterLast('/')
    }
}

private fun formatK(tokens: Int): String = when {
    tokens >= 1024 * 1024 -> "${tokens / (1024 * 1024)}M"
    tokens >= 1024 -> "${tokens / 1024}K"
    else -> tokens.toString()
}

@Composable
private fun LabeledRow(label: String, trailing: @Composable () -> Unit) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun LocalParamSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    val palette = MiaoColors.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(text = valueText, color = palette.textSub, fontSize = 12.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = palette.primary,
                activeTrackColor = palette.primary,
                inactiveTrackColor = palette.text.copy(alpha = 0.12f),
            ),
        )
    }
}

@Composable
private fun LocalModelButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(38.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f)
            .then(
                if (primary) {
                    Modifier.clip(shape).background(palette.primary, shape)
                } else {
                    Modifier
                        .clip(shape)
                        .background(palette.surface.copy(alpha = 0.85f))
                        .border(1.dp, palette.hairline, shape)
                },
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) Color.White else palette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
