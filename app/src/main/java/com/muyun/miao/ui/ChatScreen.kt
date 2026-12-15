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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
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
            // 同时为底部导航栏与输入法留白；再额外上移输入区，避免贴底
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        if (state.messages.isEmpty()) {
            WelcomePane(
                memoryEnabled = state.memoryEnabled,
                local = state.engineMode == com.muyun.miao.core.model.EngineMode.LOCAL,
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

        // 余额 + 小鲸娘（缩小到输入框右上方）+ 本轮余额消耗红字
        WhaleBalanceBar(
            state = state,
            onDismissCost = { vm.dismissTurnCost() },
            modifier = Modifier.padding(top = 2.dp, start = 10.dp, end = 16.dp),
        )

        // 底部输入区（dsh-Go 风格玻璃胶囊；单一 open 进度驱动点击展开动画）
        Composer(
            state = state,
            input = input,
            focused = focused,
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
        Spacer(Modifier.height(14.dp))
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
    local: Boolean,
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
                        .background(palette.surface.copy(alpha = 0.94f))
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
            text = when {
                local -> "本地引擎预留中 · 可在右上角长按切换回云端"
                memoryEnabled -> "对话会参考记忆库与最近 5 条知识 · 回答由云端模型生成"
                else -> "记忆已关闭 · 回答由云端模型生成"
            },
            color = palette.textFaint,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, showReasoning: Boolean, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    if (message.role == "tool") {
        ToolResultBubble(message = message, modifier = modifier)
        return
    }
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

/** MCP 工具执行结果（role = tool）：紧凑的系统卡片，标题行 + 结果正文。 */
@Composable
private fun ToolResultBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    val lines = message.content.split("\n", limit = 2)
    val header = lines.firstOrNull().orEmpty().ifBlank { "MCP 工具结果" }
    val body = lines.getOrNull(1).orEmpty()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(14.dp),
            elevation = 2.dp,
            color = palette.surface.copy(alpha = 0.72f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.75f)),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = header,
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (body.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body.trim(),
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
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
    focused: Boolean,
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
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = palette.text)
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
        // 加号展开的快捷条（参考 dsh-Go ComposerTray：输入框上方的独立玻璃胶囊，不遮挡输入框）
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) +
                slideInVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it / 3 },
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            val trayShape = RoundedCornerShape(999.dp)
            Row(
                modifier = Modifier
                    .shadow(
                        elevation = 6.dp,
                        shape = trayShape,
                        clip = false,
                        ambientColor = palette.primary.copy(alpha = 0.12f),
                        spotColor = palette.primary.copy(alpha = 0.08f),
                    )
                    .clip(trayShape)
                    .background(palette.glass)
                    .border(1.dp, palette.hairline, trayShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComposerTrayAction(
                    icon = Icons.Rounded.Edit,
                    text = "新对话",
                    onClick = onClearChat,
                )
                ComposerTrayAction(
                    icon = Icons.Rounded.Settings,
                    text = "模型与 API",
                    onClick = onOpenSettings,
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 收起（单行）时输入区可用宽度：总宽 − 玻璃内边距 − 前导键 − 两处间距 − 尾部键组（30+6+36）
            val restWidthPx = with(density) {
                (maxWidth - 12.dp - 36.dp - 8.dp - 8.dp - 72.dp).coerceAtLeast(0.dp).roundToPx()
            }
            // 草稿在单行宽度下是否换行：与 dsh-Go _draftWrapsOnOneRow 同思路
            val wraps = remember(input, restWidthPx, textStyle) {
                if (input.isEmpty() || restWidthPx <= 0) {
                    false
                } else {
                    textMeasurer.measure(
                        text = AnnotatedString(input),
                        style = textStyle,
                        constraints = Constraints(maxWidth = restWidthPx),
                    ).lineCount > 1
                }
            }
            val targetOpen = focused || input.contains('\n') || wraps
            // 单一开合进度 open(0→1)：圆角、文本宽度/位置、高度、尾行淡入全由它驱动
            // （参考 dsh-Go composer：一次运动，而不是几个动画各走各的）
            val open by animateFloatAsState(
                targetValue = if (targetOpen) 1f else 0f,
                animationSpec = tween(durationMillis = MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Collapse),
                label = "composerOpen",
            )
            val corner = 28.dp + (22.dp - 28.dp) * open
            val shape = RoundedCornerShape(corner)
            val footerT = ((open - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val footerAlpha = 1f - (1f - footerT) * (1f - footerT) * (1f - footerT)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 8.dp + 4.dp * open,
                        shape = shape,
                        clip = false,
                        ambientColor = palette.primary.copy(alpha = 0.20f),
                        spotColor = palette.primary.copy(alpha = 0.14f),
                    )
                    .clip(shape)
                    .background(palette.surface.copy(alpha = 0.92f))
                    .border(1.dp, palette.hairline, shape)
                    .padding(6.dp),
            ) {
                Layout(
                    content = {
                        // 0 前导键：＋（展开/收起快捷菜单）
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
                        // 1 文字输入区
                        BasicTextField(
                            value = input,
                            onValueChange = onInputChange,
                            modifier = Modifier.onFocusChanged { onFocusChange(it.isFocused) },
                            textStyle = textStyle,
                            cursorBrush = SolidColor(palette.primary),
                            maxLines = 6,
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 36.dp)
                                        .padding(horizontal = 2.dp, vertical = 7.dp),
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
                        // 2 展开态 footer 胶囊（记忆 / 模型 / 新对话）：后 65% 淡入
                        // 收起时必须是 0 尺寸占位：否则透明的胶囊会覆盖在输入框上方挡住点击/焦点（曾导致点击无反应）
                        if (open > 0.005f) {
                            Row(
                                modifier = Modifier
                                    .graphicsLayer { alpha = footerAlpha }
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                // dsh-Go ComposerModelPill：36dp 高、全圆角、onSurface 6% 底、12.5sp 常规模型名
                                val modelPillShape = RoundedCornerShape(999.dp)
                                Box(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .pressable(onClick = onOpenSettings, shape = modelPillShape, scaleDown = 0.96f)
                                        .clip(modelPillShape)
                                        .background(palette.text.copy(alpha = 0.06f))
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = state.config.model.ifBlank { "未配置模型" },
                                        color = palette.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 112.dp),
                                    )
                                }
                                // 下方按钮参考 Aiqyll UploadIconButton：36dp 圆形、20dp 图标、无实体底、激活主色
                                ComposerIconButton(
                                    icon = Icons.Rounded.Favorite,
                                    contentDescription = if (state.memoryEnabled) "关闭记忆" else "开启记忆",
                                    active = state.memoryEnabled,
                                    onClick = onMemoryToggle,
                                )
                                ComposerIconButton(
                                    icon = Icons.Rounded.Edit,
                                    contentDescription = "新对话",
                                    active = false,
                                    onClick = onClearChat,
                                )
                            }
                        } else {
                            Spacer(Modifier.size(0.dp))
                        }
                        // 3 尾部：上下文用量环 + 发送 / 停止 / 麦克风
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ContextRing(state = state, onClick = onUsageClick)
                            Spacer(Modifier.width(6.dp))
                            SendKey(
                                streaming = streaming,
                                canSend = hasText,
                                onSend = onSend,
                                onStop = onStop,
                                onMic = onMicClick,
                            )
                        }
                    },
                ) { measurables, constraints ->
                    // 参考 dsh-Go _RenderComposerRows 的排布：
                    // 收起 (+) text… (key)  →  展开 text… / (+) (footer) (key)
                    val width = constraints.maxWidth
                    val gap = 8.dp.roundToPx()
                    val rowGap = 6.dp.roundToPx()
                    val inset = 10.dp.roundToPx()
                    val rowsGap = 2.dp.roundToPx()
                    val maxFieldH = 132.dp.roundToPx()

                    val leading = measurables[0].measure(Constraints(maxWidth = width))
                    val trailing = measurables[3].measure(Constraints(maxWidth = width))
                    val footer = measurables[2].measure(
                        Constraints(maxWidth = (width - leading.width - trailing.width - 2 * rowGap).coerceAtLeast(0)),
                    )
                    val rest = (width - (if (leading.width > 0) leading.width + gap else 0) - gap - trailing.width)
                        .coerceAtLeast(0)
                    val openWidth = (width - 2 * inset).coerceAtLeast(0)
                    val textWidth = (rest + (openWidth - rest) * open).roundToInt().coerceAtLeast(0)
                    val field = measurables[1].measure(
                        Constraints(minWidth = textWidth, maxWidth = textWidth, maxHeight = maxFieldH),
                    )
                    val keys = maxOf(leading.height, trailing.height, footer.height)
                    val closedH = maxOf(field.height, keys)
                    val openedH = field.height + rowsGap + keys
                    val height = (closedH + (openedH - closedH) * open).roundToInt()
                    val totalH = height.coerceIn(constraints.minHeight, constraints.maxHeight)
                    layout(width, totalH) {
                        val restX = if (leading.width > 0) leading.width + gap else 0
                        val restTop = (keys - field.height).coerceAtLeast(0)
                        val fx = (restX + (inset - restX) * open).roundToInt()
                        val fy = (restTop * (1f - open)).roundToInt()
                        field.place(fx, fy)
                        fun centred(childH: Int) = totalH - keys + (keys - childH) / 2
                        leading.place(0, centred(leading.height))
                        footer.place(leading.width + rowGap, centred(footer.height))
                        trailing.place(width - trailing.width, centred(trailing.height))
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) palette.primary else palette.textSub,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ComposerTrayAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(32.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.94f)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textSub,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            color = palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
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
