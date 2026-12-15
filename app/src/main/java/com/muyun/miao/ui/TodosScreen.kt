package com.muyun.miao.ui

import com.muyun.miao.core.ui.MiaoIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.TodoItem
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.SubHeader
import com.muyun.miao.core.ui.pressable

@Composable
fun TodosScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var input by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("全部") }
    val all = state.todos
    val done = all.count { it.done }
    val filtered = when (filter) {
        "未完成" -> all.filter { !it.done }
        "已完成" -> all.filter { it.done }
        else -> all
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        SubHeader(
            title = "待办清单",
            onBack = onBack,
            actions = {
                if (done > 0) {
                    Text(
                        text = "清理已完成",
                        color = palette.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .pressable(
                                onClick = { vm.clearFinishedTodos() },
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            // 进度卡
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                elevation = 6.dp,
                contentPadding = PaddingValues(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TodoProgressRing(done = done, total = all.size)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (all.isEmpty()) "从一件小事开始" else "已完成 $done / ${all.size}",
                            color = palette.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                all.isEmpty() -> "在下方输入框添加今天要完成的事"
                                done == all.size -> "全部完成，给自己一点奖励"
                                else -> "还有 ${all.size - done} 项待完成，保持节奏"
                            },
                            color = palette.textSub,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiaoInput(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "添加一个待办…",
                    minHeight = 48.dp,
                    shape = RoundedCornerShape(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                GradientRoundButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "添加待办",
                    onClick = {
                        if (input.isNotBlank()) {
                            vm.addTodo(input)
                            input = ""
                        }
                    },
                    size = 48.dp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("全部", "未完成", "已完成").forEach { item ->
                    PillChip(text = item, selected = filter == item, onClick = { filter = item })
                }
            }
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    EmptyHint(
                        icon = Icons.Rounded.CheckCircle,
                        title = if (all.isEmpty()) "待办清单是空的" else "这个分组没有事项",
                        description = if (all.isEmpty()) "添加一条待办，完成后会出现在这里" else "切换上方筛选查看其它事项",
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { todo ->
                        TodoRow(
                            todo = todo,
                            onToggle = { vm.toggleTodo(todo.id) },
                            onDelete = { vm.deleteTodo(todo.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoProgressRing(done: Int, total: Int) {
    val palette = MiaoColors.current
    val target = if (total == 0) 0f else done.toFloat() / total.toFloat()
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(MiaoMotion.SETTLE_MS + 160, easing = MiaoMotion.Emphasized),
        label = "todoRing",
    )
    Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(72.dp)) {
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = palette.hairline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (animated > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(palette.primary, palette.accent, palette.primary)),
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$done",
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "/ $total",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun TodoRow(
    todo: TodoItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(22.dp)
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        elevation = 3.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .pressable(onClick = onToggle, shape = CircleShape, scaleDown = 0.85f),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = todo.done,
                    transitionSpec = {
                        (fadeIn(tween(MiaoMotion.QUICK_MS)) + scaleIn(initialScale = 0.6f, animationSpec = tween(MiaoMotion.QUICK_MS))) togetherWith
                            (fadeOut(tween(MiaoMotion.QUICK_MS - 40)) + scaleOut(targetScale = 0.8f, animationSpec = tween(MiaoMotion.QUICK_MS - 40)))
                    },
                    label = "todoCheck",
                ) { checked ->
                    Icon(
                        imageVector = if (checked) Icons.Rounded.CheckCircle else MiaoIcons.CircleOutline,
                        contentDescription = if (checked) "标记未完成" else "标记完成",
                        tint = if (checked) palette.primary else palette.textFaint,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = todo.text,
                color = if (todo.done) palette.textFaint else palette.text,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .pressable(onClick = onDelete, shape = CircleShape, scaleDown = 0.85f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "删除待办",
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
