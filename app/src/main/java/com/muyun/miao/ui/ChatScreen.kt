package com.muyun.miao.ui

import com.muyun.miao.core.ui.MiaoIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val suggestions = listOf(
    "今天有什么安排？",
    "帮我记住一件事",
    "帮我整理最近的知识",
)

@Composable
fun ChatScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenSettings: () -> Unit,
) {
    val palette = MiaoColors.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    // 新消息/流式增量时滚到底部
    val scrollSignal = state.messages.size to (state.messages.lastOrNull()?.content?.length ?: 0)
    LaunchedEffect(scrollSignal) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        if (state.messages.isEmpty()) {
            WelcomePane(
                memoryEnabled = state.memoryEnabled,
                onSuggestion = { text -> vm.sendMessage(text) },
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.messages, key = { it.id }) { message ->
                    MessageBubble(message = message, showReasoning = state.showReasoning, modifier = Modifier.animateItem())
                }
            }
        }

        // 本轮对话费用提示（红色小字；点击或新会话后消失）
        val turnCost = state.lastTurnCost?.takeIf { it.conversationId == state.currentConversationId }
        AnimatedVisibility(
            visible = turnCost != null,
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + slideInVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it / 2 },
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            if (turnCost != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .pressable(onClick = { vm.dismissTurnCost() }, shape = RoundedCornerShape(8.dp), scaleDown = 0.99f)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "本轮对话消耗 ${CostEstimator.formatCost(turnCost.cost, turnCost.currency)}",
                        color = palette.danger,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "· 输入 ${turnCost.inputTokens} / 输出 ${turnCost.outputTokens} tokens · 点击关闭",
                        color = palette.danger.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 底部输入区（dsh-Go 风格玻璃胶囊）
        val expanded = focused || input.contains('\n') || input.length > 22 || menuOpen
        Composer(
            state = state,
            input = input,
            expanded = expanded,
            menuOpen = menuOpen,
            onInputChange = { input = it },
            onFocusChange = { focused = it },
            onToggleMenu = { menuOpen = !menuOpen },
            onSend = {
                val text = input.trim()
                if (text.isNotEmpty()) {
                    input = ""
                    vm.sendMessage(text)
                }
            },
            onStop = { vm.stopGeneration() },
            onClearChat = {
                menuOpen = false
                vm.newConversation()
            },
            onOpenSettings = {
                menuOpen = false
                onOpenSettings()
            },
            onUsageClick = { vm.notify(usageSummary(state)) },
            onMemoryToggle = { vm.setMemoryEnabled(!state.memoryEnabled) },
            onMicClick = { vm.notify("语音输入将在后续版本支持") },
        )
        Spacer(Modifier.height(6.dp))
    }
}

private fun usageSummary(state: MiaoUiState): String {
    val turns = state.messages.count { it.role == "user" }
    val chars = state.messages.sumOf { it.content.length }
    val tokens = (chars / 1.6).roundToInt()
    return "当前对话 $turns 轮 · 约 $tokens tokens · 记忆${if (state.memoryEnabled) "开启" else "关闭"}"
}

@Composable
private fun WelcomePane(
    memoryEnabled: Boolean,
    onSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }
    val dateText = remember { SimpleDateFormat("M月d日 E", Locale.CHINA).format(Date()) }

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 参考图：居中紫渐变问候语 + 日期
        Text(
            text = "$greeting。",
            style = TextStyle(
                brush = Brush.linearGradient(listOf(palette.primary, palette.primaryDeep, palette.accent)),
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(text = dateText, color = palette.textSub, fontSize = 14.sp)
        Spacer(Modifier.height(36.dp))
        // 参考图：居中竖排白色建议卡（左侧圆点 + 文案）
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            suggestions.take(3).forEach { text ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .pressable(onClick = { onSuggestion(text) }, shape = shape, scaleDown = 0.96f)
                        .shadow(
                            elevation = 3.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = palette.primary.copy(alpha = 0.12f),
                            spotColor = palette.primary.copy(alpha = 0.08f),
                        )
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.94f))
                        .border(1.dp, palette.hairline, shape)
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.primary),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = text,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = if (memoryEnabled) "对话会参考用户记忆与最近 5 条知识 · 回答由云端模型生成" else "记忆已关闭 · 回答由云端模型生成",
            color = palette.textFaint,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, showReasoning: Boolean, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    val isUser = message.role == "user"
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxBubble = maxWidth * 0.82f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            if (!isUser) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Spark,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Column(
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = maxBubble),
            ) {
                if (isUser) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                            .background(palette.primaryBrush())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = message.content,
                            color = Color.White,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                    }
                } else {
                    val bubbleShape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                    GlassCard(
                        shape = bubbleShape,
                        elevation = 4.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        if (showReasoning && message.reasoning.isNotBlank()) {
                            ReasoningBlock(text = message.reasoning)
                            if (message.content.isNotBlank()) Spacer(Modifier.height(8.dp))
                        }
                        if (message.content.isBlank() && message.pending) {
                            TypingDots()
                        } else {
                            Text(
                                text = message.content.ifBlank { "（空响应）" },
                                color = if (message.error) palette.danger else palette.text,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.ts)),
                    color = palette.textFaint,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ReasoningBlock(text: String) {
    val palette = MiaoColors.current
    var open by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .pressable(onClick = { open = !open }, shape = RoundedCornerShape(10.dp), scaleDown = 0.94f)
                .padding(vertical = 3.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "思考过程 · ${text.length} 字",
                color = palette.textFaint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(4.dp))
            val rotation by animateFloatAsState(
                targetValue = if (open) 180f else 0f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
                label = "thinkArrow",
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "收起思考过程" else "展开思考过程",
                tint = palette.textFaint,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(rotation),
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + expandVertically(animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(tween(MiaoMotion.QUICK_MS)),
        ) {
            Text(
                text = text,
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun TypingDots() {
    val palette = MiaoColors.current
    val transition = rememberInfiniteTransition(label = "typing")
    val alphas = listOf(0, 150, 300).map { delayMs ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(600, delayMillis = delayMs),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "typingDot$delayMs",
        )
    }
    Row(
        modifier = Modifier.height(22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        alphas.forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = alpha.value)),
            )
        }
    }
}

@Composable
private fun Composer(
    state: MiaoUiState,
    input: String,
    expanded: Boolean,
    menuOpen: Boolean,
    onInputChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onToggleMenu: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onClearChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onUsageClick: () -> Unit,
    onMemoryToggle: () -> Unit,
    onMicClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val streaming = state.streaming
    val hasText = input.isNotBlank()
    val corner by animateDpAsState(
        targetValue = if (expanded) 20.dp else 28.dp,
        animationSpec = tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Standard),
        label = "composerCorner",
    )
    val shape = RoundedCornerShape(corner)
    val plusRotation by animateFloatAsState(
        targetValue = if (menuOpen) 45f else 0f,
        animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
        label = "plusRotate",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 加号菜单（恢复：新对话 / 模型与 API 设置）
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + slideInVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it / 3 },
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(text = "新对话", selected = false, onClick = onClearChat)
                PillChip(text = "模型与 API 设置", selected = false, onClick = onOpenSettings)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Standard))
                .shadow(
                    elevation = 10.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = palette.primary.copy(alpha = 0.20f),
                    spotColor = palette.primary.copy(alpha = 0.14f),
                )
                .clip(shape)
                .background(Color.White.copy(alpha = 0.92f))
                .border(1.dp, palette.hairline, shape)
                .padding(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = if (expanded) Alignment.Bottom else Alignment.CenterVertically,
            ) {
                // ＋ 键 36dp（展开/收起快捷菜单）
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .pressable(onClick = onToggleMenu, shape = CircleShape, scaleDown = 0.9f)
                        .background(palette.text.copy(alpha = 0.06f), CircleShape)
                        .rotate(plusRotation),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (menuOpen) "关闭菜单" else "更多操作",
                        tint = palette.textSub,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                // 文字输入区
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp, max = 128.dp)
                        .onFocusChanged { onFocusChange(it.isFocused) },
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = palette.text,
                    ),
                    cursorBrush = SolidColor(palette.primary),
                    maxLines = 5,
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .padding(horizontal = 4.dp, vertical = if (expanded) 8.dp else 7.dp),
                        ) {
                            if (input.isEmpty()) {
                                Text(
                                    text = "给沐云杪发消息…",
                                    color = palette.textFaint,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.width(4.dp))
                // 上下文用量环
                ContextRing(state = state, onClick = onUsageClick)
                Spacer(Modifier.width(6.dp))
                // 发送 / 停止 / 麦克风 四态同位置
                SendKey(
                    streaming = streaming,
                    canSend = hasText,
                    onSend = onSend,
                    onStop = onStop,
                    onMic = onMicClick,
                )
            }

            // 展开态 footer 胶囊（恢复：记忆 / 模型 / 新对话）
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(MiaoMotion.QUICK_MS, delayMillis = 50)) + expandVertically(animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
                exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(tween(MiaoMotion.QUICK_MS)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 2.dp, end = 2.dp, bottom = 2.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillChip(
                        text = if (state.memoryEnabled) "记忆 · 开" else "记忆 · 关",
                        selected = state.memoryEnabled,
                        onClick = onMemoryToggle,
                    )
                    PillChip(
                        text = "模型 · ${state.config.model.ifBlank { "未配置" }}",
                        selected = false,
                        onClick = onOpenSettings,
                    )
                    if (state.messages.isNotEmpty()) {
                        PillChip(text = "新对话", selected = false, onClick = onClearChat)
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextRing(state: MiaoUiState, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val chars = state.messages.sumOf { it.content.length } + 120
    val ratio = (chars / 6000f).coerceIn(0.05f, 1f)
    val animated by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(MiaoMotion.SETTLE_MS),
        label = "contextRing",
    )
    val ringColor = when {
        animated < 0.6f -> palette.primary
        animated < 0.85f -> palette.warning
        else -> palette.danger
    }
    Box(
        modifier = Modifier
            .size(30.dp)
            .pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val stroke = 2.2.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = palette.text.copy(alpha = 0.12f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun SendKey(
    streaming: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onMic: () -> Unit,
) {
    val palette = MiaoColors.current
    val stateKey = when {
        streaming -> "stop"
        canSend -> "send"
        else -> "mic"
    }
    val bg by animateColorAsState(
        targetValue = when (stateKey) {
            "send", "stop" -> palette.primary
            else -> palette.text.copy(alpha = 0.06f)
        },
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "sendKeyBg",
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .pressable(
                onClick = {
                    when (stateKey) {
                        "stop" -> onStop()
                        "send" -> onSend()
                        else -> onMic()
                    }
                },
                shape = CircleShape,
                scaleDown = MiaoMotion.TAB_SCALE,
            )
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = stateKey,
            transitionSpec = {
                (fadeIn(tween(MiaoMotion.QUICK_MS)) + scaleIn(initialScale = 0.4f, animationSpec = tween(MiaoMotion.QUICK_MS))) togetherWith
                    (fadeOut(tween(MiaoMotion.QUICK_MS)) + scaleOut(targetScale = 0.4f, animationSpec = tween(MiaoMotion.QUICK_MS)))
            },
            label = "sendKeyIcon",
        ) { key ->
            when (key) {
                "stop" -> Icon(
                    imageVector = MiaoIcons.Stop,
                    contentDescription = "停止生成",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                "send" -> Icon(
                    imageVector = MiaoIcons.ArrowUp,
                    contentDescription = "发送",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                else -> Icon(
                    imageVector = MiaoIcons.Mic,
                    contentDescription = "语音输入",
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
