package com.muyun.miao.ui.common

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable

/**
 * 用户记忆页：展示按使用习惯自动生成的一套记忆，支持开关与逐项微调。
 */
@Composable
fun MemoryScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "记忆库", subtitle = "根据使用习惯自动生成 · 可点击微调", onBack = onBack)
        Spacer(Modifier.height(18.dp))
        MemoryContent(state = state, vm = vm)
    }
}

/** v0.1.95：记忆内容抽成独立组件，供「个性 → 记忆」分类页直接嵌入。 */
@Composable
fun MemoryContent(
    state: MiaoUiState,
    vm: MiaoViewModel,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    // 以 state.userMemory 为 key：重新生成或保存后自动同步本地编辑态
    var memory by remember(state.userMemory) { mutableStateOf(state.userMemory) }

    Column(modifier = modifier.fillMaxWidth()) {
        // 记忆开关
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
                        text = if (state.memoryEnabled) {
                            "已开启：AI 直接遵守下方记忆，并按置顶 + 相关度注入最相关知识；对话中的长期线索会自动记录"
                        } else {
                            "已关闭：对话不参考用户记忆与知识库"
                        },
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(checked = state.memoryEnabled, onCheckedChange = { vm.setMemoryEnabled(it) })
            }
        }
        Spacer(Modifier.height(16.dp))

        // 使用习惯摘要 + 重新生成
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "使用习惯画像",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "来过 ${state.daysUsed} 天 · 知识库 ${state.knowledge.size} 条 · 待办 ${state.todos.size} 条 · 对话 ${state.conversations.size} 段 · 自动记录 ${state.userMemory.notes.lines().count { it.isNotBlank() }} 条线索",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val regenShape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .pressable(onClick = { vm.regenerateUserMemory() }, shape = regenShape, scaleDown = 0.94f)
                        .background(palette.primary.copy(alpha = 0.10f), regenShape)
                        .border(1.dp, palette.primary.copy(alpha = 0.24f), regenShape)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "重新生成",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val distillShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { vm.distillMemoryFromConversations() }, shape = distillShape, scaleDown = 0.98f)
                    .background(palette.primary.copy(alpha = 0.06f), distillShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "从最近对话提炼记忆",
                    color = palette.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "自动扫描偏好 / 习惯 / 禁忌线索",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        // 可微调字段
        SectionLabel("微调记忆（会话会按以下内容理解你）")
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MemoryField(
                label = "称呼",
                value = memory.nickname,
                placeholder = "希望 AI 怎么称呼你，例如：小林",
                onValueChange = { memory = memory.copy(nickname = it) },
            )
            MemoryField(
                label = "身份 / 使用场景",
                value = memory.identity,
                placeholder = "例如：日常以工作推进与项目整理为主",
                onValueChange = { memory = memory.copy(identity = it) },
            )
            MemoryField(
                label = "回答偏好",
                value = memory.preferences,
                placeholder = "例如：先给结论再分点说明，使用简体中文",
                onValueChange = { memory = memory.copy(preferences = it) },
                minHeight = 76.dp,
            )
            MemoryField(
                label = "使用习惯",
                value = memory.habits,
                placeholder = "自动统计的使用习惯，可手动修正",
                onValueChange = { memory = memory.copy(habits = it) },
                minHeight = 96.dp,
            )
            MemoryField(
                label = "其他长期备注",
                value = memory.notes,
                placeholder = "想让 AI 长期记住的补充信息；对话里说「记住… / 我喜欢… / 以后…」会自动追加到这里",
                onValueChange = { memory = memory.copy(notes = it) },
                minHeight = 88.dp,
            )
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "保存用户记忆",
            icon = Icons.Rounded.Check,
            onClick = { vm.updateUserMemory(memory) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (state.memoryEnabled) {
                "已开启记忆：以上内容会作为系统提示直接发送给模型，并要求 AI 遵守；知识库置顶与相关条目也会整段注入。"
            } else {
                "当前记忆已关闭：保存后在开关开启时才会生效。"
            },
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MemoryField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    minHeight: androidx.compose.ui.unit.Dp = 48.dp,
) {
    val palette = MiaoColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = palette.textSub,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        MiaoInput(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = placeholder,
            singleLine = minHeight <= 48.dp,
            minHeight = minHeight,
            shape = RoundedCornerShape(18.dp),
            containerColor = palette.surface.copy(alpha = 0.72f),
            textStyle = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
        )
    }
}
