package com.muyun.miao.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.List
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.TodoItem
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.manual.tourAnchor

/**
 * 常规首页：笔记与待办直接在本页操作（快速添加 / 点按勾选 / 点开编辑），
 * 并保留 Hero 与快捷入口；知识库、记忆库从侧边抽屉进入。
 */
@Composable
fun HomeScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenEditor: (Long?) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTodos: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenWorkspace: () -> Unit = {},
) {
    val palette = MiaoColors.current
    var todoInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    val doneCount = state.todos.count { it.done }
    val orderedTodos = state.todos.sortedBy { it.done }.take(5)
    val recentNotes = state.notes.take(4)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        // 顶部留出悬浮磨砂顶栏高度（内容可滚动到顶栏下方透出模糊效果）
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 恢复 Hero 快捷卡（新建笔记 / 问 AI）
        item { HeroCard(onNewNote = { onOpenEditor(null) }, onAskAi = onOpenChat) }

        // 概览统计
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatTile(value = state.notes.size.toString(), label = "笔记", modifier = Modifier.weight(1f))
                StatTile(value = "$doneCount/${state.todos.size}", label = "待办完成", modifier = Modifier.weight(1f))
                StatTile(
                    value = state.conversations.sumOf { c -> c.messages.count { it.role == "user" } }.toString(),
                    label = "对话提问",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 恢复快捷入口行（待办清单 / 问 AI / 全部笔记）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QuickAction(
                    icon = Icons.Rounded.CheckCircle,
                    label = "待办清单",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTodos,
                )
                QuickAction(
                    icon = MiaoIcons.Spark,
                    label = "问 AI",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenChat,
                )
                QuickAction(
                    icon = Icons.Rounded.List,
                    label = "全部笔记",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenNotes,
                )
            }
        }

        // 开发沙盒入口（内置开发环境 · Mychangwu）
        item {
            val wsShape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = onOpenWorkspace, shape = wsShape, scaleDown = 0.97f)
                    .clip(wsShape)
                    .background(palette.primary.copy(alpha = 0.08f))
                    .border(1.dp, palette.primary.copy(alpha = 0.16f), wsShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Grid,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "开发沙盒 · Mychangwu",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "AI 内置开发环境产物分类存放，点击预览 / 运行",
                        color = palette.textSub,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = "打开开发沙盒",
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // ---------------- 待办：直接在本页添加 / 勾选 ----------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionRow(title = "待办", actionText = "管理 ›", onAction = onOpenTodos)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiaoInput(
                        value = todoInput,
                        onValueChange = { todoInput = it },
                        modifier = Modifier.weight(1f),
                        placeholder = "添加待办，点右侧 + 直接加入…",
                        minHeight = 46.dp,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    GradientRoundButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "添加待办",
                        onClick = {
                            if (todoInput.isNotBlank()) {
                                vm.addTodo(todoInput)
                                todoInput = ""
                            }
                        },
                        size = 46.dp,
                    )
                }
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (orderedTodos.isEmpty()) {
                        Text(
                            text = "还没有待办，在上方输入一条即可直接加入",
                            color = palette.textSub,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        orderedTodos.forEachIndexed { index, todo ->
                            InlineTodoRow(
                                todo = todo,
                                onToggle = { vm.toggleTodo(todo.id) },
                            )
                            if (index < orderedTodos.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(palette.hairline),
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------------- 笔记：直接在本页快速记录 / 点开编辑 ----------------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionRow(title = "笔记", actionText = "全部 ›", onAction = onOpenNotes)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiaoInput(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        modifier = Modifier.weight(1f),
                        placeholder = "快速记录一条笔记，点 + 直接保存…",
                        minHeight = 46.dp,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    GradientRoundButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "快速记录笔记",
                        onClick = {
                            if (noteInput.isNotBlank()) {
                                vm.quickAddNote(noteInput)
                                noteInput = ""
                            }
                        },
                        size = 46.dp,
                    )
                }
                if (recentNotes.isEmpty()) {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(onClick = { onOpenEditor(null) }, shape = RoundedCornerShape(24.dp)),
                        shape = RoundedCornerShape(24.dp),
                        elevation = 5.dp,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "笔记还是空的",
                                    color = palette.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "在上方输入即可记录，或点这里打开完整编辑",
                                    color = palette.textFaint,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (recentNotes.isNotEmpty()) {
            items(recentNotes, key = { it.id }) { note: Note ->
                NoteCard(
                    note = note,
                    onClick = { onOpenEditor(note.id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun InlineTodoRow(
    todo: TodoItem,
    onToggle: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onToggle, shape = RoundedCornerShape(12.dp), scaleDown = 0.99f)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (todo.done) Icons.Rounded.CheckCircle else MiaoIcons.CircleOutline,
            contentDescription = if (todo.done) "标记未完成" else "标记完成",
            tint = if (todo.done) palette.primary else palette.textFaint,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = todo.text,
            color = if (todo.done) palette.textFaint else palette.text,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HeroCard(
    onNewNote: () -> Unit,
    onAskAi: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .tourAnchor("home.hero")
            .shadow(
                elevation = 14.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.32f),
                spotColor = palette.primary.copy(alpha = 0.26f),
            )
            .clip(shape)
            .background(Brush.linearGradient(listOf(palette.primary, palette.primaryDeep))),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.width * 0.34f,
                center = Offset(size.width * 0.94f, size.height * 0.02f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = size.width * 0.22f,
                center = Offset(size.width * 0.72f, size.height * 1.05f),
            )
        }
        Column(modifier = Modifier.padding(22.dp)) {
            Text(
                text = "今天想记点什么？",
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "笔记、待办与 AI 对话，都在这一处",
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroMiniButton(
                    text = "新建笔记",
                    icon = Icons.Rounded.Add,
                    filled = true,
                    onClick = onNewNote,
                )
                HeroMiniButton(
                    text = "问 AI",
                    icon = MiaoIcons.Spark,
                    filled = false,
                    onClick = onAskAi,
                )
            }
        }
    }
}

@Composable
private fun HeroMiniButton(
    text: String,
    icon: ImageVector,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (filled) Color.White else Color.White.copy(alpha = 0.18f)
    val fg = if (filled) MiaoColors.current.primary else Color.White
    Row(
        modifier = Modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.94f)
            .background(bg, shape)
            .border(1.dp, Color.White.copy(alpha = if (filled) 0.0f else 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(22.dp)
    GlassCard(
        modifier = modifier.pressable(onClick = onClick, shape = shape, scaleDown = 0.95f),
        shape = shape,
        elevation = 4.dp,
        contentPadding = PaddingValues(vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(palette.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
