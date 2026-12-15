package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch

@Composable
fun SettingsConversationScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    SettingsPage(
        title = "对话与记忆",
        subtitle = "控制上下文记忆与思考过程的展示方式",
        onBack = onBack,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "记忆功能", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "开启后对话会参考用户记忆与知识库最近 5 条摘要；可在「用户记忆」中微调",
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
        Spacer(Modifier.height(16.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 3.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(
                text = if (state.memoryEnabled) "记忆当前已开启：对话会自然贴合你的称呼、偏好与使用习惯。" else "记忆当前已关闭：对话不会参考用户记忆与知识库摘要。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}
