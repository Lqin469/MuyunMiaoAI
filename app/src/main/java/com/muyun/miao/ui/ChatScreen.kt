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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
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
    "帮我整理今天的想法",
    "把这段话润色得更简洁",
    "列一个本周工作计划",
    "用三句话解释一个概念",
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
        // 顶栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "沐云杪 AI",
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (state.config.isConfigured) {
                        "${state.config.provider.label} · ${state.config.model}"
                    } else {
                        "尚未配置云端 API · 点右侧设置"
                    },
                    color = palette.textSub,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "对话设置",
                onClick = onOpenSettings,
            )
        }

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
                    MessageBubble(message = message, modifier = Modifier.animateItem())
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
                vm.clearChat()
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        // 渐变光球
        Box(
            modifier = Modifier
                .size(84.dp)
                .shadow(18.dp, CircleShape, clip = false, ambientColor = palette.primary.copy(alpha = 0.35f), spotColor = palette.primary.copy(alpha = 0.3f))
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiaoIcons.Spark,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "有什么可以帮你？",
            color = palette.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (memoryEnabled) "把问题交给我，最近的笔记会作为参考" else "把问题交给我，当前未启用笔记记忆",
            color = palette.textSub,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            suggestions.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { text ->
                        val shape = RoundedCornerShape(20.dp)
                        GlassCard(
                            modifier = Modifier
                                .weight(1f)
                                .pressable(onClick = { onSuggestion(text) }, shape = shape, scaleDown = 0.96f),
                            shape = shape,
                            elevation = 4.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        ) {
                            Text(
                                text = text,
                                color = palette.text,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "回答由所选云端模型生成，请勿输入敏感凭据",
            color = palette.textFaint,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, modifier: Modifier = Modifier) {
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
                        if (message.reasoning.isNotBlank()) {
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
        // 加号菜单（清空 / 模型设置）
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
                // ＋ 键 36dp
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

            // 展开态 footer 胶囊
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
