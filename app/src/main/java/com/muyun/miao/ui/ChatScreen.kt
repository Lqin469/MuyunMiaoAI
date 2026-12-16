package com.muyun.miao.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val suggestions = listOf(
    "今天有什么安排？",
    "帮我记住一件事",
    "帮我整理最近的知识",
)

/** 输入达到该字数后在发送键上方显示「全屏输入」展开按钮。 */
private const val FULLSCREEN_INPUT_THRESHOLD = 150

@Composable
fun ChatScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenSettings: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var attachOpen by remember { mutableStateOf(false) }
    var fullScreenOpen by remember { mutableStateOf(false) }

    // 新消息/流式增量时滚到底部
    val scrollSignal = state.messages.size to (state.messages.lastOrNull()?.content?.length ?: 0)
    LaunchedEffect(scrollSignal) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }
    // 提示词优化结果回填输入框（一次性消费）
    LaunchedEffect(state.optimizedPrompt) {
        state.optimizedPrompt?.let { optimized ->
            input = optimized
            vm.consumeOptimizedPrompt()
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val name = saveCapturedPhoto(context, bitmap)
            input = appendAttachment(input, "[拍照：$name]")
            vm.notify("已添加照片 $name")
        }
    }
    val albumLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = displayNameOf(context, uri) ?: "图片"
            input = appendAttachment(input, "[相册：$name]")
            vm.notify("已添加图片 $name")
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = displayNameOf(context, uri) ?: "文件"
            val text = readTextFile(context, uri)
            val block = if (!text.isNullOrBlank()) "[文件：$name]\n${text.trim()}" else "[文件：$name]"
            input = appendAttachment(input, block)
            vm.notify(if (!text.isNullOrBlank()) "已读取文件 $name" else "已添加文件 $name")
        }
    }

    fun sendCurrent() {
        val text = input.trim()
        if (text.isNotEmpty() && !state.streaming) {
            input = ""
            vm.sendMessage(text)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 同时为底部导航栏与输入法留白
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

            // —— 输入框背后容器（参考 Aiqyll）：透明底 + 竖向渐变蒙版（上透明→下 98% surface），
            // 高度随底部内容自动收紧到余额气泡位置；余额/桌宠与输入框都在这一层之上 ——
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    palette.surface.copy(alpha = 0f),
                                    palette.surface.copy(alpha = 0.98f),
                                ),
                            ),
                        ),
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 余额气泡与桌宠：容器高度只到余额位置，桌宠向上溢出（修复余额被输入框遮盖）
                    ComposerTopRow(
                        state = state,
                        onDismissCost = { vm.dismissTurnCost() },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                    )

                    // 聊天输入框：Aiqyll 外观（14dp 圆角、surface 98%、1dp 细描边、无投影）
                    // + dsh-Go 单进度开合动效；按钮布局参考 Aiqyll（左侧优化/＋，右侧用量环包裹发送键）
                    Composer(
                        state = state,
                        input = input,
                        focused = focused,
                        onInputChange = { input = it },
                        onFocusChange = { focused = it },
                        onAttach = { attachOpen = true },
                        onOptimize = { vm.optimizePrompt(input) },
                        onSend = { sendCurrent() },
                        onStop = { vm.stopGeneration() },
                        onExpand = { fullScreenOpen = true },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // —— 加号附件底部弹层（覆盖下层窗口，参考 dsh-Go app_sheet / Aiqyll AttachmentSheet） ——
        AnimatedVisibility(
            visible = attachOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { attachOpen = false },
            )
        }
        AnimatedVisibility(
            visible = attachOpen,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Emphasized)) { it } +
                fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = slideOutVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it } +
                fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            AttachmentBottomSheet(
                onCamera = {
                    attachOpen = false
                    runCatching { photoLauncher.launch(null) }.onFailure { vm.notify("无法打开相机") }
                },
                onAlbum = {
                    attachOpen = false
                    runCatching { albumLauncher.launch("image/*") }.onFailure { vm.notify("无法打开相册") }
                },
                onFile = {
                    attachOpen = false
                    runCatching { fileLauncher.launch(arrayOf("*/*")) }.onFailure { vm.notify("无法打开文件选择器") }
                },
            )
        }

        // 全屏输入（150 字及以上出现展开按钮）
        if (fullScreenOpen) {
            FullScreenInputDialog(
                value = input,
                onValueChange = { input = it },
                optimizing = state.promptOptimizing,
                onOptimize = { vm.optimizePrompt(input) },
                onDismiss = { fullScreenOpen = false },
                onSend = {
                    fullScreenOpen = false
                    sendCurrent()
                },
            )
        }
    }
}

private fun appendAttachment(current: String, block: String): String =
    if (current.isBlank()) block else current.trimEnd() + "\n" + block

private fun saveCapturedPhoto(context: Context, bitmap: Bitmap): String {
    val name = "photo_${System.currentTimeMillis()}.jpg"
    runCatching {
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
    }
    return name
}

private fun displayNameOf(context: Context, uri: Uri): String? {
    var name: String? = null
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) name = cursor.getString(0)
        }
    }
    return name ?: uri.lastPathSegment?.substringAfterLast('/')
}

/** 读取文档文本（≤64KB，含 NUL 视为二进制返回 null）。 */
private fun readTextFile(context: Context, uri: Uri, maxBytes: Int = 64 * 1024): String? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return@use null
                out.write(buf, 0, n)
            }
            val bytes = out.toByteArray()
            if (bytes.any { it == 0.toByte() }) null else String(bytes, Charsets.UTF_8)
        }
    }.getOrNull()
}

/**
 * 输入框背后的余额行容器：透明无背景，高度收紧到余额气泡位置（44dp）。
 * 用自定义 Layout 以 90dp 自然高度测量 WhaleBalanceBar 并底边对齐放置，
 * 桌宠向上溢出绘制到消息区，余额气泡贴容器底边上移 2dp，不再被输入框遮盖。
 */
@Composable
private fun ComposerTopRow(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val rowHeight = 44.dp
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box(modifier = Modifier.fillMaxWidth()) {
                WhaleBalanceBar(
                    state = state,
                    onDismissCost = onDismissCost,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val heightPx = with(density) { rowHeight.roundToPx() }
        // 解除父级高度限制，让余额/桌宠按自身 90dp 坐标系完整测量
        val placeable = measurables.first().measure(
            Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = Constraints.Infinity),
        )
        layout(width, heightPx) {
            // 底边对齐：气泡完整落在容器内并位于输入框上方，桌宠超出部分向上绘制
            placeable.place(0, heightPx - placeable.height)
        }
    }
}

@Composable
private fun AttachmentBottomSheet(
    onCamera: () -> Unit,
    onAlbum: () -> Unit,
    onFile: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.24f),
                spotColor = palette.primary.copy(alpha = 0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 18.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "添加附件",
            color = palette.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        AttachmentSheetRow(
            icon = MiaoIcons.Camera,
            title = "拍照",
            desc = "调用相机拍摄照片",
            onClick = onCamera,
        )
        AttachmentSheetRow(
            icon = MiaoIcons.Image,
            title = "相册",
            desc = "从相册选择一张图片",
            onClick = onAlbum,
        )
        AttachmentSheetRow(
            icon = MiaoIcons.FileDoc,
            title = "文件",
            desc = "选择文档并读取文本内容",
            onClick = onFile,
        )
    }
}

@Composable
private fun AttachmentSheetRow(
    icon: ImageVector,
    title: String,
    desc: String,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(14.dp), scaleDown = 0.97f)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(palette.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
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
    BoxWithConstraintsCompat(modifier = modifier) { maxBubbleWidth ->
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
                modifier = Modifier.widthIn(max = maxBubbleWidth),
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

/** 轻量替代 BoxWithConstraints：按父宽度 82% 限制气泡最大宽度。 */
@Composable
private fun BoxWithConstraintsCompat(modifier: Modifier = Modifier, content: @Composable (maxBubbleWidth: androidx.compose.ui.unit.Dp) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        content(maxWidth * 0.82f)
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
    onInputChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onAttach: () -> Unit,
    onOptimize: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onExpand: () -> Unit,
) {
    val palette = MiaoColors.current
    val streaming = state.streaming
    val hasText = input.isNotBlank()
    val showExpand = input.length >= FULLSCREEN_INPUT_THRESHOLD
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = palette.text)
    val optimizing = state.promptOptimizing

    // 外层容器透明无背景；输入框本体按 Aiqyll 外观绘制（surface 98% + 14dp 圆角 + 1dp 描边）
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        // 收起单行时文本可用宽度：总宽 − 输入框水平内边距 16 − 左组 74(36+2+36) − 尾组 44 − 两处间距 16 − 底行内缩 8
        val restWidthPx = with(density) {
            (maxWidth - 158.dp).coerceAtLeast(0.dp).roundToPx()
        }
        // 草稿在单行宽度下是否换行（同 dsh-Go _draftWrapsOnOneRow 思路）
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
        val targetOpen = focused || input.contains('\n') || wraps || showExpand
        // dsh-Go 式单进度开合动效：open(0→1) 驱动圆角、文本宽度/位置、整体高度与底行布局
        val open by animateFloatAsState(
            targetValue = if (targetOpen) 1f else 0f,
            animationSpec = tween(durationMillis = MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Collapse),
            label = "composerOpen",
        )
        // Aiqyll Radius.lg = 14dp；收起态略圆一点，展开后精确落到 14dp
        val corner = 16.dp + (14.dp - 16.dp) * open
        val shape = RoundedCornerShape(corner)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Aiqyll 输入框显示效果：无阴影、surface 98% 底、1dp 细描边、圆角 14dp
                .clip(shape)
                .background(palette.surface.copy(alpha = 0.98f))
                .border(1.dp, palette.hairline, shape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Layout(
                content = {
                    // 0 左侧按钮组（参考 Aiqyll UploadIconButton：36dp 无实体底、20dp 图标、次级色）
                    // Aiqyll 顺序：提示词优化（灯泡）在前，＋（附件）在后
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ComposerRoundButton(
                            icon = MiaoIcons.Bulb,
                            contentDescription = if (optimizing) "正在优化提示词" else "优化提示词",
                            onClick = { if (!optimizing) onOptimize() },
                            tint = if (optimizing) palette.primary else null,
                            loading = optimizing,
                        )
                        ComposerRoundButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加附件（拍照 / 相册 / 文件）",
                            onClick = onAttach,
                        )
                    }
                    // 1 文本输入区（Aiqyll 透明 TextField：contentPadding 16dp、高 44–140dp）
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
                                    .heightIn(min = 44.dp)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                    // 2 尾部：全屏展开（与发送键 36dp 圆形同尺寸、同右缘，位于正上方）+ Aiqyll 发送键（外围用量弧）
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showExpand) {
                            ComposerRoundButton(
                                icon = MiaoIcons.Expand,
                                contentDescription = "全屏输入",
                                onClick = onExpand,
                                // 发送键外框 44dp 内 36dp 圆居中（左右各 4dp），展开键右移 4dp 对齐圆右缘
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                        SendButton(
                            state = state,
                            streaming = streaming,
                            canSend = hasText,
                            onSend = onSend,
                            onStop = onStop,
                        )
                    }
                },
            ) { measurables, constraints ->
                // 动效排布同 dsh-Go：收起 (提示词 ＋) text… (发送环) → 展开 text… / (提示词 ＋) …… (发送环)
                val width = constraints.maxWidth
                val gap = 8.dp.roundToPx()
                val rowGap = 4.dp.roundToPx()
                val rowInset = 4.dp.roundToPx()
                val maxFieldH = 140.dp.roundToPx()

                val leading = measurables[0].measure(Constraints(maxWidth = width))
                val trailing = measurables[2].measure(Constraints(maxWidth = width))
                val rest = (width - leading.width - trailing.width - 2 * gap - 2 * rowInset).coerceAtLeast(0)
                // 展开后文本占满输入框内容宽（Aiqyll 文本内边距 16dp 负责视觉缩进）
                val openWidth = width
                val textWidth = (rest + (openWidth - rest) * open).roundToInt().coerceAtLeast(0)
                val field = measurables[1].measure(
                    Constraints(minWidth = textWidth, maxWidth = textWidth, maxHeight = maxFieldH),
                )
                val keys = maxOf(leading.height, trailing.height)
                val closedH = maxOf(field.height, keys)
                val openedH = field.height + rowGap + keys
                val height = (closedH + (openedH - closedH) * open).roundToInt()
                val totalH = height.coerceIn(constraints.minHeight, constraints.maxHeight)
                layout(width, totalH) {
                    val restX = rowInset + leading.width + gap
                    val restTop = (keys - field.height).coerceAtLeast(0)
                    val fx = (restX + (0 - restX) * open).roundToInt()
                    val fy = (restTop * (1f - open)).roundToInt()
                    field.place(fx, fy)
                    fun centred(childH: Int) = totalH - keys + (keys - childH) / 2
                    leading.place(rowInset, centred(leading.height))
                    trailing.place(width - rowInset - trailing.width, centred(trailing.height))
                }
            }
        }
    }
}

/** Aiqyll UploadIconButton 风格输入框按键：36dp、无实体底、20dp 图标、按压 0.88 缩放。 */
@Composable
private fun ComposerRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    loading: Boolean = false,
) {
    val palette = MiaoColors.current
    Box(
        modifier = modifier
            .size(36.dp)
            .pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = palette.primary,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: palette.textSub,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Aiqyll SendButton：36dp 圆形发送键 + 外围 44dp 上下文用量进度弧（无独立用量环图标）。 */
@Composable
private fun SendButton(
    state: MiaoUiState,
    streaming: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val palette = MiaoColors.current
    val chars = state.messages.sumOf { it.content.length } + 120
    val progress = (chars / 6000f).coerceIn(0f, 1f)
    val mode = when {
        streaming -> "stop"
        canSend -> "send"
        else -> "idle"
    }
    val buttonColor = when (mode) {
        "stop" -> palette.danger
        "send" -> palette.success
        else -> palette.text.copy(alpha = 0.08f)
    }
    val iconTint = when (mode) {
        "stop", "send" -> Color.White
        else -> palette.textSub
    }
    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        // 上下文用量弧包裹发送键（Aiqyll：buttonColor 85% 透明、3dp 圆头弧）
        if (progress > 0f) {
            Canvas(modifier = Modifier.size(44.dp)) {
                val stroke = 3.dp.toPx()
                val arcSize = size.minDimension - stroke
                drawArc(
                    color = buttonColor.copy(alpha = 0.85f),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(buttonColor)
                .pressable(
                    onClick = {
                        when (mode) {
                            "stop" -> onStop()
                            "send" -> onSend()
                            else -> Unit
                        }
                    },
                    shape = CircleShape,
                    scaleDown = MiaoMotion.TAB_SCALE,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(MiaoMotion.QUICK_MS)) + scaleIn(initialScale = 0.4f, animationSpec = tween(MiaoMotion.QUICK_MS))) togetherWith
                        (fadeOut(tween(MiaoMotion.QUICK_MS)) + scaleOut(targetScale = 0.4f, animationSpec = tween(MiaoMotion.QUICK_MS)))
                },
                label = "sendButtonIcon",
            ) { key ->
                when (key) {
                    "stop" -> Icon(
                        imageVector = MiaoIcons.Stop,
                        contentDescription = "停止生成",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                    "send" -> Icon(
                        imageVector = MiaoIcons.ArrowUp,
                        contentDescription = "发送",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                    else -> Icon(
                        imageVector = MiaoIcons.ArrowUp,
                        contentDescription = "发送（请输入内容）",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenInputDialog(
    value: String,
    onValueChange: (String) -> Unit,
    optimizing: Boolean,
    onOptimize: () -> Unit,
    onDismiss: () -> Unit,
    onSend: () -> Unit,
) {
    val palette = MiaoColors.current
    val focusRequester = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)))
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "关闭全屏输入",
                    onClick = onDismiss,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "全屏输入", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(text = "${value.length} 字", color = palette.textFaint, fontSize = 11.sp)
                }
                if (optimizing) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = palette.primary,
                            strokeWidth = 2.dp,
                        )
                    }
                } else {
                    GlassIconButton(
                        icon = MiaoIcons.Bulb,
                        contentDescription = "优化提示词",
                        onClick = { if (value.isNotBlank()) onOptimize() },
                        tint = if (value.isNotBlank()) palette.primary else palette.textFaint,
                    )
                }
                Spacer(Modifier.width(8.dp))
                GlassIconButton(
                    icon = MiaoIcons.ArrowUp,
                    contentDescription = "发送",
                    onClick = { if (value.isNotBlank()) onSend() },
                    tint = if (value.isNotBlank()) palette.primary else palette.textFaint,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 6.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = palette.text),
                    cursorBrush = SolidColor(palette.primary),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (value.isEmpty()) {
                                Text(
                                    text = "输入长消息内容…",
                                    color = palette.textFaint,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        }
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }
    }
}


