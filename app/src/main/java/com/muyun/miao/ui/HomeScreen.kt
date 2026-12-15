package com.muyun.miao.ui

import com.muyun.miao.core.ui.MiaoIcons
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.pressable
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenEditor: (Long?) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTodos: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val palette = MiaoColors.current
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }
    val dateText = remember {
        SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(Date())
    }
    val doneCount = state.todos.count { it.done }
    val pendingTodos = state.todos.filter { !it.done }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$greeting，欢迎回来",
                        color = palette.textSub,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "沐云杪 AI 笔记",
                        color = palette.text,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(text = dateText, color = palette.textFaint, fontSize = 12.sp)
                }
                // 品牌圆形徽标
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(8.dp, CircleShape, clip = false, ambientColor = palette.primary.copy(alpha = 0.3f))
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Spark,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        item { HeroCard(onNewNote = { onOpenEditor(null) }, onAskAi = onOpenChat) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(value = state.notes.size.toString(), label = "笔记", modifier = Modifier.weight(1f))
                StatTile(value = "$doneCount/${state.todos.size}", label = "待办完成", modifier = Modifier.weight(1f))
                StatTile(
                    value = state.messages.count { it.role == "user" }.toString(),
                    label = "对话提问",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    icon = Icons.Rounded.Edit,
                    label = "全部笔记",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenNotes,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionRow(title = "待办", actionText = "查看全部 ›", onAction = onOpenTodos)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    elevation = 5.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (pendingTodos.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressable(onClick = onOpenTodos, shape = RoundedCornerShape(14.dp))
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (state.todos.isEmpty()) "还没有待办，点这里添加" else "待办都完成啦，休息一下",
                                color = palette.textSub,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        pendingTodos.take(3).forEachIndexed { index, todo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressable(onClick = { vm.toggleTodo(todo.id) }, shape = RoundedCornerShape(14.dp))
                                    .padding(vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = MiaoIcons.CircleOutline,
                                    contentDescription = "完成",
                                    tint = palette.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = todo.text,
                                    color = palette.text,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (index < pendingTodos.take(3).lastIndex) {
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

        item {
            SectionRow(title = "最近笔记", actionText = "全部笔记 ›", onAction = onOpenNotes)
        }

        if (state.notes.isEmpty()) {
            item {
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "写下第一篇笔记",
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "随手记录，AI 对话会记住最近内容",
                                color = palette.textFaint,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        } else {
            items(state.notes.take(3), key = { it.id }) { note: Note ->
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
private fun HeroCard(
    onNewNote: () -> Unit,
    onAskAi: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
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
        modifier = modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.95f),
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
                    .clip(CircleShape)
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
