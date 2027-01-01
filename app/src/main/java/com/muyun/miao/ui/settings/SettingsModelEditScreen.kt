// 参考 dsh-Go 模型编辑页（provider_model_page）：基本信息 / Token 上限 / 能力（输入类型、思考、档位、默认思考强度）
// v0.1.38：按模型名自动识别支持的最大上下文/输出并给出可选预设；同一套表单复用于供应商编辑页内联弹层（初次配置即可设置参数）。
// 视觉与交互口径参考，Compose 代码独立实现。
package com.muyun.miao.ui.settings

import com.muyun.miao.ui.common.AppBackHandler

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.CloudProvider
import com.muyun.miao.core.ai.ModelCatalog
import com.muyun.miao.core.ai.ModelMetadataCatalog
import com.muyun.miao.core.model.AiModelConfig
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable

private val levelOptions = listOf(
    "low" to "低",
    "medium" to "中",
    "high" to "高",
    "xhigh" to "超高",
    "max" to "最高",
)

private val defaultEffortOptions = listOf(
    "" to "不指定",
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

/** 只列出 ≤ 模型识别上限的预设，并追加识别上限本身，供用户直接选择。 */
private fun presetChoices(limit: Int, base: List<Int>): List<Int> {
    val out = base.filter { it in 1..limit }.toMutableList()
    if (limit > 0) out.add(limit)
    return out.distinct().sorted()
}

/** 自动识别说明：上下文/输出上限 + 输入类型 + 是否支持思考。 */
private fun specSummary(modelId: String, protocol: CloudProvider, base: AiModelConfig): Triple<String, Int, Int> {
    val auto = ModelCatalog.detect(modelId, protocol)
    val ctxLimit = maxOf(auto.contextTokens, base.contextTokens)
    val outLimit = maxOf(auto.maxOutputTokens, base.maxOutputTokens).coerceAtMost(ctxLimit)
    val features = buildList {
        add(if (auto.supportsImage || base.supportsImage) "文本 + 图片" else "文本")
        if (auto.supportsThinking || base.thinking) add("支持思考")
    }.joinToString(" · ")
    val src = auto.source.takeIf { it.isNotBlank() && it != "默认值" }
    return Triple(
        "已自动识别${if (src != null) "（$src）" else ""}：上下文最高 ${formatTokensShort(ctxLimit)} · 输出最高 ${formatTokensShort(outLimit)} · $features",
        ctxLimit,
        outLimit,
    )
}

/** 模型参数表单（基础信息 / Token 上限 / 能力 / 默认思考强度），独立页与内联弹层共用。 */
@Composable
internal fun ModelParamsForm(
    modelId: String,
    protocol: CloudProvider,
    initial: AiModelConfig?,
    onMessage: (String) -> Unit,
    onSave: (AiModelConfig) -> Unit,
    modifier: Modifier = Modifier,
    showSaveButton: Boolean = true,
) {
    val palette = MiaoColors.current
    val appContext = LocalContext.current
    remember { runCatching { ModelMetadataCatalog.ensureLoaded(appContext) } }
    val baseConfig = remember(modelId, protocol, initial) { ModelCatalog.mergeConfig(modelId, protocol, initial) }
    val (summary, ctxLimit, outLimit) = remember(modelId, protocol, baseConfig) {
        specSummary(modelId, protocol, baseConfig)
    }
    val contextPresets = remember(ctxLimit) {
        presetChoices(ctxLimit, listOf(8_192, 32_768, 65_536, 131_072, 262_144, 1_048_576))
    }
    val outputPresets = remember(outLimit) {
        presetChoices(outLimit, listOf(4_096, 8_192, 16_384, 32_768, 65_536, 131_072, 262_144, 393_216))
    }
    var name by remember(modelId, initial) {
        mutableStateOf(if (baseConfig.name.isNotBlank() && baseConfig.name != modelId) baseConfig.name else "")
    }
    var contextText by remember(modelId, initial) { mutableStateOf(formatTokensShort(baseConfig.contextTokens)) }
    var inputText by remember(modelId, initial) { mutableStateOf(formatTokensShort(baseConfig.inputTokens)) }
    var maxOutputText by remember(modelId, initial) { mutableStateOf(formatTokensShort(baseConfig.maxOutputTokens)) }
    var inputType by remember(modelId, initial) { mutableStateOf(baseConfig.inputTypes) }
    var thinking by remember(modelId, initial) { mutableStateOf(baseConfig.thinking) }
    var selectedLevels by remember(modelId, initial) {
        mutableStateOf(
            if (baseConfig.thinkingLevels.isEmpty()) {
                levelOptions.map { it.first }.toSet()
            } else {
                baseConfig.thinkingLevels.toSet()
            },
        )
    }
    var defaultEffort by remember(modelId, initial) {
        mutableStateOf(baseConfig.defaultEffort.takeIf { it in baseConfig.thinkingLevels } ?: "")
    }

    fun useRecommended() {
        contextText = formatTokensShort(ctxLimit)
        inputText = ""
        maxOutputText = formatTokensShort(outLimit)
        val auto = ModelCatalog.detect(modelId, protocol)
        inputType = if (auto.supportsImage) "text_image" else "text"
        thinking = auto.supportsThinking
        if (auto.supportsThinking) {
            selectedLevels = auto.thinkingLevels.ifEmpty { levelOptions.map { it.first } }.toSet()
        }
        defaultEffort = ""
    }

    /** 跟随自动（参考 Aiqyll「跟随自动」）：清空三项数值，保存时按接口元数据/内置识别上限补齐。 */
    fun followAuto() {
        contextText = ""
        inputText = ""
        maxOutputText = ""
    }

    fun save() {
        val ctxParsed = parseTokensShort(contextText)
        if (ctxParsed == null) {
            onMessage("上下文长度格式无效，例如 128K / 1M")
            return
        }
        val inputParsed = parseTokensShort(inputText)
        if (inputParsed == null) {
            onMessage("输入上限格式无效，例如 128K / 1M（留空=跟随自动）")
            return
        }
        val outParsed = parseTokensShort(maxOutputText)
        if (outParsed == null) {
            onMessage("最大输出格式无效，例如 8K / 64K")
            return
        }
        // v0.1.53 防呆：限制合理边界，避免误填 3/999999999 这类无效 Token 上限；越界直接给出原因
        val ctx = ctxParsed.takeIf { it > 0 } ?: 0
        val input = inputParsed.takeIf { it > 0 } ?: 0
        val out = outParsed.takeIf { it > 0 } ?: 0
        if (ctx > 10_485_760) {
            onMessage("上下文长度过大（最多 10M = 10485760 tokens）")
            return
        }
        if (ctx in 1..1023) {
            onMessage("上下文长度不能小于 1K（1024 tokens）；留空表示跟随自动识别")
            return
        }
        if (input in 1..255) {
            onMessage("输入上限不能小于 256 tokens；留空表示跟随上下文窗口")
            return
        }
        if (out in 1..255) {
            onMessage("最大输出不能小于 256 tokens；留空表示跟随自动识别")
            return
        }
        if (input > 10_485_760 || out > 10_485_760) {
            onMessage("输入/输出上限不能超过 10M tokens")
            return
        }
        val ctxRef = ctx.takeIf { it > 0 } ?: ctxLimit
        if (input > 0 && ctxRef > 0 && input > ctxRef) {
            onMessage("输入上限（${formatTokensShort(input)}）不能大于上下文长度（${formatTokensShort(ctxRef)}）")
            return
        }
        if (out > 0 && ctxRef > 0 && out > ctxRef) {
            onMessage("最大输出（${formatTokensShort(out)}）不能大于上下文长度（${formatTokensShort(ctxRef)}）")
            return
        }
        val capCtx = ctx.takeIf { it > 0 } ?: ctxLimit
        val inputCap = (inputParsed.takeIf { it > 0 } ?: 0).coerceAtMost(capCtx)
        val outCap = (outParsed.takeIf { it > 0 } ?: 0).coerceAtMost(capCtx)
        val levels = levelOptions.map { it.first }.filter { it in selectedLevels }
        if (thinking && levels.isEmpty()) {
            onMessage("请至少选择一个思考档位")
            return
        }
        onSave(
            AiModelConfig(
                id = modelId,
                name = name.trim(),
                contextTokens = ctx,
                inputTokens = inputCap,
                maxOutputTokens = outCap,
                inputTypes = if (inputType == "text_image") "text_image" else "text",
                thinking = thinking,
                thinkingLevels = if (thinking) levels else baseConfig.thinkingLevels.ifEmpty { levelOptions.map { it.first } },
                defaultEffort = if (thinking && defaultEffort in levels) defaultEffort else "",
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // ---------------- 自动识别提示 ----------------
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            elevation = 2.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = summary,
                    color = palette.textSub,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "跟随自动",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .pressable(onClick = { followAuto() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.93f)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Text(
                    text = "用推荐",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .pressable(onClick = { useRecommended() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.93f)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))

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
                placeholder = "模型显示名称（留空显示模型 id）",
                minHeight = 50.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
        }
        Spacer(Modifier.height(16.dp))

        // ---------------- Token 上限 ----------------
        SectionLabel("Token 上限")
        Spacer(Modifier.height(8.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = "上下文长度（可选上限 ${formatTokensShort(ctxLimit)}）",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = contextText,
                onValueChange = { contextText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "如 128K / 1M",
                minHeight = 48.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
            Spacer(Modifier.height(8.dp))
            PresetCapsuleGrid(
                presets = contextPresets,
                selectedText = contextText.trim(),
                onPick = { contextText = formatTokensShort(it) },
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "输入上限（可选，留空=跟随上下文窗口）",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "如 128K；留空跟随自动（当前 ${formatTokensShort(ctxLimit)}）",
                minHeight = 48.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "总窗口 / 输入上限 / 输出上限三项独立；用于按输入上限裁剪历史消息并预留输出预算（参考 Aiqyll ModelContextPolicy）。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "最大输出（可选上限 ${formatTokensShort(outLimit)}）",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = maxOutputText,
                onValueChange = { maxOutputText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "如 8K / 64K",
                minHeight = 48.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            )
            Spacer(Modifier.height(8.dp))
            PresetCapsuleGrid(
                presets = outputPresets,
                selectedText = maxOutputText.trim(),
                onPick = { maxOutputText = formatTokensShort(it) },
            )
        }
        Spacer(Modifier.height(16.dp))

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
                        if (!enabled) defaultEffort = ""
                    },
                )
            }
            if (thinking) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "可选档位",
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    levelOptions.forEach { (value, label) ->
                        val checked = value in selectedLevels
                        PillChip(
                            text = label,
                            selected = checked,
                            onClick = {
                                selectedLevels = if (checked) selectedLevels - value else selectedLevels + value
                                if (value == defaultEffort && !checked) defaultEffort = ""
                            },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "默认思考强度（未在会话内单独选择时生效）",
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    defaultEffortOptions.forEach { (value, label) ->
                        if (value.isNotEmpty() && value !in selectedLevels) return@forEach
                        PillChip(
                            text = label,
                            selected = defaultEffort == value,
                            onClick = { defaultEffort = value },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "开启思考后可选择推理档位（低 / 中 / 高 / 超高 / 最高）与默认思考强度",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
        if (showSaveButton) {
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = "保存模型参数",
                onClick = { save() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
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
        provider?.modelConfigs?.firstOrNull { it.id == modelId }
    }
    val displayName = remember(providerId, modelId, baseConfig) {
        baseConfig?.name?.takeIf { it.isNotBlank() } ?: modelId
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
            text = displayName,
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
        ModelParamsForm(
            modelId = modelId,
            protocol = provider?.protocol ?: CloudProvider.OPENAI,
            initial = baseConfig,
            onMessage = { vm.notify(it) },
            onSave = { cfg ->
                vm.saveModelConfig(providerId, cfg)
                onBack()
            },
        )
        Spacer(Modifier.height(28.dp))
    }
}

/** 供应商编辑页内联模型参数弹层：新建供应商/首次拉取模型时也能直接配置上下文、输出、能力与思考强度。 */
@Composable
internal fun ModelConfigSheet(
    modelId: String,
    protocol: CloudProvider,
    initial: AiModelConfig?,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
    onSave: (AiModelConfig) -> Unit,
) {
    val palette = MiaoColors.current
    AppBackHandler { onDismiss() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x52101420))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(palette.surface)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.22f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "模型参数",
                        color = palette.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = modelId,
                        color = palette.textFaint,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .pressable(onClick = onDismiss, shape = CircleShape, scaleDown = 0.88f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = palette.textSub,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 18.dp),
            ) {
                ModelParamsForm(
                    modelId = modelId,
                    protocol = protocol,
                    initial = initial,
                    onMessage = onMessage,
                    onSave = onSave,
                )
            }
        }
    }
}

@Composable
private fun PresetCapsuleGrid(
    presets: List<Int>,
    selectedText: String,
    onPick: (Int) -> Unit,
) {
    val palette = MiaoColors.current
    if (presets.isEmpty()) return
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
