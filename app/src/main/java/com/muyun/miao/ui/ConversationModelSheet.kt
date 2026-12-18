// 当前会话模型选择底部弹层（点击顶栏「云端」胶囊打开）：
// 参考 Aiqyll ChatModelSheet + ReasoningEffortSelector：
// - 选择当前对话使用的供应商配置/API（或跟随全局默认）
// - 选择当前对话使用的模型
// - 选择思考强度（默认/关闭/低/中/高/很高/最高）
// - 底部入口直达 AI 设置管理 API 配置与 Key
package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.model.ReasoningEffortOptions
import com.muyun.miao.core.model.reasoningEffortLabel
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable

@Composable
fun ConversationModelSheet(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onDismiss: () -> Unit,
    onOpenApiSettings: () -> Unit,
) {
    val palette = MiaoColors.current
    val conv = state.currentConversation
    val selectedProviderId = conv?.providerId?.takeIf { id ->
        id != 0L && state.providers.any { it.id == id && it.isConfigured }
    } ?: 0L
    val effective = state.effectiveProvider
    val globalProvider = state.activeProvider
    val currentModel = state.config.model
    val effort = conv?.reasoningEffort.orEmpty().trim().lowercase()
    val models = remember(effective?.id, effective?.models, effective?.model, currentModel) {
        buildList {
            addAll(effective?.models.orEmpty())
            effective?.model?.takeIf { it.isNotBlank() }?.let { add(it) }
            currentModel.takeIf { it.isNotBlank() }?.let { add(it) }
        }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.24f),
                spotColor = palette.primary.copy(alpha = 0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "当前会话模型", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "模型 ${currentModel.ifBlank { "未配置" }} · 思考 ${reasoningEffortLabel(effort)} · 配置 ${effective?.name?.ifBlank { effective.protocol.label } ?: "未配置"}",
                    color = palette.textSub,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (state.engineMode == EngineMode.LOCAL) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "当前为本地模式：长按右上角云端胶囊可切回云端",
                color = palette.warning,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SheetLabel("使用的配置 / API")
            ConfigPickRow(
                title = "跟随全局默认",
                subtitle = "全局：${globalProvider?.name?.ifBlank { globalProvider.protocol.label } ?: "未配置"} · ${globalProvider?.model.orEmpty().ifBlank { "无模型" }}",
                selected = selectedProviderId == 0L,
                onClick = { vm.setConversationModel(0L, "") },
            )
            state.providers.forEach { provider ->
                ConfigPickRow(
                    title = provider.name.ifBlank { provider.protocol.label },
                    subtitle = buildString {
                        append(provider.protocol.label)
                        append(" · ")
                        append(provider.model.ifBlank { "未选模型" })
                        if (!provider.isConfigured) append(" · 未配置")
                    },
                    selected = selectedProviderId == provider.id,
                    dimmed = !provider.isConfigured,
                    onClick = { vm.setConversationModel(provider.id, "") },
                )
            }
            if (state.providers.isEmpty()) {
                Text(
                    text = "还没有 API 配置，点下方「管理 API 配置」添加供应商与 Key。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            SheetLabel("当前对话模型")
            if (effective == null || models.isEmpty()) {
                Text(
                    text = "请先配置可用的 API 供应商与模型。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            } else {
                models.forEach { model ->
                    ConfigPickRow(
                        title = model,
                        subtitle = effective.name.ifBlank { effective.protocol.label } + " · " + effective.protocol.label,
                        selected = model == currentModel,
                        onClick = { vm.setConversationModel(selectedProviderId, model) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SheetLabel("思考强度")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReasoningEffortOptions.forEach { (value, label) ->
                    PillChip(
                        text = label,
                        selected = effort == value,
                        onClick = { vm.setConversationReasoningEffort(value) },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "思考强度随本次会话请求发送（按 OpenAI / Anthropic / Gemini 协议自动归一化）；默认不发送该参数。",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.hairline),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    onClick = {
                        onDismiss()
                        onOpenApiSettings()
                    },
                    shape = RoundedCornerShape(12.dp),
                    scaleDown = 0.98f,
                )
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "管理 API 配置 / Key / 模型参数",
                color = palette.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
    )
}

@Composable
private fun ConfigPickRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    dimmed: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(14.dp), scaleDown = 0.98f)
            .background(
                if (selected) palette.primary.copy(alpha = 0.08f) else Color.Transparent,
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (selected) palette.primary.copy(alpha = 0.12f) else palette.text.copy(alpha = 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "已选择",
                    tint = palette.primary,
                    modifier = Modifier.size(17.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (dimmed) palette.textFaint else palette.textSub.copy(alpha = 0.5f)),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // v0.1.45：长模型名/供应商名不再截断，文本区可左右滑动查看完整内容
        Column(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
        ) {
            Text(
                text = title,
                color = when {
                    selected -> palette.primary
                    dimmed -> palette.textFaint
                    else -> palette.text
                },
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = subtitle,
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
