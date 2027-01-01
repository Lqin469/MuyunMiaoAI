package com.muyun.miao.ui

import com.muyun.miao.ui.common.AppDialogBackGuard
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.TavernCard
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle

/**
 * 酒馆（参考 SillyTavern / dsh-Go tavern 角色卡）：
 * 创建与选择角色卡，开始对话后系统提示注入角色设定与场景，AI 以角色身份回复；开场白自动作为首条消息。
 */
@Composable
fun TavernScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val palette = MiaoColors.current
    var editing by remember { mutableStateOf<TavernCard?>(null) }
    var deleteTarget by remember { mutableStateOf<TavernCard?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "酒馆",
            subtitle = "角色卡扮演 · 选择角色开始沉浸对话",
            onBack = onBack,
            trailing = {
                GlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "新建角色卡",
                    onClick = { editing = TavernCard() },
                )
            },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "进入角色对话后，AI 会按角色的设定、场景与口吻回复；对话中仍可使用开发沙盒、浏览器、应用自动化与系统命令。",
            color = palette.textSub,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(14.dp))

        if (state.tavernCards.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 3.dp,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text("还没有角色卡", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text("点右上角「＋」新建一个角色（名称、人设、开场白、场景），然后即可开始对话。", color = palette.textSub, fontSize = 12.sp, lineHeight = 18.sp)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.tavernCards.forEach { card ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        elevation = 4.dp,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = card.name,
                                    color = palette.text,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "角色卡 · ${state.currentConversation?.takeIf { it.tavernCardId == card.id }?.title?.let { "当前对话使用中" } ?: "可随时开始新对话"}",
                                    color = palette.primary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        if (card.scenario.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "场景：${card.scenario}",
                                color = palette.textSub,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (card.persona.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "人设：${card.persona}",
                                color = palette.textSub,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (card.greeting.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "开场白：${card.greeting}",
                                color = palette.textFaint,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PillChip(
                                text = "开始对话",
                                selected = true,
                                onClick = {
                                    val id = vm.startTavernChat(card.id)
                                    if (id != 0L) onOpenChat()
                                },
                            )
                            PillChip(text = "编辑", selected = false, onClick = { editing = card })
                            PillChip(text = "删除", selected = false, onClick = { deleteTarget = card })
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    editing?.let { card ->
        TavernEditDialog(
            initial = card,
            onDismiss = { editing = null },
            onSave = { saved ->
                vm.saveTavernCard(saved)
                editing = null
            },
        )
    }

    deleteTarget?.let { card ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除角色卡", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除角色卡「${card.name}」吗？已开始的酒馆对话仍会保留，但不再注入该角色设定。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTavernCard(card.id)
                    deleteTarget = null
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun TavernEditDialog(
    initial: TavernCard,
    onDismiss: () -> Unit,
    onSave: (TavernCard) -> Unit,
) {
    val palette = MiaoColors.current
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var persona by remember(initial.id) { mutableStateOf(initial.persona) }
    var greeting by remember(initial.id) { mutableStateOf(initial.greeting) }
    var scenario by remember(initial.id) { mutableStateOf(initial.scenario) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
        ),
    ) {
        // v0.3.15：键盘打开时返回键只收键盘，不关闭角色卡编辑弹窗
        AppDialogBackGuard(onDismiss = onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(26.dp))
                .background(palette.surface)
                .padding(18.dp),
        ) {
            Text(
                text = if (initial.id == 0L) "新建角色卡" else "编辑角色卡",
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            FieldLabel("角色名称")
            MiaoInput(
                value = name,
                onValueChange = { if (it.length <= 30) name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：山间茶馆掌柜",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            FieldLabel("角色设定（人设 / 性格 / 口吻）")
            MiaoInput(
                value = persona,
                onValueChange = { persona = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "描述角色的身份、性格、说话方式与行为准则…",
                singleLine = false,
                minHeight = 86.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            FieldLabel("开场白（进入对话后作为首条 AI 消息）")
            MiaoInput(
                value = greeting,
                onValueChange = { greeting = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "角色说的第一句话…",
                singleLine = false,
                minHeight = 70.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            FieldLabel("场景（可选）")
            MiaoInput(
                value = scenario,
                onValueChange = { scenario = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "故事发生的时间、地点与氛围…",
                singleLine = false,
                minHeight = 62.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillChip(text = "取消", selected = false, onClick = onDismiss, modifier = Modifier.weight(1f))
                PillChip(
                    text = "保存角色卡",
                    selected = true,
                    onClick = {
                        if (name.isNotBlank()) {
                            onSave(
                                initial.copy(
                                    name = name,
                                    persona = persona,
                                    greeting = greeting,
                                    scenario = scenario,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 5.dp, start = 2.dp),
    )
}
