package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.ReplyTextSanitizer
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

/**
 * v0.1.91「个性」设置页：
 * 允许用户自定义 AI 回复时对自己的称呼；保存后写入用户记忆并在系统提示中按配置注入，
 * 留空表示不设置称呼，AI 输出不会添加任何固定称呼前缀。
 */
@Composable
fun SettingsPersonaScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val savedAlias = ReplyTextSanitizer.sanitizeNickname(state.userMemory.nickname)
    // 以已保存称呼为 key：保存成功或其它页面修改后同步输入框
    var alias by remember(savedAlias) { mutableStateOf(savedAlias) }
    val pending = ReplyTextSanitizer.sanitizeNickname(alias)
    val dirty = pending != savedAlias

    SettingsPage(
        title = "个性",
        subtitle = "自定义 AI 对你的称呼",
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
                    Text(
                        text = "AI 对你的称呼",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "设置后 AI 会在回复中按该称呼与你交流；留空则不添加固定称呼。",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            MiaoInput(
                value = alias,
                onValueChange = { if (it.length <= 32) alias = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：小林、老板（留空 = 不添加固定称呼）",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(16.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                leading = {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = palette.textFaint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailing = if (alias.isNotEmpty()) {
                    {
                        Text(
                            text = "清空",
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .pressable(
                                    onClick = { alias = "" },
                                    shape = RoundedCornerShape(8.dp),
                                    scaleDown = 0.92f,
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                } else null,
            )
            Spacer(Modifier.height(12.dp))
            val previewShape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(previewShape)
                    .background(palette.primary.copy(alpha = 0.08f))
                    .border(1.dp, palette.primary.copy(alpha = 0.18f), previewShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "效果预览",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (pending.isBlank()) {
                        "未设置称呼：AI 回复不会添加固定称呼"
                    } else {
                        "AI 会称呼你为「$pending」"
                    },
                    color = if (pending.isBlank()) palette.textSub else palette.primary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
            }
            if (savedAlias.isNotBlank() && dirty) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "当前已保存：$savedAlias",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            text = if (pending.isBlank()) "保存（不设置称呼）" else "保存个性",
            icon = Icons.Rounded.Check,
            onClick = { vm.setPersonaAlias(alias) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "称呼独立于「记忆功能」开关生效，只用于调整 AI 对你的称呼，不会修改其它记忆内容。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
