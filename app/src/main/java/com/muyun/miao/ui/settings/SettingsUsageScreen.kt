package com.muyun.miao.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.pressable
import kotlin.math.roundToInt

@Composable
fun SettingsUsageScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val totalMessages = state.conversations.sumOf { it.messages.size }
    val totalChars = state.conversations.sumOf { c -> c.messages.sumOf { it.content.length } }
    val estTokens = (totalChars / 1.6).roundToInt()
    val totalTurns = state.conversations.sumOf { c -> c.messages.count { it.role == "user" } }

    SettingsPage(
        title = "用量统计",
        subtitle = "本机粗估的对话用量与云端账户余额",
        onBack = onBack,
    ) {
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
            Spacer(Modifier.height(12.dp))
            Text(
                text = "累计提问 $totalTurns 轮 · 知识库 ${state.notes.size} 条 · 待办 ${state.todos.size} 条",
                color = palette.textSub,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "云端余额",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                val refreshShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .pressable(onClick = { vm.refreshBalance() }, shape = refreshShape, scaleDown = 0.94f)
                        .background(palette.primary.copy(alpha = 0.10f), refreshShape)
                        .border(1.dp, palette.primary.copy(alpha = 0.22f), refreshShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (state.balanceLoading) "刷新中…" else "刷新余额",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                !state.config.isConfigured -> Text(
                    text = "尚未配置 AI。保存 API 地址、Key 与模型后，这里会显示账户余额。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                state.balanceLoading && state.balance == null -> Text(
                    text = "正在查询云端余额…",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
                state.balance != null -> Text(
                    text = CostEstimator.formatBalance(state.balance.amount, state.balance.currency),
                    color = palette.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                state.balanceError.isNotBlank() -> Text(
                    text = "暂无法查询余额：${state.balanceError}",
                    color = palette.danger,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "支持自动查询余额：DeepSeek、Moonshot、SiliconFlow、OpenRouter；其它服务商暂无公开接口。对话完成后会自动刷新余额。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }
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
            .background(palette.primary.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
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
