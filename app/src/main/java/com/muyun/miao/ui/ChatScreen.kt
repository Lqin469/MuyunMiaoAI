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

            // 输入框背后的容器（透明、改矮）：仅承载余额气泡与桌宠
            ComposerTopRow(
                state = state,
                onDismissCost = { vm.dismissTurnCost() },
                modifier = Modifier.padding(top = 0.dp, start = 16.dp, end = 16.dp),
            )

            // 聊天输入框本体（非透明：玻璃底 + 阴影 + 细描边；dsh-Go 单进度开合动效）
            // ＋（拍照/相册/文件）与提示词优化都在输入框内部左侧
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
                onUsageClick = { vm.notify(usageSummary(state)) },
                onExpand = { fullScreenOpen = true },
            )
            Spacer(Modifier.height(8.dp))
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

private fun usageSummary(state: MiaoUiState): String {
    val turns = state.messages.count { it.role == "user" }
    val chars = state.messages.sumOf { it.content.length }
    val tokens = (chars / 1.6).roundToInt()
    return "当前对话 $turns 轮 · 约 $tokens tokens · 记忆${if (state.memoryEnabled) "开启" else "关闭"}"
}

/**
 * 输入框背后的透明容器：无背景/无描边，高度改矮到余额气泡位置（仅保留气泡行 42dp，底部留 4dp 间距）。
 * 桌宠按 90dp 内部坐标系向上溢出绘制（requiredHeight），不再为它预留独立高度。
 */
@Composable
private fun ComposerTopRow(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(bottom = 4.dp),
    ) {
        WhaleBalanceBar(
            state = state,
            onDismissCost = onDismissCost,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(),
        )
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
    onUsageClick: () -> Unit,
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

    // 外层是透明容器（无背景/无描边），真正的输入框在内部玻璃 Box 上（非透明）
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        // 收起单行时输入区可用宽度：总宽 − 玻璃内边距 12 − 前导(＋+提示词 76) − 尾部(环+发送 72) − 两处间距 16
        val restWidthPx = with(density) {
            (maxWidth - 12.dp - 76.dp - 72.dp - 16.dp).coerceAtLeast(0.dp).roundToPx()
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
        // 单一进度 open(0→1)：圆角、文本宽度/位置、高度全部由它驱动（参考 dsh-Go composer 单次运动）
        val open by animateFloatAsState(
            targetValue = if (targetOpen) 1f else 0f,
            animationSpec = tween(durationMillis = MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Collapse),
            label = "composerOpen",
        )
        val corner = 28.dp + (22.dp - 28.dp) * open
        val shape = RoundedCornerShape(corner)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 输入框本体：玻璃底（非透明）+ 随开合增强的投影 + 细描边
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
                    // 0 前导（输入框内左侧）：＋ 附件 + 提示词优化
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ComposerRoundButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加附件（拍照 / 相册 / 文件）",
                            onClick = onAttach,
                        )
                        ComposerRoundButton(
                            icon = MiaoIcons.Bulb,
                            contentDescription = if (optimizing) "正在优化提示词" else "优化提示词",
                            onClick = { if (!optimizing) onOptimize() },
                            tint = if (optimizing) palette.primary else palette.textSub,
                            loading = optimizing,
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
                    // 2 尾部：全屏展开（与发送键同尺寸 36dp、同右缘对齐）在上，用量环 + 发送键在下
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showExpand) {
                            ComposerRoundButton(
                                icon = MiaoIcons.Expand,
                                contentDescription = "全屏输入",
                                onClick = onExpand,
                                tint = palette.primary,
                                background = palette.primary.copy(alpha = 0.10f),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ContextRing(state = state, onClick = onUsageClick)
                            Spacer(Modifier.width(6.dp))
                            SendKey(
                                streaming = streaming,
                                canSend = hasText,
                                onSend = onSend,
                                onStop = onStop,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                // 参考 dsh-Go _RenderComposerRows 的排布：
                // 收起 (＋ 提示词) text… (环 发送)  →  展开 text… / (＋ 提示词) …… (环 发送)
                val width = constraints.maxWidth
                val gap = 8.dp.roundToPx()
                val rowGap = 6.dp.roundToPx()
                val inset = 10.dp.roundToPx()
                val maxFieldH = 132.dp.roundToPx()

                val leading = measurables[0].measure(Constraints(maxWidth = width))
                val trailing = measurables[2].measure(Constraints(maxWidth = width))
                val rest = (width - leading.width - trailing.width - 2 * gap).coerceAtLeast(0)
                val openWidth = (width - 2 * inset).coerceAtLeast(0)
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
                    val restX = (leading.width + gap).coerceAtMost((width - trailing.width - gap).coerceAtLeast(0))
                    val restTop = (keys - field.height).coerceAtLeast(0)
                    val fx = (restX + (inset - restX) * open).roundToInt()
                    val fy = (restTop * (1f - open)).roundToInt()
                    field.place(fx, fy)
                    fun centred(childH: Int) = totalH - keys + (keys - childH) / 2
                    leading.place(0, centred(leading.height))
                    trailing.place(width - trailing.width, centred(trailing.height))
                }
            }
        }
    }
}

/** 输入框内 36dp 圆形按键（＋ / 提示词优化 / 全屏展开），与发送键同尺寸同右缘对齐。 */
@Composable
private fun ComposerRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MiaoColors.current.textSub,
    background: Color = MiaoColors.current.text.copy(alpha = 0.06f),
    loading: Boolean = false,
) {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(17.dp),
                color = palette.primary,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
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
) {
    val palette = MiaoColors.current
    // 已移除语音输入键：无内容/生成中/可发送三态全部使用发送（停止）箭头
    val stateKey = when {
        streaming -> "stop"
        canSend -> "send"
        else -> "idle"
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
                        else -> Unit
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
                    imageVector = MiaoIcons.ArrowUp,
                    contentDescription = "发送（请输入内容）",
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
