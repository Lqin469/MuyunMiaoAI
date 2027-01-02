package com.muyun.miao.ui

import com.muyun.miao.core.ui.shadowTint
import com.muyun.miao.ui.common.AppBackHandler
import com.muyun.miao.ui.common.AppDialogBackGuard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PlayArrow
import com.muyun.miao.core.ui.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.muyun.miao.core.ai.ApprovalMemory
import com.muyun.miao.core.ai.autorun.RunStatus
import com.muyun.miao.core.ai.FailureDiagnosis
import com.muyun.miao.core.ai.ToolFailureDiagnosis
import com.muyun.miao.core.ai.exec.ExecItem
import com.muyun.miao.core.ai.exec.ExecListBuilder
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.MessagePart
import com.muyun.miao.core.ai.exec.ToolCallStatus
import com.muyun.miao.core.ai.exec.ToolRunState
import com.muyun.miao.core.ai.exec.TransientStatus
import com.muyun.miao.ui.exec.AutoBudgetPromptCard
import com.muyun.miao.ui.exec.DiffCard
import com.muyun.miao.ui.exec.ToolCallGroupHeader
import com.muyun.miao.ui.exec.ResultFooterRow
import com.muyun.miao.ui.exec.formatElapsedLabel
import com.muyun.miao.ui.exec.rememberSmoothElapsed
import com.muyun.miao.ui.exec.TurnCollapseHeader
import com.muyun.miao.ui.exec.TransientStatusRow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.PendingApproval
import com.muyun.miao.core.model.PendingSend
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.model.PersonaConfig
import com.muyun.miao.core.util.FixCommand
import com.muyun.miao.core.util.ReplyTextSanitizer
import com.muyun.miao.core.device.ApkInstaller
import com.muyun.miao.core.device.MiaoSpeech
import com.muyun.miao.core.device.MiaoVoice
import com.muyun.miao.core.dev.DevEnvironment
import com.muyun.miao.core.dev.DevFile
import com.muyun.miao.core.dev.DevProject
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.SkillItem
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.dev.ToolPolicy
import com.muyun.miao.core.dev.ToolRegistry
import com.muyun.miao.core.ui.LocalWallpaper
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.pressableLong
import com.muyun.miao.core.ui.glassAccent
import com.muyun.miao.core.ui.glassSurface
import com.muyun.miao.core.ui.liquidStrokeBrush
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.dev.DevFileBadge
import com.muyun.miao.ui.dev.DevFilePreviewDialog
import com.muyun.miao.ui.manual.SpotlightTour
import com.muyun.miao.ui.manual.tourAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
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

/** v0.2.00：当前会话是否正在执行任务（其他会话在后台执行时不算，界面按会话显示执行态）。 */
/** v0.3.11：聊天页几何持有对象（根坐标 / 余额卡片槽坐标尺寸），只在收起水球时读取，不参与重组。 */
private class ChatGeometry {
    var rootOrigin: Offset = Offset.Zero
    var balanceCardOrigin: Offset = Offset.Zero
    var balanceCardSize: IntSize = IntSize.Zero
}

private fun MiaoUiState.isCurrentConversationStreaming(): Boolean =
    isStreamingConversation(currentConversationId)

@Composable
fun ChatScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenSettings: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    // v0.2.00：执行态按会话隔离——切换/新建对话不中断后台任务，新会话不显示旧任务的执行状态条与停止键
    val convStreaming = state.isCurrentConversationStreaming()
    // v0.1.59：后台自动安装内置环境时，在聊天输入框上方显示正在安装的环境与进度条
    val envProgress by DevEnvironment.progress.collectAsState()
    // v0.1.62：工具调用/执行确认改为在输入框顶部内联展示（原 MainActivity AlertDialog 已移除）
    val pendingApproval by vm.pendingApproval.collectAsState()
    // v0.3.01：执行展示只读事件流 + 全自动 Run 状态（预算/阻断提示）
    val execState by vm.execState.collectAsState()
    val autoRun by vm.autoRun.collectAsState()
    val autoBudgetPrompt by vm.autoBudgetPrompt.collectAsState()
    // v0.1.73：功能教学引导步骤（「思考状态条」一步在未执行任务时显示演示态，便于聚光灯精确对准真实位置）
    val tourStepId = SpotlightTour.step.collectAsState().value?.let { SpotlightTour.steps.getOrNull(it)?.id }
    // v0.1.31：草稿保存在 ViewModel，切换常规/AI Tab 或进设置后回来仍保留
    // v0.1.46：输入状态以 State 对象传入输入框/全屏弹窗，打字只重组输入区本身，不再带动整页消息列表重组
    val inputState = remember { mutableStateOf(vm.chatDraft) }
    var input by inputState
    LaunchedEffect(Unit) {
        snapshotFlow { inputState.value }.collect { vm.chatDraft = it }
    }
    var attachOpen by remember { mutableStateOf(false) }
    // v0.1.96：输入框右上角项目绑定面板（本地目录 / 沙盒项目快选）
    var projectSheetOpen by remember { mutableStateOf(false) }
    // v0.1.36：从已安装应用直接提取 APK（加号面板入口），加入引用后直接交给 AI 逆向分析
    var apkSheetOpen by remember { mutableStateOf(false) }
    var apkQuery by remember { mutableStateOf("") }
    var apkApps by remember { mutableStateOf<List<InstalledApkInfo>>(emptyList()) }
    var apkLoading by remember { mutableStateOf(false) }
    var apkExtracting by remember { mutableStateOf(false) }
    // v0.4.0：安装包批量勾选提取（多选后统一加入引用）
    var fullScreenOpen by remember { mutableStateOf(false) }
    // 待发送附件：图片直接显示图片内容，文件显示格式徽标 + 文件名（不再往输入框塞文字）
    var attachments by remember { mutableStateOf<List<PendingAttachment>>(emptyList()) }
    // v0.4.5：附件读取进度提示（相册/文件/文件夹/照片处理中）
    var attachmentBusy by remember { mutableStateOf<String?>(null) }
    // v0.4.6：附件读取失败重试（失败项保留原始 URI，可一键重新读取）
    var attachmentFailed by remember { mutableStateOf<AttachmentRetry?>(null) }
    // 交付文件预览（点击工具交付卡片中的文件打开）
    var previewPath by remember { mutableStateOf<String?>(null) }
    // v0.1.81：自由选择复制模式（快速双击 AI 输出或长按菜单「选择复制」进入）
    var selectingMessageId by remember { mutableStateOf<Long?>(null) }
    // v0.3.05：余额圆形胶囊详情面板展开态（右上角胶囊点击切换；切换会话自动收起）
    var balancePanelOpen by remember { mutableStateOf(false) }
    // v0.3.08：余额卡片点击收起 → 卡片四周收缩成水球、随机下落、弹回胶囊位置并融回胶囊
    var balanceCollapseSpec by remember { mutableStateOf<BalanceCollapseSpec?>(null) }
    var balanceCollapseSeed by remember { mutableIntStateOf(0) }
    var balanceCapsuleRevealed by remember { mutableStateOf(true) }
    // v0.3.11：几何坐标只在点击「收起」时读取，改用普通持有对象，避免展开动画期间 onGloballyPositioned
    // 每帧写 Snapshot 状态（旧实现每帧触发状态写入/快照通知，是动画掉帧来源之一）
    val geom = remember { ChatGeometry() }
    val balanceRevealAlpha by animateFloatAsState(
        targetValue = if (balanceCollapseSpec != null && !balanceCapsuleRevealed) 0f else 1f,
        animationSpec = tween(if (balanceCapsuleRevealed) 180 else 0, easing = MiaoMotion.Standard),
        label = "balanceRevealAlpha",
    )
    fun startBalanceCollapse() {
        if (balancePanelOpen && balanceCollapseSpec == null && geom.balanceCardSize.width > 0 && geom.balanceCardSize.height > 0) {
            balanceCollapseSeed += 1
            balanceCapsuleRevealed = false
            balanceCollapseSpec = BalanceCollapseSpec(
                id = balanceCollapseSeed,
                left = (geom.balanceCardOrigin.x - geom.rootOrigin.x).toInt(),
                top = (geom.balanceCardOrigin.y - geom.rootOrigin.y).toInt(),
                width = geom.balanceCardSize.width,
                height = geom.balanceCardSize.height,
            )
            balancePanelOpen = false
        } else {
            balancePanelOpen = false
        }
    }
    // 引用文件、对话与技能合并为一个 Skills 面板（输入框 @ 或 Skills 按钮触发）
    var references by remember { mutableStateOf<List<ChatReference>>(emptyList()) }
    var refSheetOpen by remember { mutableStateOf(false) }
    var refFiles by remember { mutableStateOf<List<DevFile>>(emptyList()) }
    var refProjects by remember { mutableStateOf<List<DevProject>>(emptyList()) }
    // 长按消息引用草稿
    var quoted by remember { mutableStateOf<QuotedMessage?>(null) }
    // 提示词优化：记录优化前原文与优化后文本；优化完成后按钮变「撤回原内容」，输入新内容才恢复「优化提示词」
    var promptOriginal by remember { mutableStateOf<String?>(null) }
    var optimizedInput by remember { mutableStateOf<String?>(null) }
    var promptCanRevert by remember { mutableStateOf(false) }
    // Aiqyll 风格：长按灯泡可填写「优化要求」（如更简洁/更详细/保留术语）
    var optimizeReqOpen by remember { mutableStateOf(false) }
    // v0.4.4：失败/中断操作「切换模型」快捷弹窗
    var modelSwitchOpen by remember { mutableStateOf(false) }
    var optimizeReqText by remember { mutableStateOf("") }
    fun clearPromptOptimizeIfEdited(next: String) {
        if (promptCanRevert && next != optimizedInput) {
            promptCanRevert = false
            optimizedInput = null
            promptOriginal = null
        }
    }
    fun startOptimizePrompt(requirement: String = "") {
        if (state.promptOptimizing) return
        if (input.isBlank()) return
        promptOriginal = input
        optimizedInput = null
        promptCanRevert = false
        vm.optimizePrompt(input, requirement)
    }
    fun revertPrompt() {
        val original = promptOriginal
        if (original != null) input = original
        promptCanRevert = false
        optimizedInput = null
        promptOriginal = null
        vm.notify("已撤回为优化前内容")
    }
    // 长按 AI/用户消息打开的操作弹层（参考 dsh-Go MessageMenuSheet + Aiqyll 底部操作面板）
    var actionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    // Skills 主动引用
    var activeSkill by remember { mutableStateOf<SkillItem?>(null) }
    val scope = rememberCoroutineScope()
    // v0.4.0：多选附件统一队列（数量 / 总大小上限 + 批量移除）
    val maxAttachments = 24
    val maxAttachmentBytes = 80L * 1024L * 1024L
    fun appendAttachments(incoming: List<PendingAttachment>, emptyNote: String = ""): Int {
        if (incoming.isEmpty()) {
            if (emptyNote.isNotBlank()) vm.notify(emptyNote)
            return 0
        }
        val current = attachments
        val slots = (maxAttachments - current.size).coerceAtLeast(0)
        var total = current.sumOf { it.bytes }
        val accepted = ArrayList<PendingAttachment>()
        var skipped = 0
        for (item in incoming) {
            if (accepted.size >= slots || total + item.bytes > maxAttachmentBytes) {
                skipped++
                continue
            }
            accepted += item
            total += item.bytes
        }
        if (accepted.isNotEmpty()) attachments = current + accepted
        if (skipped > 0) {
            vm.notify("已添加 ${accepted.size} 项，$skipped 项超出数量($maxAttachments)或总大小(80MB)限制未添加")
        }
        return accepted.size
    }
    // v0.4.6：附件读取失败重试 —— 失败 URI 保留下来，可一键重新读取（相册 / 文件 / 文件夹共用）
    fun importAlbumUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            attachmentBusy = "正在读取 ${uris.size} 张图片…"
            val failed = ArrayList<Uri>()
            val items = try {
                withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val name = displayNameOf(context, uri) ?: "图片"
                            val dataUrl = uriToDataUrl(context, uri)
                            val thumb = loadAlbumThumbnail(context, uri)
                            if (dataUrl == null && thumb == null) error("读取失败")
                            PendingAttachment(
                                id = System.nanoTime(),
                                kind = "image",
                                name = name,
                                image = thumb,
                                dataUrl = dataUrl.orEmpty(),
                                bytes = dataUrl.orEmpty().length.toLong(),
                            )
                        }.getOrElse { failed += uri; null }
                    }
                }
            } finally { attachmentBusy = null }
            attachmentFailed = if (failed.isNotEmpty()) {
                val retryUris = failed.toList()
                AttachmentRetry("${retryUris.size} 张图片读取失败", { importAlbumUris(retryUris) })
            } else null
            appendAttachments(items, if (failed.isEmpty()) "未能读取所选图片" else "")
            if (items.isNotEmpty()) vm.notify("已添加 ${items.size} 张图片" + if (items.any { it.dataUrl.isNotBlank() }) "，发送时交给支持识图的模型" else "，但图片编码失败，将只发送文字说明")
        }
    }
    fun importDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            attachmentBusy = "正在读取 ${uris.size} 个文件…"
            val failed = ArrayList<Uri>()
            val items = try {
                withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val name = displayNameOf(context, uri) ?: "文件"
                            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                            val format = fileFormatOf(name, mime)
                            val bytes = runCatching {
                                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                            }.getOrNull()?.takeIf { it > 0L } ?: 0L
                            val text = readTextFile(context, uri)
                            val savedPath = saveAttachmentToWorkspace(context, uri, name)
                            // 文本读不出（二进制正常）但落盘也失败 → 视为读取失败，可重试
                            if (text == null && savedPath == null) error("读取失败")
                            PendingAttachment(
                                id = System.nanoTime(),
                                kind = "file",
                                name = name,
                                format = format,
                                text = text.orEmpty(),
                                savedPath = savedPath.orEmpty(),
                                bytes = bytes,
                            )
                        }.getOrElse { failed += uri; null }
                    }
                }
            } finally { attachmentBusy = null }
            attachmentFailed = if (failed.isNotEmpty()) {
                val retryUris = failed.toList()
                AttachmentRetry("${retryUris.size} 个文件读取失败", { importDocumentUris(retryUris) })
            } else null
            appendAttachments(items, if (failed.isEmpty()) "未能读取所选文件" else "")
            if (items.isNotEmpty()) vm.notify("已添加 ${items.size} 个文件" + if (items.any { it.savedPath.isNotBlank() }) "（已保存到工作区 附件/）" else "")
        }
    }
    fun importFolderUri(uri: Uri) {
        scope.launch {
            attachmentBusy = "正在读取文件夹…"
            val snap = try { withContext(Dispatchers.IO) {
                runCatching { com.muyun.miao.core.dev.PhoneFolderReader.read(context, uri) }.getOrNull()
            } } finally { attachmentBusy = null }
            if (snap != null) {
                attachmentFailed = null
                val item = PendingAttachment(
                    id = System.nanoTime(),
                    kind = "folder",
                    name = snap.name,
                    format = "FOLDER",
                    text = snap.summary,
                    bytes = snap.summary.length.toLong(),
                )
                // v0.4.3：文件夹也走统一队列（受数量/大小上限约束），可多次选择不同文件夹批量添加
                val added = appendAttachments(listOf(item))
                if (added > 0) vm.notify("已添加手机文件夹 ${snap.name}，可继续添加多个文件夹")
            } else {
                val folderName = runCatching { displayNameOf(context, uri) }.getOrNull()?.takeIf { it.isNotBlank() } ?: "所选文件夹"
                attachmentFailed = AttachmentRetry("文件夹「$folderName」读取失败", { importFolderUri(uri) })
                vm.notify("读取手机文件夹失败，可点上方提示重试")
            }
        }
    }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.currentConversationId) { activeSkill = null }

    /** 底部弹层（附件/引用/技能/项目）出现前先收起输入法，避免被键盘遮挡。 */
    fun hideImeForSheet() {
        runCatching { focusManager.clearFocus(force = true) }
        runCatching {
            val activity = context as? android.app.Activity
            val token = activity?.currentFocus?.windowToken ?: activity?.window?.decorView?.windowToken
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            if (token != null) imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    // v0.1.28：底部弹层打开时联动顶部栏一起变暗
    val anyBottomSheetOpen = attachOpen || apkSheetOpen || refSheetOpen || actionMessage != null || projectSheetOpen
    // v0.3.11：弹层开关时立即同步变暗状态（Compose 状态），让全屏遮罩与顶栏遮罩同一帧生效，不再一帧延迟
    fun syncSheetDimNow() {
        SheetDimState.visible = attachOpen || apkSheetOpen || refSheetOpen || actionMessage != null || projectSheetOpen
    }
    SideEffect {
        if (SheetDimState.visible != anyBottomSheetOpen) SheetDimState.visible = anyBottomSheetOpen
        SheetDimState.onDismiss = when {
            actionMessage != null -> { { actionMessage = null; SheetDimState.visible = false } }
            projectSheetOpen -> { { projectSheetOpen = false; SheetDimState.visible = false } }
            attachOpen -> { { attachOpen = false; syncSheetDimNow() } }
            apkSheetOpen -> { { apkSheetOpen = false; SheetDimState.visible = false } }
            refSheetOpen -> { { refSheetOpen = false; SheetDimState.visible = false } }
            else -> null
        }
    }
    DisposableEffect(Unit) {
        onDispose { SheetDimState.visible = false }
    }
    // v0.1.98：项目绑定面板打开时拦截返回键，先收起面板（原先会穿透到「再按一次返回桌面」）
    AppBackHandler(enabled = projectSheetOpen) { projectSheetOpen = false }

    // 提示词优化结果回填输入框（一次性消费）
    LaunchedEffect(state.optimizedPrompt) {
        state.optimizedPrompt?.let { optimized ->
            promptCanRevert = true
            optimizedInput = optimized
            input = optimized
            vm.consumeOptimizedPrompt()
        }
    }

    LaunchedEffect(apkSheetOpen) {
        if (apkSheetOpen) {
            apkQuery = ""
            apkLoading = true
            apkApps = withContext(Dispatchers.IO) { loadInstalledApks(context) }
            apkLoading = false
        }
    }

    LaunchedEffect(refSheetOpen) {
        if (refSheetOpen) {
            val (files, projects) = withContext(Dispatchers.IO) {
                runCatching {
                    val (root, _) = DevWorkspace.resolveRoot(context)
                    DevWorkspace.listFiles(root).take(40) to DevWorkspace.listProjects(root)
                }.getOrDefault(emptyList<DevFile>() to emptyList<DevProject>())
            }
            refFiles = files
            refProjects = projects
        }
    }

    /** 输入变化：在输入框键入 @ 时收起 @ 并弹出「引用文件和对话」选择层。 */
    fun updateInput(next: String) {
        clearPromptOptimizeIfEdited(next)
        if (next.length > input.length && next.endsWith("@")) {
            input = next.dropLast(1)
            hideImeForSheet()
            refSheetOpen = true
        } else {
            input = next
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val name = saveCapturedPhoto(context, bitmap)
            scope.launch {
                attachmentBusy = "正在处理照片…"
                val dataUrl = try { withContext(Dispatchers.IO) { bitmapToDataUrl(bitmap) } } finally { attachmentBusy = null }
                val item = PendingAttachment(
                    id = System.nanoTime(),
                    kind = "image",
                    name = name,
                    image = bitmap.asImageBitmap(),
                    dataUrl = dataUrl.orEmpty(),
                    bytes = dataUrl.orEmpty().length.toLong(),
                )
                // v0.4.3：相机连拍也走统一附件队列（受 24 项 / 80MB 上限约束），可连续拍照批量添加
                appendAttachments(listOf(item))
                vm.notify(if (dataUrl != null) "已添加照片，可继续拍照（多张会一起发送）" else "已添加照片，但图片编码失败，将只发送文字说明")
            }
        }
    }
    // v0.4.0：相册多选（系统 PickMultipleVisualMedia，最多 20 张）；v0.4.6：失败项可重试
    val albumLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        importAlbumUris(uris)
    }
    // v0.4.0：文件多选（OpenMultipleDocuments），逐个落盘工作区 附件/ 并附带文本摘要；v0.4.6：失败项可重试
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        importDocumentUris(uris)
    }

    // v0.1.27：指定 AI 读取手机文件夹内容（SAF 选取目录，内容摘要随消息发送）；v0.4.6：读取失败可重试
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            importFolderUri(uri)
        }
    }

    // v0.1.97：内置语音识别改为「长按说话、松手结束」（按住期间持续录音，松手后收尾出文本）
    var recordGranted by remember {
        mutableStateOf(
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    var pendingSpeechAfterPermission by remember { mutableStateOf(false) }
    var voiceActive by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("") }
    var voicePartial by remember { mutableStateOf("") }
    fun appendVoiceText(heardRaw: String) {
        val heard = heardRaw.trim()
        if (heard.isNotBlank()) {
            val merged = if (input.isBlank()) heard else input.trimEnd() + " " + heard
            input = merged.take(4000)
            vm.chatDraft = input
        } else {
            vm.notify("没有识别到语音内容，请再试一次")
        }
    }
    fun startVoiceNow() {
        voiceActive = true
        voicePartial = ""
        voiceStatus = "正在准备本地语音模型…"
        MiaoSpeech.start(
            context = context,
            listener = object : MiaoSpeech.Listener {
                override fun onStatus(text: String) {
                    if (voiceActive) voiceStatus = text
                }

                override fun onPartial(text: String) {
                    if (voiceActive) voicePartial = text.take(120)
                }

                override fun onFinal(text: String) {
                    appendVoiceText(text)
                }

                override fun onError(message: String) {
                    vm.notify(message)
                }

                override fun onEnd() {
                    voiceActive = false
                    voiceStatus = ""
                    voicePartial = ""
                }
            },
        )
    }
    val recordPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        recordGranted = granted
        val requestedByHold = pendingSpeechAfterPermission
        pendingSpeechAfterPermission = false
        if (granted) {
            // 长按说话在权限弹窗期间手指已松开：不自动开始录音（避免无按住一直录），提示重新长按
            if (requestedByHold) vm.notify("已获得录音权限，请长按输入框说话，松手结束")
        } else {
            vm.notify("未授予录音权限，无法使用语音识别；可在系统设置中开启麦克风权限")
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { MiaoSpeech.cancel() } }
    }
    /** 长按触发：只负责开始（按住期间识别，松手由 finishVoiceInput 收尾）。 */
    fun startVoiceInput() {
        if (voiceActive) return
        if (!recordGranted) {
            pendingSpeechAfterPermission = true
            val requested = runCatching {
                recordPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            }.isSuccess
            if (!requested) {
                pendingSpeechAfterPermission = false
                vm.notify("无法请求录音权限，请在系统设置中手动开启麦克风权限")
            }
            return
        }
        startVoiceNow()
    }
    /** 松手/取消触发：结束录音并把当前语音识别为最终文本写入输入框。 */
    fun finishVoiceInput() {
        if (voiceActive) {
            voiceStatus = "正在结束识别…"
            MiaoSpeech.stop()
        }
    }
    // v0.1.90：贴底跟随状态提前声明，发送消息时恢复跟随并回到最新消息（避免上滑看历史时发送后停在中途）
    var followBottom by remember { mutableStateOf(true) }
    fun sendCurrent() {
        val rawBase = input.trim()
        val refs = references
        val allAtts = attachments
        val quote = quoted
        if (rawBase.isEmpty() && refs.isEmpty() && allAtts.isEmpty() && quote == null) return
        val base = if (rawBase.isEmpty() && quote != null) "请参考这条消息继续处理。" else rawBase
        // v0.1.61：当前模型是否开启「文本 + 图片」输入；未开启时图片只保留文字说明
        val imageSupported = state.effectiveProvider?.modelConfigs?.any { it.id == state.config.model && it.supportsImage } == true
        val turnImages = if (imageSupported) allAtts.filter { it.kind == "image" && it.dataUrl.isNotBlank() }.map { it.dataUrl } else emptyList()
        val finalText = buildString {
            if (base.isNotEmpty()) append(base)
            allAtts.forEach { att ->
                when (att.kind) {
                    "folder" -> if (att.text.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append("[手机文件夹：").append(att.name).append("]\n")
                        append(att.text.take(12000))
                    }
                    "file" -> {
                        if (isNotEmpty()) append("\n\n")
                        append("[文件附件：").append(att.name).append("]")
                        if (att.savedPath.isNotBlank()) {
                            append("（已保存到工作区：").append(att.savedPath).append("；")
                            if (att.format.equals("ZIP", true) || att.name.endsWith(".zip", true)) {
                                append("如需安装技能/插件/工具包，请直接调用 skill_install(path=\"").append(att.savedPath).append("\")，不要用 read_file 读取压缩包内容）")
                            } else {
                                append("可直接用 read_file 或对应工具按此路径处理）")
                            }
                            append("\n")
                        } else {
                            append("\n")
                        }
                        if (att.text.isNotBlank()) {
                            append(att.text.take(6000))
                        } else if (att.savedPath.isBlank()) {
                            append("（非文本或未能读取内容，仅提供文件名与格式：").append(att.format.ifBlank { "FILE" }).append("）")
                        }
                    }
                    "image" -> {
                        if (isNotEmpty()) append("\n\n")
                        append("[图片附件：").append(att.name)
                        .append("]（").append(if (imageSupported && att.dataUrl.isNotBlank()) "图片已随本条消息发送" else "当前模型未开启识图或图片编码失败，如用户问到该图片请说明需用文字描述其内容").append("）")
                    }
                }
            }
            refs.forEach { ref ->
                val body = when (ref.kind) {
                    "file" -> if (ref.detail.endsWith(".apk", ignoreCase = true)) {
                        "APK 文件已保存在工作区：${ref.detail}（请用 device_ui action=app_info 读取应用信息；授权 root/Shizuku 后可用 device_shell 或 env_call 分析，不要把 APK 当文本读取）"
                    } else runCatching {
                        val (root, _) = DevWorkspace.resolveRoot(context)
                        val file = java.io.File(root, ref.detail)
                        if (file.exists()) DevWorkspace.readText(file, 2000) else "（文件不存在）"
                    }.getOrDefault("（读取失败）")
                    "project" -> "继续开发项目「${ref.label}」文件夹内的内容，沿用该项目已有文件与结构（写入文件时 project 参数使用「${ref.label}」）。"
                    else -> ref.content
                }
                if (isNotEmpty()) append("\n\n")
                val kindLabel = when (ref.kind) {
                    "file" -> "文件"
                    "project" -> "项目"
                    else -> "对话"
                }
                append("[引用").append(kindLabel).append("：").append(ref.label).append("]\n")
                append(body.take(2000))
            }
            if (quote != null) {
                if (isNotEmpty()) append("\n\n")
                append("[消息引用：").append(quote.label).append("]\n")
                append(quote.content.take(2000))
            }
        }
        val chosenSkill = activeSkill?.name
        val wasStreaming = state.streaming
        // v0.1.77：执行中发送的内容先进排队（右侧可立即读 / 重新编辑 / 取消），不再有状态条开关
        val queueNow = wasStreaming
        input = ""
        promptOriginal = null
        optimizedInput = null
        promptCanRevert = false
        references = emptyList()
        attachments = emptyList()
        attachmentFailed = null
        activeSkill = null
        quoted = null
        followBottom = true
        vm.sendMessage(finalText, chosenSkill, queue = queueNow, images = turnImages)
        // v0.1.78：排队提示统一由 sendMessage 弹一次，这里不再重复 notify（原实现会弹两次相同 Toast）
    }

    // 交付文件卡片统一挂到对应 AI 回复下方（旧会话中挂在工具行上的文件也迁移到回复下方显示）
    val displayMessages = remember(state.messages) { attachDeliveredFilesToReply(state.messages) }
    // v0.3.01（13）：整轮折叠头（历史轮默认收起、运行轮展开）+ 连续工具分组（≥2 归组）
    val execItems = remember(displayMessages, execState.turns, execState.groups, execState.tools, execState.overrides) {
        ExecListBuilder.build(displayMessages, execState)
    }
    // v0.5.4：总耗时/模型/复制不再单起一行，改挂到结果消息的语音播报同一行展示
    val resultFooterByMsgId = remember(execItems) {
        execItems.filterIsInstance<ExecItem.ResultFooter>().associateBy { it.messageId }
    }
    // v0.5.4：ResultFooter 仅作数据载体（已并入结果消息的语音播报行），列表渲染时过滤掉避免空项占位
    val visibleExecItems = remember(execItems) { execItems.filterNot { it is ExecItem.ResultFooter } }
    val bottomAnchorIndex = visibleExecItems.size

    // —— 贴底跟随（v0.1.25，移植 Aiqyll AIChatPanel 的锚点式逐帧校准） ——
    // 旧实现每个 token 触发一次 scrollToItem：思考/正文成块到达时整段一跳一跳（视频里的「思考抽搐」）。
    // 现在跟随中且正在输出时每帧把列表校准到可滚最底部（scrollToItem(lastIndex, Int.MAX_VALUE) 被
    // clamp 到 maxScroll），内容长多少就跟多少；用户上滑暂停跟随，回到底部自动恢复。
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) {
        // 只要用户开始拖拽就停止跟随（不能等 canScrollForward：刚起手时列表还在底部，
        // 该值仍为 false，会漏判导致自动回弹与手指抢滚动）
        if (dragged) followBottom = false
    }
    LaunchedEffect(listState) {
        snapshotFlow { !listState.isScrollInProgress && !listState.canScrollForward }
            .distinctUntilChanged()
            .collect { atBottom -> if (atBottom) followBottom = true }
    }
    val followState = rememberUpdatedState(followBottom)
    val streamingState = rememberUpdatedState(convStreaming || state.promptOptimizing)
    LaunchedEffect(listState) {
        snapshotFlow { followState.value && (streamingState.value || listState.isScrollInProgress) }
            .collectLatest { active ->
                if (!active) return@collectLatest
                while (true) {
                    withFrameNanos { }
                    if (followState.value && listState.canScrollForward) {
                        val lastIndex = listState.layoutInfo.totalItemsCount - 1
                        if (lastIndex >= 0) listState.scrollToItem(lastIndex, Int.MAX_VALUE)
                    }
                }
            }
    }
    // 新消息入列 / 流式结束（思考收起、正文定型）时补一次贴底校准；流式期间只由上面的逐帧跟随负责，避免每个 token 触发滚动协程造成抖动
    LaunchedEffect(execItems.size, convStreaming) {
        if (!followBottom) return@LaunchedEffect
        withFrameNanos { }
        if (listState.canScrollForward) {
            val lastIndex = listState.layoutInfo.totalItemsCount - 1
            if (lastIndex >= 0) listState.scrollToItem(lastIndex, Int.MAX_VALUE)
        }
    }
    // 切换会话时回到最新位置
    LaunchedEffect(state.currentConversationId) {
        followBottom = true
        selectingMessageId = null
        balancePanelOpen = false
        balanceCollapseSpec = null
        balanceCapsuleRevealed = true
        if (displayMessages.isNotEmpty()) {
            withFrameNanos { }
            listState.scrollToItem(bottomAnchorIndex, Int.MAX_VALUE)
        }
    }
    // v0.1.93：上滑超过 1000dp 才显示「回到最新消息」，避免轻微上移就出现按钮
    val jumpThresholdPx = with(density) { 1000.dp.toPx() }
    val jumpBottomPadPx = with(density) { (if (convStreaming) 222.dp else 184.dp).toPx() }
    val showJumpToLatest by remember {
        derivedStateOf {
            if (state.messages.isEmpty() || followBottom || !listState.canScrollForward) {
                false
            } else {
                val info = listState.layoutInfo
                val anchor = info.visibleItemsInfo.firstOrNull { it.index == info.totalItemsCount - 1 }
                if (anchor == null) {
                    // 底部锚点完全滚出屏幕，说明已上滑较远
                    true
                } else {
                    // 贴底时锚点位于 viewportEnd - bottomPad - anchor.size；差值即已上滑距离
                    val baseline = info.viewportEndOffset - jumpBottomPadPx - anchor.size
                    (baseline - anchor.offset) > jumpThresholdPx
                }
            }
        }
    }
    fun jumpToLatest() {
        scope.launch {
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 0) {
                followBottom = true
                return@launch
            }
            val anchor = total - 1
            // 历史很长时先瞬间跳到末尾附近，再按剩余距离短动画滚到底部，避免长列表动画耗时或抖动
            val visibleLast = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (anchor - visibleLast > 8) {
                listState.scrollToItem((anchor - 6).coerceAtLeast(0), 0)
                withFrameNanos { }
            }
            // 动画期间保持 followBottom=false，避免逐帧贴底循环把平滑滚动变成瞬跳
            val bottomPadPx = with(density) { (if (convStreaming) 222.dp else 184.dp).toPx() }
            val info = listState.layoutInfo
            val anchorItem = info.visibleItemsInfo.firstOrNull { it.index == anchor }
            val remaining = if (anchorItem != null) {
                (anchorItem.offset + anchorItem.size + bottomPadPx - info.viewportEndOffset).coerceAtLeast(0f)
            } else {
                (info.viewportEndOffset * 0.6f).coerceAtLeast(400f)
            }
            if (remaining > 1f) {
                runCatching {
                    listState.animateScrollBy(
                        remaining,
                        tween(MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Emphasized),
                    )
                }
            }
            listState.scrollToItem(anchor, Int.MAX_VALUE)
            followBottom = true
        }
    }
    Box(modifier = Modifier.fillMaxSize().onGloballyPositioned { geom.rootOrigin = it.positionInRoot() }) {
        // v0.3.09：使用自定义壁纸时，在聊天页叠一层页面色薄纱，保证消息/思考/代码文字清晰可读（壁纸仍可见）
        if (LocalWallpaper.current.active) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                palette.bgTop.copy(alpha = 0.72f),
                                palette.bgTop.copy(alpha = 0.58f),
                                palette.bgBottom.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
            )
        }
        // 消息层占满整个区域（输入框直接悬浮其上，半透明输入框能直接看到背后的消息内容）
        if (state.messages.isEmpty()) {
            WelcomePane(
                memoryEnabled = state.memoryEnabled,
                local = state.engineMode == com.muyun.miao.core.model.EngineMode.LOCAL,
                onSuggestion = { text -> vm.sendMessage(text) },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(top = 58.dp, bottom = 150.dp),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                // 底部留白让最后一条消息可滚到余额/输入框上方（输入框悬浮在消息之上）
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 68.dp,
                    bottom = if (convStreaming) 222.dp else 184.dp,
                ),
                // v0.3.05：思考链/工具调用等执行条目收紧；v0.3.09：进一步收紧到 2dp，减少新输出与旧内容之间的间隔
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(
                    items = visibleExecItems,
                    key = { it.key },
                    // v0.4.8：按条目类型复用槽位（折叠头/分组头/消息/页脚），滚动与流式更新时减少无效组合
                    contentType = { it.key.substringBefore(':') },
                ) { item ->
                    // v0.4.8（动效优化）：移除列表项级别的 animateContentSize —— 流式每 70ms 刷新内容都会重启尺寸动画，
                    // 导致整个条目（可能含数百行 Markdown）持续重度量/重排掉帧。展开/收起动画由各子块自身负责。
                    val animModifier = if (convStreaming) {
                        Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                    dampingRatio = 0.86f,
                                    visibilityThreshold = IntOffset(0, 1),
                                ),
                            )
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Box(modifier = animModifier) {
                    ExecItemEnter(animate = convStreaming) {
                    when (item) {
                        is ExecItem.TurnHeader -> TurnCollapseHeader(
                            summary = item.summary,
                            expanded = item.expanded,
                            onToggle = { vm.toggleExecTurn(item.turnId) },
                        )
                        is ExecItem.GroupHeader -> ToolCallGroupHeader(
                            count = item.count,
                            failed = item.failed,
                            expanded = item.expanded,
                            running = item.running,
                            onToggle = { vm.toggleExecGroup(item.groupId) },
                        )
                        // v0.4.9：展开的工具组底部操作条（显示全部/仅看最近 + 收起列表），大列表方便收回
                        is ExecItem.GroupFooter -> ToolGroupFooterRow(
                            footer = item,
                            onToggleAll = { vm.toggleExecGroupAll(item.groupId) },
                            onCollapse = { vm.toggleExecGroup(item.groupId) },
                        )
                        // v0.5.4：ResultFooter 仅作数据载体；总耗时/模型/复制并入下方结果消息的语音播报行
                        is ExecItem.ResultFooter -> Unit
                        is ExecItem.Message -> {
                            val message = item.message
                            MessageBubble(
                                message = message,
                                part = item.part,
                                onContinue = { vm.sendMessage("继续") },
                                onRetryFailed = { vm.retryFailedTurn(state.currentConversationId, message.id) },
                                onSwitchModel = { modelSwitchOpen = true },
                                showReasoning = state.showReasoning,
                                translateThinking = state.features.thinkingTranslate,
                                onTranslate = { raw, cb -> vm.translateText(raw, cb) },
                                onOpenFile = { previewPath = it },
                                onLongPress = { msg -> actionMessage = msg },
                                onRetry = { msg -> vm.retryInterruptedTurn(state.currentConversationId, msg.id) },
                                selectionActive = selectingMessageId == message.id,
                                onEnterSelection = { msg -> selectingMessageId = msg.id },
                                onExitSelection = { selectingMessageId = null },
                                voicePersona = state.persona,
                                toolState = if (message.role == "tool") {
                                    execState.tools[message.toolCallId.ifBlank { "c${message.id}" }]
                                } else null,
                                reasoningElapsedMs = if (message.role == "assistant") {
                                    // v0.4.8：合并思考链直接使用累计总耗时（首段+后续各段），单条回退到按消息 id 查计时
                                    item.reasoningElapsedMs ?: execState.reasoningElapsedMs("msg-${message.id}")
                                } else null,
                                reasoningExpanded = execState.overrides.reasoning["msg-${message.id}"],
                                onToggleReasoning = { vm.toggleExecReasoning(message.id) },
                                toolExpanded = execState.overrides.tools[message.toolCallId.ifBlank { "c${message.id}" }] ?: false,
                                onToggleToolExpand = { vm.toggleExecTool(message.toolCallId.ifBlank { "c${message.id}" }) },
                                animateTransitions = convStreaming,
                                // v0.5.4：总耗时/模型与语音播报同行；思考进行中传起始时间用于 0.1 秒平滑计时
                                // v0.5.5：合并思考链优先用条目自带的实时起始时间（取 pending 段的 startedAt，缺省用消息时间戳）
                                reasoningStartedAtMs = item.reasoningStartedAtMs
                                    ?: if (message.pending) (execState.reasonings["msg-${message.id}"]?.startedAt ?: message.ts) else null,
                                resultDurationMs = resultFooterByMsgId[message.id]?.durationMs,
                                resultModelLabel = state.lastRouteLabel.takeIf { it.isNotBlank() && resultFooterByMsgId.containsKey(message.id) },
                            )
                        }
                    }
                    }
                    }
                }
                // 底部锚点：滚到这一项 = 贴到底部（最后一条消息再长也不会被滚到消息顶部）
                item(key = "__bottom_anchor") {
                    Spacer(Modifier.height(1.dp))
                }
            }
        }

        // 悬浮输入层：外层完全透明、无渐变蒙版/多余容器；只有 Aiqyll 样式的半透明输入框本体
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        ) {
            // v0.3.05：环境下载进度仍在上方；v0.3.06 余额改为可展开的形态融合卡片（右上角胶囊 → 卡片）
            envProgress.takeIf { it.active }?.let { ep ->
                EnvProgressInline(
                    progress = ep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 4.dp),
                )
            }
            // v0.3.06：对话运行中余额像水滴一样融进思考框（由思考框右侧余额胶囊承载），独立胶囊收缩吸收
            // v0.3.08：吸收退场放慢与思考框左向展开同步；点击收起走水球掉落回弹过渡（BalanceCollapseBurst）
            val balanceAbsorbed = convStreaming || state.promptOptimizing
            LaunchedEffect(balanceAbsorbed) { if (balanceAbsorbed) balancePanelOpen = false }
            AnimatedVisibility(
                visible = !balanceAbsorbed,
                // v0.3.11：恢复 v0.3.09 余额胶囊入场/吸收动画（弹性缩放 + 高度展开 + 淡入；吸收时缩小淡出）
                enter = fadeIn(tween(MiaoMotion.SETTLE_MS)) +
                    scaleIn(
                        initialScale = 0.82f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ) +
                    expandVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
                exit = fadeOut(tween(380, easing = MiaoMotion.Standard)) +
                    scaleOut(
                        targetScale = 0.24f,
                        animationSpec = tween(480, easing = MiaoMotion.Standard),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .onGloballyPositioned { coords ->
                            geom.balanceCardOrigin = coords.positionInRoot()
                            geom.balanceCardSize = coords.size
                        }
                        .graphicsLayer { alpha = balanceRevealAlpha }
                        .tourAnchor("chat.balance"),
                ) {
                    BalanceMorphCard(
                        state = state,
                        expanded = balancePanelOpen,
                        onToggle = {
                            balancePanelOpen = !balancePanelOpen
                            balanceCapsuleRevealed = true
                            // 展开动画（约 520ms）期间不立刻刷新余额，避免网络/状态回写插进动画中段造成掉帧
                            if (balancePanelOpen) scope.launch { delay(520); vm.refreshBalance() }
                        },
                        onRefreshBalance = { vm.refreshBalance() },
                        onSaveBalanceAlert = { vm.setBalanceAlertLow(it) },
                        onClose = { startBalanceCollapse() },
                        onDismissCost = { vm.dismissTurnCost() },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            // v0.3.02（EX-05）：当前轮瞬时状态行（重试 / 切换 Key / 上下文压缩 / 敏感暂停；不落库，轮结束消失）
            if (execState.transients.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    execState.transients.takeLast(2).forEach { st ->
                        TransientStatusRow(
                            status = st,
                            onRetryNow = { runCatching { com.muyun.miao.core.ai.StreamRetrySignal.requestRetry() } },
                            onCancel = { vm.stopGeneration() },
                        )
                    }
                }
            }
            // v0.3.01：自动执行预算到顶 / 验收阻断 / 暂停时的内联决策卡（复用审批卡位置，不遮挡输入框）
            // v0.5.7（修复「AI 还在执行任务但页面显示已中断/暂停」）：当前会话正在执行时隐藏暂停/阻断决策卡，
            // 等本轮真正结束再显示，避免旧 Run 状态覆盖正在执行的界面。
            val autoCardRun = if (convStreaming) null else {
                autoBudgetPrompt?.takeIf { it.conversationId == state.currentConversationId }
                    ?: autoRun?.takeIf {
                        it.conversationId == state.currentConversationId && !it.status.terminal &&
                            (it.status == RunStatus.PAUSED_BY_USER || it.status == RunStatus.PAUSED_RECOVERABLE ||
                                it.status == RunStatus.BLOCKED || it.status == RunStatus.SUSPENDED_BUDGET || it.status == RunStatus.WAITING_USER)
                    }
            }
            if (autoCardRun != null) {
                AutoBudgetPromptCard(
                    run = autoCardRun,
                    suspendedBudget = autoCardRun.status == RunStatus.SUSPENDED_BUDGET,
                    onExtend = {
                        if (autoBudgetPrompt != null) vm.resolveAutoBudget("extend")
                        else vm.resumeAutoRun(autoCardRun.conversationId)
                    },
                    onPartial = {
                        if (autoBudgetPrompt != null) vm.resolveAutoBudget("partial")
                        else vm.acceptPartialAutoRun(autoCardRun.conversationId)
                    },
                    onCancel = {
                        if (autoBudgetPrompt != null) vm.resolveAutoBudget("cancel")
                        else vm.abandonAutoRun(autoCardRun.conversationId)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // v0.1.62：工具调用/执行确认与移动数据安装确认显示在输入框顶部（参考 dsh-Go 审批卡 + Aiqyll 内联权限面板）
            // v0.1.67：确认卡与输入框上方的其他浮层统一放在「思考框」上面，思考框固定紧贴输入框
            InlineToolApprovalHost(
                request = pendingApproval,
                dimmed = listState.isScrollInProgress,
                onAllow = { id, remember -> vm.resolveApproval(id, true, remember) },
                onDeny = { id -> vm.resolveApproval(id, false) },
            )
            AnimatedVisibility(
                visible = state.showMeteredEnvPrompt,
                enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + expandVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
                exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard)),
            ) {
                InlineMeteredEnvPrompt(
                    onAllow = { vm.allowMeteredEnvInstall() },
                    onDismiss = { vm.dismissMeteredEnvInstall() },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp),
                )
            }
            // v0.1.65：任务执行期间发送的新内容即时显示在输入框上方（立即读 / 排队读取）；v0.2.00 按会话过滤
            val visiblePending = state.pendingSends.filter { it.convId == 0L || it.convId == state.currentConversationId }
            if (visiblePending.isNotEmpty()) {
                PendingSendsStrip(
                    sends = visiblePending,
                    allowReadNow = convStreaming,
                    onReadNow = { item -> vm.promotePendingSend(item.id) },
                    onReedit = { item ->
                        input = item.text
                        vm.cancelPendingSend(item.id)
                    },
                    onCancel = { item -> vm.cancelPendingSend(item.id) },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 4.dp),
                )
            }
            // v0.1.94：语音输入状态条（录音中可点击停止；识别中显示进度与实时片段）
            if (voiceActive || voiceStatus.isNotBlank() || voicePartial.isNotBlank()) {
                VoiceInputStatusBar(
                    status = voiceStatus.ifBlank { "正在聆听…松手结束" },
                    partial = voicePartial,
                    onStop = { finishVoiceInput() },
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp),
                )
            }
            // v0.1.92：会话运行（生成/工具/优化提示词）时固定显示「思考中」状态框，且始终位于输入框上方第一位（最靠近输入框）
            // v0.1.73：教学引导「思考状态条」步骤期间若未在执行任务，显示同款演示态供聚光灯对准实际位置
            val showStreamingTourDemo = tourStepId == "streaming" && !convStreaming
            // v0.3.07：思考框从余额位置（右上角）向左展开显示；对话结束从左向右收缩回余额位置。
            // v0.3.11：恢复 560ms 展开 / 420ms 收起 的连贯缓动，与余额胶囊吸收退场同步。
            AnimatedVisibility(
                visible = convStreaming || state.promptOptimizing || showStreamingTourDemo,
                enter = fadeIn(tween(420, easing = MiaoMotion.Standard)) +
                    expandHorizontally(
                        animationSpec = tween(560, easing = MiaoMotion.Standard),
                        expandFrom = Alignment.End,
                    ),
                exit = fadeOut(tween(260, easing = MiaoMotion.Standard)) +
                    shrinkHorizontally(
                        animationSpec = tween(420, easing = MiaoMotion.Standard),
                        shrinkTowards = Alignment.End,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 4.dp),
                ) {
                    // 锚点放在内层紧贴状态条本体，聚光灯高亮框与状态条等宽等高
                    Box(modifier = Modifier.fillMaxWidth().tourAnchor("chat.streaming")) {
                        StreamingStatusPill(
                            state = state,
                            execState = execState,
                            preview = showStreamingTourDemo,
                        )
                    }
                }
            }
            Composer(
                state = state,
                inputState = inputState,
                onInputChange = { updateInput(it) },
                attachments = attachments,
                onRemoveAttachment = { id -> attachments = attachments.filterNot { it.id == id } },
                onClearAttachments = { attachments = emptyList() },
                onRemoveAttachments = { ids -> attachments = attachments.filterNot { it.id in ids } },
                attachmentBusy = attachmentBusy,
                attachmentFailed = attachmentFailed,
                references = references,
                onRemoveReference = { id -> references = references.filterNot { it.id == id } },
                quoted = quoted,
                onRemoveQuote = { quoted = null },
                activeSkillName = activeSkill?.name,
                onSkill = {
                    hideImeForSheet()
                    refSheetOpen = true
                },
                onRemoveSkill = { activeSkill = null },
                onAttach = {
                    hideImeForSheet()
                    attachOpen = true
                    SheetDimState.visible = true
                },
                onOptimize = { startOptimizePrompt() },
                onOptimizeLong = {
                    if (state.promptOptimizing || promptCanRevert) startOptimizePrompt()
                    else optimizeReqOpen = true
                },
                promptCanRevert = promptCanRevert,
                onRevertPrompt = { revertPrompt() },
                onSend = { sendCurrent() },
                onStop = { vm.stopGeneration() },
                onExpand = { fullScreenOpen = true },
                askMode = state.features.askMode,
                onAskModeChange = { vm.setAskMode(it) },
                // v0.1.97：项目绑定按钮只在全新会话（尚无消息）显示；已有对话内容后消失，改由侧栏长按修改
                showProjectBind = state.messages.isEmpty(),
                projectLabel = state.currentConversation?.let { it.projectName.ifBlank { it.boundDirName } }.orEmpty(),
                onProjectClick = {
                    hideImeForSheet()
                    projectSheetOpen = true
                },
            )
            Spacer(Modifier.height(6.dp))
        }

        // —— v0.1.97：项目绑定面板（本地目录 / 沙盒项目新建 + 一键快选；新会话尚无会话对象时用占位，绑定后自动建档） ——
        if (projectSheetOpen) {
            val conv = state.currentConversation ?: Conversation(id = 0L)
            ProjectBindOverlay(
                conversation = conv,
                sandboxProjects = state.sandboxProjects,
                onDismiss = { projectSheetOpen = false },
                onBindLocal = { uri, name -> vm.bindConversationDir(conv.id, uri, name) },
                onCreateSandbox = { name -> vm.createSandboxProject(conv.id, name) },
                onBindSandbox = { project -> vm.bindSandboxProject(conv.id, project.slug) },
                onUnbind = { vm.unbindConversationProject(conv.id) },
            )
        }

        // —— 加号附件底部弹层（覆盖下层窗口，参考 dsh-Go app_sheet / Aiqyll AttachmentSheet） ——
        // v0.3.11：遮罩不再做 160ms 淡入，与顶栏遮罩同一帧直接出现，整屏背景同步变暗无延迟
        // v0.4.0：与顶栏遮罩同一颜色/透明度、同一时长同步渐变（160ms），仅一层遮罩不叠加
        AnimatedVisibility(
            visible = attachOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 64.dp)
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        attachOpen = false
                        syncSheetDimNow()
                    },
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
                    syncSheetDimNow()
                    runCatching { photoLauncher.launch(null) }.onFailure { vm.notify("无法打开相机") }
                },
                onAlbum = {
                    attachOpen = false
                    syncSheetDimNow()
                    runCatching {
                        albumLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }.onFailure { vm.notify("无法打开相册") }
                },
                onFolder = {
                    attachOpen = false
                    syncSheetDimNow()
                    runCatching { folderLauncher.launch(null) }.onFailure { vm.notify("无法打开文件夹选择器") }
                },
                onFile = {
                    attachOpen = false
                    syncSheetDimNow()
                    runCatching { fileLauncher.launch(arrayOf("*/*")) }.onFailure { vm.notify("无法打开文件选择器") }
                },
                onExtractApk = {
                    attachOpen = false
                    hideImeForSheet()
                    apkSheetOpen = true
                    SheetDimState.visible = true
                },
            )
        }

        // —— 提取已安装 APK 选择层（加号 → 安装包） ——
        if (apkSheetOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 64.dp)
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { apkSheetOpen = false },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                ApkPickerSheet(
                    query = apkQuery,
                    onQueryChange = { apkQuery = it },
                    apps = apkApps,
                    loading = apkLoading,
                    extracting = apkExtracting,
                    onPick = { picked ->
                        if (!apkExtracting && picked.isNotEmpty()) {
                            apkExtracting = true
                            scope.launch {
                                val rels = withContext(Dispatchers.IO) {
                                    picked.mapNotNull { info ->
                                        runCatching {
                                            val (root, _) = DevWorkspace.resolveRoot(context)
                                            val safe = info.label.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(28).ifBlank { info.packageName }
                                            val target = DevWorkspace.resolveTarget(root, "应用/$safe.apk") ?: return@runCatching null
                                            target.parentFile?.mkdirs()
                                            java.io.File(info.sourcePath).inputStream().use { input ->
                                                target.outputStream().use { output -> input.copyTo(output) }
                                            }
                                            DevWorkspace.relPathOf(root, target)
                                        }.getOrNull()
                                    }
                                }
                                apkExtracting = false
                                if (rels.isNotEmpty()) {
                                    references = references + rels.map { rel ->
                                        ChatReference(id = System.nanoTime(), kind = "file", label = rel, detail = rel, content = "")
                                    }
                                    if (input.isBlank()) {
                                        input = "请逆向分析这些 APK（签名、权限、组件与关键代码），并整理分析报告。"
                                    }
                                    apkSheetOpen = false
                                    vm.notify("已提取 ${rels.size} 个安装包到 应用/，已加入引用；直接发送即可让 AI 逆向分析")
                                } else {
                                    vm.notify("提取安装包失败")
                                }
                            }
                        }
                    },
                    onDismiss = { apkSheetOpen = false },
                )
            }
        }

        // 提示词优化要求（Aiqyll onOptimizeWithRequest）：长按灯泡弹窗填写额外优化要求
        if (optimizeReqOpen) {
            AlertDialog(
                onDismissRequest = { optimizeReqOpen = false },
                properties = DialogProperties(dismissOnBackPress = false, decorFitsSystemWindows = false),
                containerColor = palette.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("优化提示词要求（可选）", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppDialogBackGuard(onDismiss = { optimizeReqOpen = false })
                        Text(
                            text = "填写你希望如何优化当前输入，例如：更简洁、分步骤、保留专业术语、改成开发任务清单…",
                            color = palette.textSub,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                        MiaoInput(
                            value = optimizeReqText,
                            onValueChange = { if (it.length <= 120) optimizeReqText = it },
                            placeholder = "留空则按默认风格优化",
                            singleLine = true,
                            minHeight = 42.dp,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        optimizeReqOpen = false
                        startOptimizePrompt(optimizeReqText.trim())
                    }) {
                        Text("开始优化", color = palette.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { optimizeReqOpen = false }) {
                        Text("取消", color = palette.textSub)
                    }
                },
            )
        }

        // v0.4.4：切换模型弹窗（失败/中断后快速换模型再重试）
        if (modelSwitchOpen) {
            val options = remember(state.providers) {
                state.providers
                    .filter { it.isConfigured || (it.enabled && it.baseUrl.isNotBlank() && it.apiKey.isNotBlank()) }
                    .flatMap { p ->
                        val ids = (listOf(p.model) + p.models + p.modelConfigs.map { it.id })
                            .filter { it.isNotBlank() }
                            .distinct()
                        ids.map { p to it }
                    }
            }
            AlertDialog(
                onDismissRequest = { modelSwitchOpen = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("切换模型", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (options.isEmpty()) {
                            Text("还没有可用模型，请先到 AI 设置配置供应商与模型", color = palette.textSub, fontSize = 12.sp)
                        } else {
                            options.forEach { (provider, modelId) ->
                                val current = state.activeProviderId == provider.id && state.config.model == modelId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (current) palette.primary.copy(alpha = 0.10f) else palette.text.copy(alpha = 0.03f),
                                        )
                                        .clickable {
                                            vm.selectProviderModel(provider.id, modelId)
                                            modelSwitchOpen = false
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = modelId,
                                            color = if (current) palette.primary else palette.text,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = provider.name.ifBlank { provider.protocol.name },
                                            color = palette.textFaint,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (current) {
                                        Text("当前", color = palette.primary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { modelSwitchOpen = false }) {
                        Text("关闭", color = palette.textSub)
                    }
                },
            )
        }

        // 全屏输入（150 字及以上出现展开按钮）
        if (fullScreenOpen) {
            FullScreenInputDialog(
                valueState = inputState,
                onValueChange = {
                    clearPromptOptimizeIfEdited(it)
                    input = it
                },
                optimizing = state.promptOptimizing,
                onOptimize = { startOptimizePrompt() },
                canRevert = promptCanRevert,
                onRevert = { revertPrompt() },
                onDismiss = { fullScreenOpen = false },
                onSend = {
                    fullScreenOpen = false
                    sendCurrent()
                },
            )
        }

        // —— Skills 底部选择层（技能 / 引用文件 / 引用对话） ——
        if (refSheetOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // v0.1.27：遮罩避开顶部栏区域，避免顶部毛玻璃采样到暗色遮罩而发黑
                    .padding(top = 64.dp)
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { refSheetOpen = false },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
            SkillPickerSheet(
                skills = state.skills.filter { it.enabled && it.kind == "skill" && it.instructions.isNotBlank() },
                activeName = activeSkill?.name.orEmpty(),
                pinnedNames = state.pinnedSkills,
                onTogglePin = { name -> vm.togglePinnedSkill(name) },
                onPick = { skill ->
                    activeSkill = skill
                    refSheetOpen = false
                },
                onClear = {
                    activeSkill = null
                    refSheetOpen = false
                },
                files = refFiles,
                projects = refProjects,
                conversations = state.conversations,
                currentConversationId = state.currentConversationId,
                onPickProject = { project ->
                    // v0.1.74：输入框不再提供项目绑定入口；这里仅作为引用附加到当前消息，不改会话绑定
                    references = references + ChatReference(
                        id = System.nanoTime(),
                        kind = "project",
                        label = project.name,
                        detail = project.relPaths.joinToString(" · "),
                        content = "",
                    )
                    refSheetOpen = false
                    vm.notify("已引用项目「${project.name}」，发送后继续开发该项目文件夹")
                },
                onPickFile = { file ->
                    references = references + ChatReference(
                        id = System.nanoTime(),
                        kind = "file",
                        label = file.name,
                        detail = file.relPath,
                        content = "",
                    )
                    refSheetOpen = false
                    vm.notify("已引用文件 ${file.name}")
                },
                onPickConversation = { conv ->
                    val summary = conv.messages.takeLast(6).joinToString("\n") { m ->
                        val who = when (m.role) {
                            "user" -> "用户"
                            "assistant" -> "AI"
                            else -> "工具"
                        }
                        "$who：${m.content.replace("\n", " ").take(300)}"
                    }.ifBlank { "（该对话还没有消息）" }
                    references = references + ChatReference(
                        id = System.nanoTime(),
                        kind = "conversation",
                        label = conv.title.ifBlank { "未命名对话" },
                        detail = "${conv.messages.size} 条消息",
                        content = summary,
                    )
                    refSheetOpen = false
                    vm.notify("已引用对话「${conv.title.ifBlank { "未命名对话" }}」")
                },
                onDismiss = { refSheetOpen = false },
            )
            }
        }

        // 消息长按操作弹层（复制 / 引用 / 再次回答 / 补充内容；参考 dsh-Go 菜单预览 + Aiqyll 底部面板）
        actionMessage?.let { msg ->
            MessageActionOverlay(
                message = msg,
                onDismiss = { actionMessage = null },
                onAction = { target, action ->
                    actionMessage = null
                    val msgText = target.content.ifBlank { target.reasoning }
                    val roleLabel = if (target.role == "user") "用户消息" else "AI 回复"
                    when (action) {
                        MessageAction.COPY -> {
                            clipboard.setText(AnnotatedString(msgText))
                            vm.notify("已复制消息")
                        }
                        MessageAction.QUOTE -> {
                            quoted = QuotedMessage(label = roleLabel, content = msgText.take(1800))
                            vm.notify("已引用该消息，输入修改要求后发送")
                        }
                        MessageAction.REGENERATE -> {
                            vm.sendMessage(
                                "请基于这条回复重新回答，给出更准确、完整的版本。\n\n[消息引用：$roleLabel]\n" + msgText.take(2000),
                            )
                            vm.notify(if (convStreaming) "已插话：基于该消息再次回答" else "正在基于该消息再次回答")
                        }
                        MessageAction.SUPPLEMENT -> {
                            vm.sendMessage(
                                "请在这条回复基础上补充遗漏的细节与可执行的后续内容，不要重复已有内容。\n\n[消息引用：$roleLabel]\n" + msgText.take(2000),
                            )
                            vm.notify(if (convStreaming) "已插话：基于该消息补充内容" else "正在基于该消息补充内容")
                        }
                        MessageAction.SELECT -> {
                            selectingMessageId = target.id
                            vm.notify("已进入自由选择模式：拖动文字选择要复制的段落")
                        }
                    }
                },
            )
        }

        // 交付文件预览（HTML 在 WebView 沙盒运行 / 图片 / 文本）
        previewPath?.let { path ->
            DevFilePreviewDialog(relPath = path, onDismiss = { previewPath = null })
        }

        // v0.3.08：余额卡片收起水球过渡层（盖在输入框之上）：四周收球 → 随机下落 → 弹回胶囊位置并融回胶囊
        balanceCollapseSpec?.let { spec ->
            BalanceCollapseBurst(
                spec = spec,
                onNearEnd = { balanceCapsuleRevealed = true },
                onFinished = {
                    balanceCapsuleRevealed = true
                    balanceCollapseSpec = null
                },
            )
        }

        // v0.3.09：「回到最新消息」移到屏幕最上层（顶部居中、顶栏下方），字体/图标缩小
        AnimatedVisibility(
            visible = showJumpToLatest,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) +
                slideInVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Emphasized)) { -it / 2 } +
                scaleIn(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Emphasized), initialScale = 0.88f),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)) +
                slideOutVertically(tween(MiaoMotion.QUICK_MS)) { -it / 2 } +
                scaleOut(tween(MiaoMotion.QUICK_MS), targetScale = 0.9f),
        ) {
            val pillShape = RoundedCornerShape(999.dp)
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 66.dp)
                    .shadow(
                        elevation = 4.dp,
                        shape = pillShape,
                        clip = false,
                        ambientColor = palette.shadowTint(0.20f),
                        spotColor = palette.shadowTint(0.16f),
                    )
                    .clip(pillShape)
                    .background(palette.primary.copy(alpha = 0.84f))
                    .border(1.dp, palette.onPrimary.copy(alpha = 0.18f), pillShape)
                    .pressable(
                        onClick = { jumpToLatest() },
                        shape = pillShape,
                        scaleDown = 0.94f,
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.onPrimary.copy(alpha = 0.95f),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "回到最新消息",
                    color = palette.onPrimary.copy(alpha = 0.96f),
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** 待发送附件（图片/文件/手机文件夹），仅本地预览；图片不显示文字，文件显示格式 + 文件名。 */
private data class PendingAttachment(
    val id: Long,
    val kind: String,
    val name: String,
    val format: String = "",
    val image: ImageBitmap? = null,
    /** kind == "image"：随消息发送给识图模型的图片（JPEG data URL，长边压缩到 1280）；为空表示编码失败。 */
    val dataUrl: String = "",
    /** kind == "folder"：已读取的手机文件夹内容摘要（随消息发送给 AI）。 */
    val text: String = "",
    /** v0.3.14：文件已保存到工作区的相对路径（如 附件/xxx.zip），AI 可直接用它安装 Skills/工具包。 */
    val savedPath: String = "",
    /** v0.4.0：附件字节大小（多选队列总大小限制与汇总显示）。 */
    val bytes: Long = 0L,
)

/** v0.4.6：附件读取失败记录（保留原始 URI 的重试动作）。 */
private data class AttachmentRetry(val label: String, val retry: () -> Unit)

@Composable
private fun AttachmentChip(
    att: PendingAttachment,
    onRemove: () -> Unit,
    /** v0.4.3：队列管理模式下可点选（批量移除），不显示单删按钮。 */
    selectable: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    if (att.kind == "image") {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.text.copy(alpha = 0.06f))
                .then(if (selected) Modifier.border(2.dp, palette.primary, RoundedCornerShape(12.dp)) else Modifier)
                .then(
                    if (selectable) Modifier.clickable { onToggleSelect?.invoke() } else Modifier,
                ),
        ) {
            if (att.image != null) {
                Image(
                    bitmap = att.image,
                    contentDescription = att.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selectable) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(palette.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // 右上角移除键（无文字）
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0x99101420))
                        .pressable(onClick = onRemove, shape = CircleShape, scaleDown = 0.86f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移除图片",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    } else {
        val shape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .height(44.dp)
                .clip(shape)
                .background(palette.surface.copy(alpha = 0.72f))
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) palette.primary else palette.hairline,
                    shape,
                )
                .then(
                    if (selectable) Modifier.clickable { onToggleSelect?.invoke() } else Modifier,
                )
                .padding(start = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                if (att.kind == "folder") {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(
                        text = att.format.take(5).ifBlank { "FILE" },
                        color = palette.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            Text(
                text = att.name,
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp),
            )
            Spacer(Modifier.width(2.dp))
            if (selectable) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (selected) palette.primary else palette.text.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Text("✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(4.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .pressable(onClick = onRemove, shape = CircleShape, scaleDown = 0.86f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移除文件",
                        tint = palette.textSub,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/** 读取相册图片缩略图（API 29+ 用系统缩略图，低版本按采样解码）。 */
private fun loadAlbumThumbnail(context: Context, uri: Uri): ImageBitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val bmp = context.contentResolver.loadThumbnail(uri, android.util.Size(256, 256), null)
        bmp.asImageBitmap()
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
    }
}.getOrNull()

/** 文件格式徽标：优先扩展名，其次 MIME 类型。 */
private fun fileFormatOf(name: String, mime: String?): String {
    val ext = name.substringAfterLast('.', "").trim().uppercase()
    if (ext.isNotEmpty() && ext.length <= 5 && ext.all { it.isLetterOrDigit() }) return ext
    val m = mime.orEmpty().lowercase()
    return when {
        m.contains("pdf") -> "PDF"
        m.startsWith("image/") -> "IMG"
        m.startsWith("audio/") -> "AUDIO"
        m.startsWith("video/") -> "VIDEO"
        m.contains("zip") || m.contains("compressed") || m.contains("rar") -> "ZIP"
        m.contains("android.package") -> "APK"
        m.contains("word") -> "DOC"
        m.contains("excel") || m.contains("spreadsheet") -> "XLS"
        m.contains("presentation") -> "PPT"
        m.contains("text") -> "TXT"
        else -> "FILE"
    }
}

private fun appendAttachment(current: String, block: String): String =
    if (current.isBlank()) block else current.trimEnd() + "\n" + block

/** v0.1.61：位图长边压缩到 maxSide 后编码为 JPEG data URL（请求体统一用 data URL 表示图片）。 */
private fun bitmapToDataUrl(src: Bitmap, maxSide: Int = 1280): String? = runCatching {
    val scale = maxSide.toFloat() / maxOf(src.width, src.height).coerceAtLeast(1)
    val bmp = if (scale < 1f) {
        Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true)
    } else src
    val bos = java.io.ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos)
    "data:image/jpeg;base64," + android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)
}.getOrNull()

/** v0.1.61：读取相册/文件图片（先按 2 的幂降采样，避免原图占用过多内存），再压缩编码为 data URL。 */
private fun uriToDataUrl(context: Context, uri: Uri, maxSide: Int = 1280): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) > maxSide * 2 * sample) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
    bitmapToDataUrl(bmp, maxSide)
}.getOrNull()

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

/**
 * v0.3.14：把聊天文件附件（含 zip Skill / 工具包）复制保存到工作区 附件/ 目录，
 * 返回相对工作区路径（如 附件/muxiaoyun-v3.4.zip）；AI 的 skill_install 等工具可直接按路径读取安装。
 */
private fun saveAttachmentToWorkspace(context: Context, uri: Uri, displayName: String): String? = runCatching {
    val (root, _) = DevWorkspace.resolveRoot(context)
    val dir = File(root, "附件").apply { mkdirs() }
    val raw = displayName.trim().ifBlank { "attachment_${System.currentTimeMillis()}" }
    val safe = raw.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_").trim('.').ifBlank { "attachment_${System.currentTimeMillis()}" }
    val target = File(dir, safe.take(120))
    val tmp = File(dir, ".${safe.take(100)}.part")
    val input = context.contentResolver.openInputStream(uri) ?: return null
    input.use { ins ->
        tmp.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                total += n
                if (total > 32L * 1024 * 1024) return null
                out.write(buf, 0, n)
            }
        }
    }
    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
    }
    "附件/${target.name}"
}.getOrNull()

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
 * 输入框上方的余额卡片容器（v0.2.02）：Aiqyll ProviderBalanceBar 同款全宽卡片，
 * 收起态单行、点击展开明细；环境下载进行时在卡片上方显示进度条。
 */
@Composable
private fun ComposerTopRow(
    state: MiaoUiState,
    onDismissCost: () -> Unit,
    onRefreshBalance: () -> Unit = {},
    onSaveBalanceAlert: (Double) -> Unit = {},
    envProgress: com.muyun.miao.core.dev.EnvInstallProgress? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (envProgress != null && envProgress.active) {
            EnvProgressInline(
                progress = envProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            )
        }
        WhaleBalanceBar(
            state = state,
            onDismissCost = onDismissCost,
            onRefreshBalance = onRefreshBalance,
            onSaveBalanceAlert = onSaveBalanceAlert,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AttachmentBottomSheet(
    onCamera: () -> Unit,
    onAlbum: () -> Unit,
    onFile: () -> Unit,
    onFolder: () -> Unit,
    onExtractApk: () -> Unit,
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
                ambientColor = palette.shadowTint(0.24f),
                spotColor = palette.shadowTint(0.18f),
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
        AttachmentSheetRow(
            icon = MiaoIcons.Folder,
            title = "文件夹",
            desc = "选择手机文件夹，读取其中内容给 AI",
            onClick = onFolder,
        )
        AttachmentSheetRow(
            icon = MiaoIcons.Shield,
            title = "安装包",
            desc = "从已安装应用提取安装包到 Mychangwu，直接交给 AI 逆向分析",
            onClick = onExtractApk,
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

/** 已安装应用的 APK 信息（用于加号面板「安装包」）。 */
private data class InstalledApkInfo(
    val packageName: String,
    val label: String,
    val sourcePath: String,
    val sizeBytes: Long,
)

private fun loadInstalledApks(context: Context): List<InstalledApkInfo> = runCatching {
    val pm = context.packageManager
    pm.getInstalledApplications(0).mapNotNull { ai ->
        val src = runCatching { ai.sourceDir }.getOrNull() ?: return@mapNotNull null
        val file = java.io.File(src)
        if (!file.isFile) return@mapNotNull null
        val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName)
        InstalledApkInfo(ai.packageName, label, src, file.length())
    }.sortedBy { it.label.lowercase() }
}.getOrDefault(emptyList())

@Composable
private fun ApkPickerSheet(
    query: String,
    onQueryChange: (String) -> Unit,
    apps: List<InstalledApkInfo>,
    loading: Boolean,
    extracting: Boolean,
    onPick: (List<InstalledApkInfo>) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val filtered = remember(query, apps) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    // v0.4.0：安装包多选勾选，批量提取到 Mychangwu/应用
    val selected = remember(apps) { mutableStateOf(setOf<String>()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadowTint(0.24f),
                spotColor = palette.shadowTint(0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("安装包", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "勾选一个或多个已安装应用，提取安装包到 Mychangwu/应用 并加入引用",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
            PillChip(text = "关闭", selected = false, onClick = onDismiss)
        }
        Spacer(Modifier.height(8.dp))
        MiaoInput(
            value = query,
            onValueChange = { if (it.length <= 40) onQueryChange(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索应用名或包名",
            singleLine = true,
            minHeight = 42.dp,
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Text("正在读取已安装应用…", color = palette.textSub, fontSize = 12.5.sp)
            }
            filtered.isEmpty() -> Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                Text("没有匹配的应用", color = palette.textSub, fontSize = 12.5.sp)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(filtered, key = { it.packageName }) { info ->
                    val checked = info.packageName in selected.value
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = {
                                    if (!extracting) {
                                        selected.value = if (checked) selected.value - info.packageName else selected.value + info.packageName
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                scaleDown = 0.985f,
                            )
                            .padding(horizontal = 6.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = info.label.take(1).uppercase().ifBlank { "A" },
                                color = palette.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = info.label,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${info.packageName} · ${formatFileSize(info.sizeBytes)}",
                                color = palette.textFaint,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (checked) palette.primary else palette.text.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (!loading && filtered.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val chosen = filtered.filter { it.packageName in selected.value }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "已选 ${chosen.size} 个",
                    color = palette.textSub,
                    fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f),
                )
                PillChip(
                    text = when {
                        extracting -> "正在提取…"
                        chosen.isNotEmpty() -> "提取所选 ${chosen.size} 个"
                        else -> "提取所选"
                    },
                    selected = chosen.isNotEmpty(),
                    onClick = { if (!extracting && chosen.isNotEmpty()) onPick(chosen) },
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

/** 引用项：文件（Mychangwu 内相对路径）或对话（已拼接摘要内容）。 */
private data class ChatReference(
    val id: Long,
    val kind: String,
    val label: String,
    val detail: String,
    val content: String,
)

/** 长按 AI 消息后引用的草稿（发送时附在消息末尾交给 AI，气泡只显示标签）。 */
private data class QuotedMessage(
    val label: String,
    val content: String,
)

/** AI 消息长按菜单动作。 */
private enum class MessageAction(val label: String) {
    COPY("复制全文"),
    QUOTE("引用"),
    REGENERATE("重新回答"),
    SUPPLEMENT("补充内容"),
    SELECT("选择复制"),
}

@Composable
private fun ReferenceChip(ref: ChatReference, onRemove: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.09f))
            .padding(start = 9.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "@${if (ref.kind == "file") "文件" else "对话"} · ${ref.label}",
            color = palette.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 170.dp),
        )
        Spacer(Modifier.width(3.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .pressable(onClick = onRemove, shape = CircleShape, scaleDown = 0.84f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "移除引用",
                tint = palette.primary,
                modifier = Modifier.size(12.dp),
            )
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
                            ambientColor = palette.shadowTint(0.12f),
                            spotColor = palette.shadowTint(0.08f),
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

/** 菜单预览：去掉 Markdown 强调/代码记号与标题井号并折叠空行（参考 dsh-Go menuPreview）。 */
private fun messageMenuPreview(raw: String): String = raw
    .replace(Regex("\\*\\*|__|`+"), "")
    .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
    .replace(Regex("[ \\t]+\\n"), "\n")
    .replace(Regex("\\n\\s*\\n+"), "\n")
    .trim()

private fun messageActionHint(action: MessageAction): String = when (action) {
    MessageAction.COPY -> "复制全部文字到剪贴板"
    MessageAction.QUOTE -> "引用到输入框，输入要求后随下一条消息发送"
    MessageAction.REGENERATE -> "基于这条回复让 AI 重新回答更准确完整的版本"
    MessageAction.SUPPLEMENT -> "在这条回复基础上补充细节与后续步骤"
    MessageAction.SELECT -> "进入自由选择模式，拖动可选任意段落/句子"
}

/**
 * 消息长按操作弹层（v0.1.33 改版）：
 * 参考 dsh-Go 的 MessageMenu（顶部消息预览 + 分组图标行动作 + 提示副标题）与 Aiqyll 的底部面板交互，
 * 取代原先简陋的 Material DropdownMenu；动效走 MiaoMotion，遮罩避开顶部栏（防毛玻璃采样发黑）。
 */
@Composable
private fun MessageActionOverlay(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onAction: (ChatMessage, MessageAction) -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val isAi = message.role != "user"
    val preview = remember(message.id, message.content, message.pending) {
        val shown = if (message.role == "assistant") ReplyTextSanitizer.stripLeadingFriendPrefix(message.content, streaming = message.pending) else message.content
        messageMenuPreview(shown.ifBlank { message.reasoning }).take(260).ifBlank { "（无正文）" }
    }
    val actions = remember(isAi) {
        if (isAi) listOf(MessageAction.COPY, MessageAction.QUOTE, MessageAction.REGENERATE, MessageAction.SUPPLEMENT, MessageAction.SELECT)
        else listOf(MessageAction.COPY, MessageAction.QUOTE, MessageAction.SELECT)
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 64.dp)
                .background(Color(0x52101420))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .shadow(
                    elevation = 24.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = palette.shadowTint(0.24f),
                    spotColor = palette.shadowTint(0.18f),
                )
                .clip(shape)
                .background(palette.surface.copy(alpha = 0.985f))
                .border(1.dp, palette.hairline, shape)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.16f)),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(palette.primary.copy(alpha = 0.11f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Spark,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (isAi) "AI 回复" else "我的消息",
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.ts)),
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                )
            }
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.text.copy(alpha = 0.04f))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
            ) {
                Text(
                    text = preview,
                    color = palette.textSub,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            val listShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(listShape)
                    .background(palette.surface.copy(alpha = 0.94f))
                    .border(1.dp, palette.hairline, listShape),
            ) {
                actions.forEachIndexed { index, action ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 48.dp)
                                .height(1.dp)
                                .background(palette.hairline),
                        )
                    }
                    val icon: ImageVector = when (action) {
                        MessageAction.COPY -> MiaoIcons.Copy
                        MessageAction.QUOTE -> MiaoIcons.Layers
                        MessageAction.REGENERATE -> MiaoIcons.Spark
                        MessageAction.SUPPLEMENT -> Icons.Rounded.Edit
                        MessageAction.SELECT -> Icons.Rounded.List
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = { onAction(message, action) },
                                shape = RoundedCornerShape(12.dp),
                                scaleDown = 0.985f,
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = action.label,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = messageActionHint(action),
                                color = palette.textFaint,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .pressable(onClick = onDismiss, shape = RoundedCornerShape(14.dp), scaleDown = 0.97f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.text.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "取消",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun QuotedChip(quoted: QuotedMessage, onRemove: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.09f))
            .padding(start = 8.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "引用 · ${quoted.label}",
            color = palette.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = quoted.content.replace("\n", " ").take(26),
            color = palette.textSub,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp),
        )
        Spacer(Modifier.width(3.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .pressable(onClick = onRemove, shape = CircleShape, scaleDown = 0.84f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "移除引用消息",
                tint = palette.textSub,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    part: MessagePart = MessagePart.FULL,
    onContinue: (() -> Unit)? = null,
    onRetryFailed: (() -> Unit)? = null,
    onSwitchModel: (() -> Unit)? = null,
    showReasoning: Boolean,
    translateThinking: Boolean,
    onTranslate: (String, (String) -> Unit) -> Unit,
    onOpenFile: (String) -> Unit,
    onLongPress: (ChatMessage) -> Unit,
    onRetry: (ChatMessage) -> Unit = {},
    selectionActive: Boolean = false,
    onEnterSelection: (ChatMessage) -> Unit = {},
    onExitSelection: () -> Unit = {},
    voicePersona: PersonaConfig = PersonaConfig(),
    modifier: Modifier = Modifier,
    toolState: ToolRunState? = null,
    reasoningElapsedMs: Long? = null,
    reasoningExpanded: Boolean? = null,
    onToggleReasoning: () -> Unit = {},
    toolExpanded: Boolean = false,
    onToggleToolExpand: () -> Unit = {},
    /** v0.3.08：仅执行中播放展开/插入动画；非执行态（历史查看）直接静态呈现。 */
    animateTransitions: Boolean = false,
    /** v0.5.4：思考进行中起始时间（0.1 秒平滑计时）。 */
    reasoningStartedAtMs: Long? = null,
    /** v0.5.4：结果总耗时/模型标签（与语音播报同一行展示）。 */
    resultDurationMs: Long? = null,
    resultModelLabel: String? = null,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val metaClipboard = LocalClipboardManager.current
    val metaScope = rememberCoroutineScope()
    var metaCopied by remember(message.id) { mutableStateOf(false) }
    // v0.1.94：语音播报状态（播放中显示停止图标，点击立即停止）
    val playingVoiceKey by MiaoVoice.playingKey.collectAsState()
    val voiceKey = "msg-${message.id}"
    val isVoicePlaying = playingVoiceKey == voiceKey
    if (message.role == "tool") {
        val isDevTool = message.toolName.isNotBlank() ||
            message.files.isNotEmpty() ||
            message.content.startsWith("内置沙盒")
        if (isDevTool) {
            DevToolMessage(
                message = message,
                onOpenFile = onOpenFile,
                modifier = modifier,
                toolState = toolState,
                expanded = toolExpanded,
                onToggleExpand = onToggleToolExpand,
                animateTransitions = animateTransitions,
            )
        } else {
            ToolResultBubble(message = message, modifier = modifier)
        }
        return
    }
    val isUser = message.role == "user"
    BoxWithConstraintsCompat(modifier = modifier) { maxBubbleWidth ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            // 已移除 AI 方头像
            // v0.1.25（参考 dsh-Go 助手消息全宽排版）：AI 输出左右铺满整行；用户气泡仍限宽靠右
            val bubbleMax = if (isUser) maxBubbleWidth * 0.82f else maxBubbleWidth
            Column(
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = bubbleMax),
            ) {
                if (isUser) {
                    // 引用/附件上下文随消息发送给 AI，气泡内只显示正文 + 标签，避免整段内容撑爆气泡
                    val refMarker = listOf("\n\n[引用", "\n\n[消息引用：", "\n\n[文件附件：", "\n\n[图片附件：", "\n\n[手机文件夹：")
                        .map { message.content.indexOf(it) }
                        .filter { it >= 0 }
                        .minOrNull() ?: -1
                    val bodyText = if (refMarker >= 0) message.content.substring(0, refMarker).trim() else message.content
                    val refLabels = if (refMarker >= 0) {
                        Regex("\\[(引用(?:文件|对话|项目)|消息引用|文件附件|图片附件|手机文件夹)：([^\\]]+)\\]")
                            .findAll(message.content.substring(refMarker))
                            .map { it.groupValues[1] to it.groupValues[2] }
                            .toList()
                    } else {
                        emptyList()
                    }
                    val bubbleClickModifier = if (selectionActive) {
                        Modifier
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                            onDoubleClick = { onEnterSelection(message) },
                            onLongClick = { onLongPress(message) },
                        )
                    }
                    Box(
                        modifier = Modifier
                            // 带圆角的正方形气泡（四角统一 13dp，更紧凑小巧）
                            .clip(RoundedCornerShape(13.dp))
                            .then(bubbleClickModifier)
                            .background(palette.primaryBrush())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        val bubbleContent: @Composable () -> Unit = {
                            Column {
                                if (bodyText.isNotEmpty()) {
                                    Text(
                                        text = bodyText,
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        lineHeight = 19.5.sp,
                                    )
                                }
                                if (refLabels.isNotEmpty()) {
                                    if (bodyText.isNotEmpty()) Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = refLabels.joinToString("  ") { (kind, label) ->
                                            when {
                                                kind == "消息引用" -> "引用消息 · $label"
                                                kind.startsWith("引用") -> "@$kind · $label"
                                                else -> "$kind · $label"
                                            }
                                        },
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                    )
                                }
                            }
                        }
                        if (selectionActive) {
                            SelectionContainer { bubbleContent() }
                        } else {
                            bubbleContent()
                        }
                    }
                    if (selectionActive) {
                        Spacer(Modifier.height(4.dp))
                        SelectionModeHint(onExit = onExitSelection)
                    }
                } else {
                    // 助手消息（v0.1.81）：快速双击正文进入自由选择复制；长按打开菜单（复制全文/引用/重新回答/补充内容/选择复制）
                    AssistantCard(
                        part = part,
                        onContinue = onContinue,
                        onRetryFailed = onRetryFailed,
                        onSwitchModel = onSwitchModel,
                        animateTransitions = animateTransitions,
                        reasoningElapsedMs = reasoningElapsedMs,
                        reasoningStartedAtMs = reasoningStartedAtMs,
                        reasoningExpanded = reasoningExpanded,
                        onToggleReasoning = onToggleReasoning,
                        message = message,
                        showReasoning = showReasoning,
                        translateThinking = translateThinking,
                        onTranslate = onTranslate,
                        onOpenFile = onOpenFile,
                        onRetry = { onRetry(message) },
                        selectionActive = selectionActive,
                        onExitSelection = onExitSelection,
                        modifier = if (selectionActive) {
                            Modifier
                        } else {
                            Modifier.combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                                onDoubleClick = { onEnterSelection(message) },
                                onLongClick = { onLongPress(message) },
                            )
                        },
                    )
                }
                // v0.3.05：思考链/工具调用等纯执行中间消息（正文为空）不显示时间，减少干扰与占位
                // v0.5.0：轮中间的「重要正文段」（INTERMEDIATE）不是最终输出，不显示时间与语音播报
                val showTimeMeta = isUser || (message.content.isNotBlank() &&
                    part != MessagePart.REASONING_ONLY && part != MessagePart.INTERMEDIATE && part != MessagePart.ERROR_VISIBLE)
                if (showTimeMeta) {
                Spacer(Modifier.height(3.dp))
                val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.ts))
                val timeModifier = if (isUser) {
                    Modifier.padding(horizontal = 4.dp)
                } else {
                    // 长按时间打开消息操作弹层（正文长按留给文字选择复制）
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                            onLongClick = { onLongPress(message) },
                        )
                        .padding(horizontal = 4.dp)
                }
                if (isUser) {
                    Text(
                        text = timeText,
                        color = palette.textFaint,
                        fontSize = 9.5.sp,
                        modifier = timeModifier,
                    )
                } else {
                    // v0.1.92：语音播报改为时间旁的小播放键，与时间垂直对齐
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!message.pending && !message.error && message.content.isNotBlank()) {
                            val playShape = RoundedCornerShape(999.dp)
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(playShape)
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (isVoicePlaying) {
                                                MiaoVoice.stop()
                                            } else {
                                                val cleaned = ReplyTextSanitizer.sanitizeAssistantReply(message.content)
                                                MiaoVoice.speak(context, cleaned, voicePersona, key = voiceKey) { err ->
                                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    )
                                    .semantics { contentDescription = if (isVoicePlaying) "停止语音播报" else "语音播报当前回复" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isVoicePlaying) {
                                    // 播放中：显示停止图标（实心小方块），点击立即停止
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(palette.danger),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = timeText,
                            color = palette.textFaint,
                            fontSize = 9.5.sp,
                            modifier = timeModifier,
                        )
                        // v0.5.4（用户要求）：总耗时与模型标签放在语音播报同一行，复制按钮同行紧随
                        resultDurationMs?.let { dur ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "总耗时 ${formatElapsedLabel(dur)}",
                                color = palette.textFaint,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                            )
                        }
                        if (!resultModelLabel.isNullOrBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = resultModelLabel,
                                color = palette.textFaint,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (resultDurationMs != null && message.content.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (metaCopied) "已复制" else "复制",
                                color = if (metaCopied) palette.success else palette.textSub,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            metaClipboard.setText(AnnotatedString(message.content))
                                            metaCopied = true
                                            metaScope.launch {
                                                delay(1500L)
                                                metaCopied = false
                                            }
                                        },
                                    )
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                    .background(palette.text.copy(alpha = 0.05f), RoundedCornerShape(999.dp)),
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

/** dsh-Go 风格「使用技能 · 名称」行。 */
@Composable
private fun SkillUsedRow(name: String, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(palette.text.copy(alpha = 0.035f))
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // v0.1.28：左侧图标统一 18dp 圆形徽标，与思考 / 工具行同尺寸同左边距
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiaoIcons.Layers,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(11.dp),
            )
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text = "使用技能 · $name",
            color = palette.textSub,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 内置工具调用行（v0.1.54）：
 * - 默认折叠，不在对话里平铺代码/日志；点击标题行展开完整输出；
 * - 写文件/追加/删除即使折叠也始终显示「+N 字 / -N 字」变更量（参考 Aiqyll 的改动统计）；
 * - 出错时折叠态只显示两行简短错误摘要，展开后再显示完整输出与「报错日志详情 · 点击复制」。
 */
@Composable
private fun DevToolMessage(
    message: ChatMessage,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
    toolState: ToolRunState? = null,
    expanded: Boolean = false,
    onToggleExpand: () -> Unit = {},
    /** v0.3.08：仅执行中播放展开动画；非执行态直接静态呈现。 */
    animateTransitions: Boolean = false,
) {
    val palette = MiaoColors.current
    // v0.3.02（EX-01）：展开态由 ViewModel 展开覆盖表并持久化（跨重组/旋转/重启保留）
    val open = expanded
    val tool = remember(message.toolName) { ToolRegistry.canonical(message.toolName) }
    // v0.3.05：工具行只显示「调用工具」状态，不再暴露具体工具名/参数（详细调用信息仅在展开后查看）
    val rowTitle = when {
        message.error -> "工具调用失败"
        message.pending -> "正在调用工具"
        else -> "已调用工具"
    }
    val icon = MiaoIcons.Grid
    val detail = message.toolDetail.ifBlank {
        message.content.lineSequence().firstOrNull().orEmpty().substringAfter("：").trim()
    }
    val output = message.toolOutput.ifBlank {
        message.content.lineSequence().drop(1).joinToString("\n").trim()
    }
    // v0.1.87：写入文件条目展开时优先展示实际待写入内容（而非「已写入」状态文案）；
    // 工具执行中展开可查看 AI 当前调用的工具/参数与思考链。
    val isWriteTool = tool in setOf("write_file", "append_file", "edit_file", "create_file")
    val isFileTool = isWriteTool || tool == "delete_file"
    val writeContent = message.toolInput.trimEnd()
    val hasWriteContent = isWriteTool && writeContent.isNotBlank()
    // 展开区显示裁剪版避免超长日志拖慢页面；「报错日志详情」复制仍使用完整日志
    val shownOutput = if (output.length <= 12_000) output else
        output.take(3_000) + "\n…（中间省略，完整日志请点击下方「报错日志详情」复制）…\n" + output.takeLast(8_500)
    val shownInput = if (writeContent.length <= 16_000) writeContent else
        writeContent.take(12_000) + "\n…（后续内容已省略，完整内容见写入结果或工作区文件）…\n" + writeContent.takeLast(3_000)
    // v0.1.90：工具详情里的 AI 思考链展示完整内容（展开工具行即表示用户主动查看，不再截断前段思考）
    val shownReasoning = message.reasoning.trim()
    // v0.3.05：报错日志优先级最高 —— 折叠态也直接给出可定位修复的多行报错摘要与复制入口
    val errorPreview = if (message.error) {
        // 优先提取报错关键字/系统报错段（可定位修复），提取不到时回退完整输出前几行
        val source = extractErrorOnly(output).ifBlank { output }
        // v0.5.1：折叠态报错摘要收紧为 3 行 / 220 字，避免多条失败卡堆满屏幕（展开可看完整报错原因）
        source.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString("\n").take(220)
    } else ""
    // v0.5.5：失败自检诊断（类别/原因/建议/依据），折叠态与展开态都展示，并随复制反馈
    val failureDiagnosis = remember(message.id, output, message.error) {
        if (message.error) ToolFailureDiagnosis.diagnose(tool, output, finalized = true) else null
    }
    // v0.5.4：工具执行中按 0.1 秒平滑计时（起始时间取执行状态 startedAt，缺省用消息时间戳）
    // v0.5.5：运行判定兼容 toolState 为 RUNNING（message.pending 被清洗/恢复时也能继续计时）；完成后显示实际耗时
    val runningTool = !message.error && (message.pending || toolState?.status == ToolCallStatus.RUNNING)
    val toolStartMs = toolState?.startedAt?.takeIf { it > 0L } ?: message.ts.takeIf { it > 0L } ?: 0L
    val toolLiveMs = rememberSmoothElapsed(toolStartMs, runningTool)
    val toolElapsedLabel = "%.1f".format(toolLiveMs / 1000.0) + " 秒"
    val doneToolMs = if (!runningTool && !message.error) {
        toolState?.let { st -> st.endedAt?.let { e -> (e - st.startedAt).coerceAtLeast(0L) } } ?: 0L
    } else 0L
    val rowShape = RoundedCornerShape(14.dp)
    // v0.4.8（动效优化）：去掉外层 animateContentSize（展开由内部 AnimatedVisibility 单次动画负责），
    // 消除双层布局动画叠加与流式进度刷新时的持续重排。
    Column(
        modifier = modifier
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    // v0.5.5：调用失败的工具整行标红（浅红底 + 红边框），在折叠的轮次/列表里一眼可见
                    if (message.error) Modifier
                        .clip(rowShape)
                        .background(palette.danger.copy(alpha = 0.07f))
                        .border(1.dp, palette.danger.copy(alpha = 0.28f), rowShape)
                    else Modifier,
                )
                .pressable(onClick = onToggleExpand, shape = rowShape, scaleDown = 0.985f)
                .padding(horizontal = if (message.error) 6.dp else 2.dp, vertical = 2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background((if (message.error) palette.danger else palette.primary).copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (message.pending && !message.error) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            color = palette.primary,
                            strokeWidth = 1.5.dp,
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (message.error) palette.danger else palette.primary,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        runningTool -> "$rowTitle · $toolElapsedLabel"
                        doneToolMs > 0L -> "$rowTitle · ${"%.1f".format(doneToolMs / 1000.0)} 秒"
                        else -> rowTitle
                    },
                    color = if (message.error) palette.danger else palette.text,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                val rotation by animateFloatAsState(
                    targetValue = if (open) 180f else 0f,
                    animationSpec = tween(if (animateTransitions) MiaoMotion.QUICK_MS else 0),
                    label = "toolArrow",
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (open) "收起输出" else "展开输出",
                    tint = palette.textFaint,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(rotation),
                )
            }
            // v0.3.05：报错日志高优先级 —— 折叠态直接显示红色报错卡（多行报错 + 复制），无需先展开
            if (!open && message.error && errorPreview.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, start = 24.dp, end = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.danger.copy(alpha = 0.07f))
                        .border(1.dp, palette.danger.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val fixText = message.toolOutput.ifBlank { message.content }
                    val fixCmd = remember(message.id, fixText) { FixCommand.extractShellCommand(fixText) }
                    val fixNeedPerm = remember(message.id, fixText) {
                        fixCmd == null && FixCommand.needsPermissionAction(fixText)
                    }
                    val fixNeedDevice = remember(message.id, fixText) {
                        FixCommand.needsDeviceCheck(fixText)
                    }
                    var fixCopied by remember(message.id) { mutableStateOf(false) }
                    val fixClipboard = LocalClipboardManager.current
                    val fixContext = LocalContext.current
                    LaunchedEffect(fixCopied) {
                        if (fixCopied) {
                            delay(1600)
                            fixCopied = false
                        }
                    }
                    Text(
                        text = "报错日志 · 优先定位修复",
                        color = palette.danger,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = errorPreview,
                        color = palette.danger,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    failureDiagnosis?.let { d ->
                        // v0.6.0：明确区分「软件自身 / 外部工具或环境」并给出错误类别说明（禁止未归类失败）
                        Text(
                            text = "AI 自检 · ${d.originLabel()}｜${d.errorClass}\n${d.classExplanation()}",
                            color = palette.danger,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ErrorLogCopyPill(
                            id = message.id,
                            logText = message.toolOutput.ifBlank { message.content },
                            diagnosis = failureDiagnosis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "点击行展开完整报错与详情",
                            color = palette.textSub,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // v0.4.2：报错一键修复入口（复制修复命令 / 去授权），不把长模板再注入上下文
                    if (fixCmd != null || fixNeedPerm || fixNeedDevice) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (fixCmd != null) {
                                FixActionChip(
                                    text = if (fixCopied) "已复制修复命令" else "复制修复命令",
                                    tint = if (fixCopied) palette.success else palette.primary,
                                    onClick = {
                                        fixClipboard.setText(AnnotatedString(fixCmd))
                                        fixCopied = true
                                    },
                                )
                            }
                            if (fixNeedDevice) {
                                FixActionChip(
                                    text = "检查设备",
                                    tint = palette.primary,
                                    onClick = {
                                        val acc = runCatching {
                                            com.muyun.miao.core.device.PhoneControl.accessibilityEnabled(fixContext)
                                        }.getOrDefault(false)
                                        val files = runCatching {
                                            com.muyun.miao.core.device.PhoneControl.hasAllFilesAccess(fixContext)
                                        }.getOrDefault(false)
                                        val shizuku = runCatching {
                                            com.muyun.miao.core.device.PhoneControl.hasShizukuAccess()
                                        }.getOrDefault(false)
                                        val root = runCatching {
                                            com.muyun.miao.core.device.PhoneControl.hasRoot()
                                        }.getOrDefault(false)
                                        fun yn(v: Boolean) = if (v) "已开启" else "未开启"
                                        android.widget.Toast.makeText(
                                            fixContext,
                                            "设备状态 · 无障碍：${yn(acc)} · Shizuku：${yn(shizuku)} · 所有文件访问：${yn(files)} · root：${yn(root)}",
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                    },
                                )
                            }
                            if (fixNeedPerm) {
                                FixActionChip(
                                    text = "去授权",
                                    tint = palette.primary,
                                    onClick = {
                                        runCatching {
                                            fixContext.startActivity(
                                                android.content.Intent(
                                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    android.net.Uri.parse("package:${fixContext.packageName}"),
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            // v0.5.1（修复「点击失败工具看不到内容、要等一会才显示」）：去掉展开的 AnimatedVisibility
            // 高度动画——流式期间每 500ms~1s 进度刷新 + 大段日志展开动画逐帧重排会严重卡顿，内容像要等一会才出来。
            // 现在点击即直接渲染完整详情（无动画延迟）。
            if (open) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp, start = 24.dp, end = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val running = message.pending && !message.error
                    // v0.3.05：报错时优先展示完整报错日志与复制入口（放在所有详情块之前）
                    // v0.5.0（错误布局优化）：只展示「精简后的报错原因」而不是整段原样输出（与折叠态预览、
                    // 调用参数里回显的命令不再重复），并标注完整日志长度；完整原文通过复制按钮获取。
                    if (message.error) {
                        val errCore = remember(message.id, output) {
                            val picked = extractErrorOnly(output).ifBlank { output }
                            if (picked.length > 1800) picked.take(1800) + "\n…（已省略，完整日志点下方复制）" else picked
                        }
                        ToolDetailBlock(
                            title = "报错原因 · 可定位修复",
                            body = errCore.ifBlank { "（无输出）" },
                            accent = palette.danger,
                            mono = true,
                        )
                        failureDiagnosis?.let { d ->
                            ToolDetailBlock(
                                title = "AI 自检 · 原因与修复建议",
                                body = buildString {
                                    append("类别：").append(d.category)
                                    append("\n原因：").append(d.reason)
                                    append("\n建议：").append(d.suggestion)
                                    if (d.evidence.isNotBlank()) append("\n依据：").append(d.evidence)
                                },
                                accent = palette.textSub,
                                mono = false,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ErrorLogCopyPill(
                                id = message.id,
                                logText = message.toolOutput.ifBlank { message.content },
                                diagnosis = failureDiagnosis,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "完整输出 ${output.length} 字符 · 已提取关键报错",
                                color = palette.textFaint,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // 1) AI 当前调用的工具（执行中）
                    if (running) {
                        ToolDetailBlock(
                            title = "AI 当前调用",
                            body = buildString {
                                append(tool.ifBlank { message.toolName.ifBlank { "工具" } })
                                if (detail.isNotBlank()) append(" · ").append(detail)
                                append("\n状态：执行中，已用时 ").append(toolElapsedLabel).append("…")
                            },
                            accent = palette.primary,
                        )
                    }
                    // 2) 写入文件：展示实际待写入 / 已写入的文件内容，而不是只显示「已写入」状态文案
                    if (hasWriteContent) {
                        ToolDetailBlock(
                            title = when (tool) {
                                "edit_file" -> if (running) "待替换内容（正在写入…）" else "替换内容"
                                "append_file" -> if (running) "待追加内容（正在写入…）" else "追加写入内容"
                                else -> if (running) "待写入内容（正在写入…）" else "写入文件内容"
                            },
                            body = shownInput,
                            accent = palette.primary,
                            mono = true,
                        )
                    }
                    // v0.3.01（13/EX-04）：写/改类工具的结构化差异卡（>20 行折叠，展开上限 200 行并标注已截断）
                    toolState?.diff?.let { diff ->
                        if (!diff.identical && (diff.added > 0 || diff.removed > 0)) {
                            DiffCard(summary = diff)
                        }
                    }
                    // 3) 其它工具调用参数（或执行中但内容为空的写入工具调用）
                    // v0.5.0（错误布局优化）：失败时参数/思考链默认折叠成一行，避免展开后密密麻麻铺满整屏
                    if (!hasWriteContent && message.toolInput.isNotBlank()) {
                        val argTitle = if (isFileTool) "调用参数" else "调用参数（工具入参）"
                        if (message.error) {
                            CollapsibleToolDetail(
                                title = argTitle,
                                body = message.toolInput.take(4000),
                                accent = palette.textSub,
                                mono = true,
                            )
                        } else {
                            ToolDetailBlock(
                                title = argTitle,
                                body = message.toolInput.take(4000),
                                accent = palette.textSub,
                                mono = true,
                            )
                        }
                    }
                    // 4) AI 思考链（本轮调用该工具前的思考过程）
                    if (shownReasoning.isNotBlank()) {
                        if (message.error) {
                            CollapsibleToolDetail(
                                title = "AI 思考链",
                                body = shownReasoning,
                                accent = palette.textFaint,
                                mono = false,
                            )
                        } else {
                            ToolDetailBlock(
                                title = "AI 思考链",
                                body = shownReasoning,
                                accent = palette.textFaint,
                                mono = false,
                            )
                        }
                    }
                    // 5) 执行输出 / 状态（报错输出已在顶部优先展示，此处不再重复）
                    if (!message.error) {
                        if (!hasWriteContent || running) {
                            Text(
                                text = shownOutput.ifBlank { if (running) "正在执行…" else "（无输出）" },
                                color = palette.textSub,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        } else {
                            val statusLine = output.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                            if (statusLine.isNotBlank()) {
                                Text(
                                    text = statusLine,
                                    color = palette.success,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * v0.1.87：工具行展开后的详情块（当前调用工具 / 写入内容 / 调用参数 / AI 思考链）。
 * 轻量圆角底衬 + 小标题，正文默认等宽或常规字体，超长内容由调用方先裁剪。
 */
/**
 * v0.5.0：可折叠的详情块（失败工具展开时参数/思考链默认折叠一行，点击才展开正文）。
 */
@Composable
private fun CollapsibleToolDetail(
    title: String,
    body: String,
    accent: Color,
    mono: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    var open by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { open = !open },
                )
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = accent,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (open) "收起" else "展开",
                color = palette.primary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "收起$title" else "展开$title",
                tint = palette.textFaint,
                modifier = Modifier
                    .size(15.dp)
                    .rotate(if (open) 180f else 0f),
            )
        }
        if (open) {
            Text(
                text = body,
                color = palette.textSub,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                modifier = Modifier.padding(start = 9.dp, end = 9.dp, bottom = 7.dp),
            )
        }
    }
}

@Composable
private fun ToolDetailBlock(
    title: String,
    body: String,
    accent: Color,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    val palette = MiaoColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface.copy(alpha = 0.55f))
            .padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
        Text(
            text = title,
            color = accent,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = body,
            color = palette.textSub,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}

/**
 * v0.1.65：把助手消息末尾的「系统提示/报错段」和正常正文拆开。
 * 仅用于真正出错的回复：正文仍按普通黑色排版，只有报错段显示红色。
 */
private fun splitAssistantError(content: String): Pair<String, String> {
    val markers = listOf(
        "\n\n（交付校验未通过",
        "\n\n（已自动续跑",
        "\n\n（已达到本次最多连续",
        "\n\n（本轮回复未完整生成",
        "\n\n（已取消",
    )
    val idx = markers.map { content.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: return content to ""
    return content.substring(0, idx).trimEnd() to content.substring(idx).trim()
}

/**
 * v0.1.65：点击「报错日志详情 · 点击复制」时只提取错误信息，避免把整段正文/长日志一起复制。
 * 优先取系统报错段与错误关键字行，最多 4000 字符。
 */
private fun extractErrorOnly(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    val tailMarkers = listOf(
        "\n\n（交付校验未通过",
        "\n\n（已自动续跑",
        "\n\n（已达到本次最多连续",
        "\n\n（本轮回复未完整生成",
    )
    tailMarkers.map { text.lastIndexOf(it) }.filter { it >= 0 }.maxOrNull()?.let { idx ->
        if (idx > 0) return text.substring(idx).trim().take(4000)
    }
    if (text.startsWith("请求失败") || text.startsWith("（交付校验") || text.startsWith("（已自动续跑") ||
        text.startsWith("（本轮回复未完整生成") || text.startsWith("（已达到本次最多连续")
    ) {
        return text.take(4000)
    }
    val lines = text.lines()
    val keywords = listOf(
        "error", "exception", "failed", "failure", "denied", "refused", "timeout", "timed out",
        "not found", "no such", "unable", "cannot", "traceback", "fatal", "exit code", "stderr",
        "失败", "错误", "异常", "超时", "拒绝", "无权", "未找到", "无法", "不存在", "退出码", "报错",
    )
    val hits = lines.filter { line ->
        val l = line.lowercase()
        keywords.any { l.contains(it) }
    }
    val picked = when {
        hits.isNotEmpty() -> hits.takeLast(40).joinToString("\n")
        else -> lines.takeLast(12).joinToString("\n")
    }
    return picked.trim().take(4000).ifBlank { text.take(600) }
}

/** 报错日志详情：点击直接复制报错原因/日志（供快速排查修复），复制后短暂提示。 */
@Composable
private fun ErrorLogCopyPill(
    id: Long,
    logText: String,
    modifier: Modifier = Modifier,
    /** v0.5.5：AI 自检诊断；复制时附在报错日志后，用户可直接粘贴反馈。 */
    diagnosis: FailureDiagnosis? = null,
) {
    val palette = MiaoColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(id) { mutableStateOf(false) }
    val diag = remember(diagnosis, logText) { diagnosis ?: ToolFailureDiagnosis.diagnose("", logText, finalized = true) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    Row(
        modifier = modifier
            .pressable(
                onClick = {
                    // v0.1.65：只复制错误信息，不再把整段正文/超长日志复制进剪贴板
                    // v0.5.5：附带 AI 自检诊断（类别/原因/建议），方便直接粘贴反馈排查
                    val base = extractErrorOnly(logText).ifBlank { "（无错误日志）" }
                    val text = if (diag != null && !base.contains("【AI 自检")) base + "\n\n" + diag.block() else base
                    clipboard.setText(AnnotatedString(text))
                    copied = true
                },
                shape = RoundedCornerShape(999.dp),
                scaleDown = 0.95f,
            )
            .clip(RoundedCornerShape(999.dp))
            .background(palette.danger.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiaoIcons.Copy,
            contentDescription = "复制报错日志",
            tint = palette.danger,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = when {
                copied -> "已复制报错与自检 ✓"
                diag != null -> "复制报错与 AI 自检 · 可反馈"
                else -> "报错日志详情 · 点击复制"
            },
            color = palette.danger,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * dsh-Go 风格交付产物卡片（ArtifactCard 布局）：
 * 默认最多列 4 个文件，多出的折叠为「全部 N 个文件 / 收起」；每行 = 类型徽标 + 文件名 + 路径·大小 + 预览。
 */
@Composable
private fun DeliveredFilesCard(
    files: List<String>,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val root = remember { runCatching { DevWorkspace.resolveRoot(context).first }.getOrNull() }
    val shape = RoundedCornerShape(16.dp)
    var expanded by remember(files) { mutableStateOf(false) }
    // v0.1.61：长按交付文件弹出「分享 / 用其他应用打开」
    var actionTarget by remember(files) { mutableStateOf<String?>(null) }
    // v0.1.89：安装失败/无法安装原因用可滚动、可复制的弹窗展示；同时接收系统安装器回调的失败原因
    var localIssue by remember(files) { mutableStateOf<ApkInstaller.InstallIssue?>(null) }
    val globalIssue by ApkInstaller.issue.collectAsState()
    val clipboard = LocalClipboardManager.current
    val collapsible = files.size > 4
    val shown = if (collapsible && !expanded) files.take(4) else files
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadowTint(0.10f),
                spotColor = palette.shadowTint(0.08f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.88f))
            .border(1.dp, palette.hairline, shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        // v0.5.3（产出文件卡片布局重排）：交付物按「安装包优先 + 其余文件紧凑列表」分层展示，
        // 标题右侧汇总总大小、路径过长从中间省略（…/末两级）、类型与大小归一行为一行，整体更整洁易读。
        val totalSizeText = remember(files, root) {
            val total = files.sumOf { rel -> root?.let { r -> runCatching { File(r, rel).length() }.getOrNull() } ?: 0L }
            if (total > 0L) "共 ${DevWorkspace.sizeLabel(total)}" else ""
        }
        val allApk = files.isNotEmpty() && files.all { it.endsWith(".apk", ignoreCase = true) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Layers,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(12.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    allApk && files.size == 1 -> "已交付可安装 APK"
                    allApk -> "已交付 ${files.size} 个可安装 APK"
                    files.size == 1 -> "交付了 1 个文件"
                    else -> "交付了 ${files.size} 个文件"
                },
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (totalSizeText.isNotBlank()) {
                Text(text = totalSizeText, color = palette.textFaint, fontSize = 10.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(5.dp))

        fun shortPath(rel: String): String {
            val segs = rel.split('/')
            return if (segs.size <= 2) rel else "…/" + segs.takeLast(2).joinToString("/")
        }

        // 1) 安装包优先：单独突出为主产物行（更大徽标 + 主色「安装」按钮）
        val apkRows = shown.filter { it.endsWith(".apk", ignoreCase = true) }
        val otherRows = shown.filterNot { it.endsWith(".apk", ignoreCase = true) }
        apkRows.forEach { rel ->
            val name = rel.substringAfterLast('/')
            val sizeText = remember(rel, root) {
                val len = root?.let { r -> runCatching { File(r, rel).length() }.getOrNull() } ?: 0L
                if (len > 0L) DevWorkspace.sizeLabel(len) else ""
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.06f))
                    .pressableLong(
                        onClick = {
                            val target = root?.let { r -> File(r, rel) }
                            if (target != null && target.isFile) {
                                installDeliveredFile(context, target) { issue -> localIssue = issue }
                            } else {
                                onOpenFile(rel)
                            }
                        },
                        onLongClick = { actionTarget = rel },
                        shape = RoundedCornerShape(12.dp),
                        scaleDown = 0.985f,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DevFileBadge(name = name, size = 30)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        color = palette.text,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOf("Android 安装包", sizeText).filter { it.isNotBlank() }.joinToString(" · "),
                        color = palette.textSub,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.primary)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(text = "安装", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 2) 其余产出文件：紧凑单行列表（徽标 + 名称 + 类型/大小/短路径 + 预览）
        if (otherRows.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.text.copy(alpha = 0.03f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                otherRows.forEach { rel ->
                    val name = rel.substringAfterLast('/')
                    val sizeText = remember(rel, root) {
                        val len = root?.let { r -> runCatching { File(r, rel).length() }.getOrNull() } ?: 0L
                        if (len > 0L) DevWorkspace.sizeLabel(len) else ""
                    }
                    val kindLabel = when (name.substringAfterLast('.', "").lowercase()) {
                        "html", "htm" -> "网页"
                        "md", "txt", "doc", "docx", "pdf" -> "文档"
                        "png", "jpg", "jpeg", "webp", "gif", "svg" -> "图片"
                        "json", "csv", "xlsx", "xls" -> "数据"
                        "java", "kt", "py", "js", "ts", "sh", "c", "cpp" -> "源码"
                        "zip", "tar", "gz" -> "压缩包"
                        else -> "文件"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressableLong(
                                onClick = { onOpenFile(rel) },
                                onLongClick = { actionTarget = rel },
                                shape = RoundedCornerShape(9.dp),
                                scaleDown = 0.985f,
                            )
                            .padding(vertical = 3.dp, horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DevFileBadge(name = name, size = 22)
                        Spacer(Modifier.width(7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                color = palette.text,
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOf(kindLabel, sizeText, shortPath(rel)).filter { it.isNotBlank() }.joinToString(" · "),
                                color = palette.textFaint,
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(text = "预览 ›", color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        if (collapsible) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (expanded) "收起" else "展开全部 ${files.size} 个文件 ⌄",
                color = palette.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { expanded = !expanded }, shape = RoundedCornerShape(8.dp), scaleDown = 0.96f)
                    .padding(vertical = 4.dp),
            )
        }
    }
    // v0.1.61：长按操作面板（分享 / 用其他应用打开）
    actionTarget?.let { rel ->
        val file = root?.let { File(it, rel) }
        if (file != null) {
            val palette2 = MiaoColors.current
            AlertDialog(
                onDismissRequest = { actionTarget = null },
                containerColor = palette2.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text(rel.substringAfterLast('/'), color = palette2.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = { Text(rel, color = palette2.textSub, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                confirmButton = {
                    TextButton(onClick = { shareDeliveredFile(context, file); actionTarget = null }) {
                        Text("分享", color = palette2.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { openDeliveredFileWith(context, file); actionTarget = null }) {
                            Text("用其他应用打开", color = palette2.textSub)
                        }
                        TextButton(onClick = { actionTarget = null }) {
                            Text("取消", color = palette2.textSub)
                        }
                    }
                },
            )
        }
    }
    // v0.1.89：无法安装原因弹窗（可滚动查看 + 一键复制全部原因）
    val issue = localIssue ?: globalIssue
    if (issue != null) {
        var copied by remember(issue.ts) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                localIssue = null
                ApkInstaller.clearIssue()
            },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(issue.title, color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                SelectionContainer {
                    Text(
                        text = issue.detail,
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(issue.detail))
                    copied = true
                }) {
                    Text(if (copied) "已复制 ✓" else "复制内容", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    if (issue.openUnknownSources) {
                        TextButton(onClick = { ApkInstaller.openUnknownSourcesSettings(context) }) {
                            Text("去设置", color = palette.primary)
                        }
                    }
                    TextButton(onClick = {
                        localIssue = null
                        ApkInstaller.clearIssue()
                    }) {
                        Text("关闭", color = palette.textSub)
                    }
                }
            },
        )
    }
}

/** v0.1.61：交付文件经 FileProvider 生成可授权给其他应用的 content:// 地址（按工作区所在位置自动匹配）。 */
private fun deliveredFileUri(context: Context, file: File): android.net.Uri? =
    runCatching {
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

/** 按扩展名推断 MIME；apk 固定用安装包类型，便于直接唤起安装器。 */
private fun deliveredMime(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    return if (ext == "apk") "application/vnd.android.package-archive"
    else android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
}

private fun shareDeliveredFile(context: Context, file: File) {
    val uri = deliveredFileUri(context, file) ?: return
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = deliveredMime(file.name)
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(android.content.Intent.createChooser(intent, "分享文件").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * v0.1.82：点击交付 APK 直接唤起系统安装器。
 * v0.1.88：先校验 APK 可解析（坏包直接说明原因）；有 root / Shizuku 权限时自动静默安装。
 * v0.1.89：无法安装的完整原因用聊天页可复制弹窗展示；APK 交付行点击即安装，不再有额外检测步骤。
 */
private fun installDeliveredFile(
    context: Context,
    file: File,
    onIssue: (ApkInstaller.InstallIssue) -> Unit,
) {
    val ctx = context.applicationContext
    val problem = ApkInstaller.validate(ctx, file)
    if (problem != null) {
        onIssue(ApkInstaller.InstallIssue("无法安装 ${file.name}", problem))
        return
    }
    val backend = ApkInstaller.silentBackend()
    if (backend.isNotBlank()) {
        android.widget.Toast.makeText(ctx, "正在通过 $backend 静默安装…", android.widget.Toast.LENGTH_SHORT).show()
        Thread({
            val r = ApkInstaller.silentInstall(ctx, file)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (r.ok) {
                    android.widget.Toast.makeText(ctx, r.message, android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    // 静默安装失败：回退系统确认安装；若系统路径也失败，则弹窗显示完整原因
                    startSystemApkInstall(ctx, file, onIssue, silentFailure = r.message)
                }
            }
        }, "miao-silent-install").start()
        return
    }
    startSystemApkInstall(ctx, file, onIssue)
}

private fun startSystemApkInstall(
    context: Context,
    file: File,
    onIssue: (ApkInstaller.InstallIssue) -> Unit,
    silentFailure: String = "",
) {
    val ctx = context.applicationContext
    val prefix = if (silentFailure.isNotBlank()) "静默安装失败：$silentFailure\n" else ""
    if (ApkInstaller.needsUnknownSourcesPermission(ctx)) {
        onIssue(
            ApkInstaller.InstallIssue(
                title = "无法安装 ${file.name}",
                detail = prefix + "未允许「安装未知应用」权限。\n请在系统设置 → 应用 → 沐云杪AI → 安装未知应用 中开启后重试；已开启 root/Shizuku 时可直接静默安装。",
                openUnknownSources = true,
            ),
        )
        return
    }
    val result = ApkInstaller.installWithSession(ctx, file)
    if (result.ok) return
    // 回退：部分定制系统 PackageInstaller 会话不可用时，仍用 FileProvider + ACTION_VIEW 拉起系统安装器
    val uri = deliveredFileUri(ctx, file)
    if (uri == null) {
        onIssue(ApkInstaller.InstallIssue("无法安装 ${file.name}", prefix + result.message))
        return
    }
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
        setDataAndType(uri, deliveredMime(file.name))
        clipData = android.content.ClipData.newRawUri("apk", uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { ctx.startActivity(intent) }.isSuccess
    if (!opened) {
        onIssue(
            ApkInstaller.InstallIssue(
                title = "无法安装 ${file.name}",
                detail = prefix + result.message + "\n系统安装器也未成功启动，请确认已允许安装未知应用且系统包安装程序可用。",
                openUnknownSources = true,
            ),
        )
    }
}

private fun openDeliveredFileWith(context: Context, file: File) {
    val uri = deliveredFileUri(context, file) ?: return
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
        setDataAndType(uri, deliveredMime(file.name))
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(intent) }.isSuccess
    if (!opened) android.widget.Toast.makeText(context, "没有可以打开该文件的应用", android.widget.Toast.LENGTH_SHORT).show()
}

/** 轻量替代 BoxWithConstraints：按父宽度 82% 限制气泡最大宽度。 */
@Composable
private fun BoxWithConstraintsCompat(modifier: Modifier = Modifier, content: @Composable (maxBubbleWidth: androidx.compose.ui.unit.Dp) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        content(maxWidth)
    }
}

/** MCP 工具执行结果（role = tool）：紧凑的系统卡片，标题行 + 结果正文。 */
@Composable
private fun ToolResultBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    val lines = message.content.split("\n", limit = 2)
    val header = lines.firstOrNull().orEmpty().ifBlank { "MCP 工具结果" }
    val body = lines.getOrNull(1).orEmpty()
    var open by remember(message.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = { open = !open }, shape = shape, scaleDown = 0.985f)
            .padding(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background((if (message.error) palette.danger else palette.primary).copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Grid,
                    contentDescription = null,
                    tint = if (message.error) palette.danger else palette.primary,
                    modifier = Modifier.size(11.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = header,
                color = if (message.error) palette.danger else palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val rotation by animateFloatAsState(
                targetValue = if (open) 180f else 0f,
                animationSpec = tween(MiaoMotion.QUICK_MS),
                label = "mcpArrow",
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (open) "收起输出" else "展开输出",
                tint = palette.textFaint,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(rotation),
            )
        }
        AnimatedVisibility(
            visible = open && body.isNotBlank(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + expandVertically(
                animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard),
            ),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(tween(MiaoMotion.QUICK_MS)),
        ) {
            Text(
                text = body.trim(),
                color = palette.textSub,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 14,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp, start = 27.dp, end = 2.dp),
            )
        }
    }
}

/**
 * 助手消息一体化卡片（v0.1.51）：
 * - 正文 Markdown 14sp / 行高 21sp，标题 17/15.5/14.5sp，代码 12.25sp，块间距 4dp；
 * - 长代码块默认折叠 8 行，点击展开全部（不把大段源码糊在聊天里）；
 * - 纯思考/工具步骤的中间消息只显示一行紧凑「思考 · 摘要」条，不再出现空卡片或「（空响应）」；
 * - 只有思考链可折叠：默认收起仅一行，点击展开完整思考链与翻译，展开后点击内容即可收回；
 * - 正常回复正文始终完整展示，不再折叠成「展开全文」预览（正文中的长代码块仍可单独展开）；
 * - 交付文件卡片位于回复正文下方，汇总本轮全部产物。
 */
/** v0.1.81：自由选择复制模式提示条（双击正文或长按菜单「选择复制」后显示，拖动文字选择后点系统工具条复制）。 */
@Composable
private fun SelectionModeHint(onExit: () -> Unit, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.primary.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "自由选择模式 · 按住或拖动文字选择后复制",
            color = palette.textSub,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "完成",
            color = palette.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .pressable(onClick = onExit, shape = RoundedCornerShape(999.dp), scaleDown = 0.94f)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun AssistantCard(
    message: ChatMessage,
    showReasoning: Boolean,
    translateThinking: Boolean,
    onTranslate: (String, (String) -> Unit) -> Unit,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null,
    onRetryFailed: (() -> Unit)? = null,
    onSwitchModel: (() -> Unit)? = null,
    selectionActive: Boolean = false,
    onExitSelection: () -> Unit = {},
    reasoningElapsedMs: Long? = null,
    reasoningStartedAtMs: Long? = null,
    reasoningExpanded: Boolean? = null,
    onToggleReasoning: () -> Unit = {},
    /** v0.3.08：仅执行中播放展开/高度过渡动画；非执行态直接静态呈现。 */
    animateTransitions: Boolean = false,
    /** v0.3.15：过程项（仅思考/技能）与结果项（仅正文/交付）分拆渲染，结果独立于步骤常显。 */
    part: MessagePart = MessagePart.FULL,
) {
    val palette = MiaoColors.current
    val showProcessPart = part != MessagePart.CONTENT_ONLY
    val showResultPart = part != MessagePart.REASONING_ONLY
    // v0.5.0：中间正文段只渲染正文（不显示交付文件、报错操作、输入中占位）
    val isIntermediate = part == MessagePart.INTERMEDIATE
    // v0.5.5：报错消息条目（失败助手消息常显且标红，无时间/语音/交付）
    val isErrorNotice = part == MessagePart.ERROR_VISIBLE
    val hasSkill = showProcessPart && !isIntermediate && !isErrorNotice && message.skillName.isNotBlank()
    val hasReasoning = showReasoning && showProcessPart && !isIntermediate && !isErrorNotice && message.reasoning.isNotBlank()
    // v0.1.91：显示层同样清洗开头「朋友」称呼前缀（流式阶段只隐藏不完整前缀，最终内容落盘也已清洗）
    val displayContent = remember(message.content, message.pending) {
        ReplyTextSanitizer.stripLeadingFriendPrefix(message.content, streaming = message.pending)
    }
    val hasContent = showResultPart && displayContent.isNotBlank()
    val hasFiles = showResultPart && !isIntermediate && !isErrorNotice && message.files.isNotEmpty()
    // v0.1.65：出错回复拆分正文与报错段，只有报错段显示红色
    val (bodyText, errorText) = remember(displayContent, message.error) {
        if (!message.error) displayContent to "" else splitAssistantError(displayContent)
    }
    val showError = showResultPart && !isIntermediate && message.error
    val canTyping = showResultPart && !isIntermediate && !isErrorNotice && message.pending
    // v0.5.5：失败自检诊断（AI 自检原因，界面直接展示，反馈时随复制一起带走）
    val chatDiagnosis = remember(message.id, errorText, bodyText, message.error) {
        if (message.error) ToolFailureDiagnosis.diagnose("chat", errorText.ifBlank { bodyText }, finalized = true) else null
    }

    // 完全没有可显示内容的中间占位消息：不渲染空卡片
    if (!hasContent && !hasSkill && !hasReasoning && !hasFiles && !canTyping && !showError) return

    // 思考是否仍在流式进行（还没开始输出正文）
    // v0.5.5（修复思考时间不动）：REASONING_ONLY 进程条目的 showResultPart=false → 旧 canTyping 恒 false，
    // 导致 active=false、思考计时不启动（永远停在 0.0 秒）。改为只取决于消息是否仍 pending 且尚无正文。
    val thinkingActive = !isIntermediate && !isErrorNotice && message.pending && displayContent.isBlank()

    // 已有思考内容在流式展示时，不再额外显示「思考中，正在准备回复…」占位行（避免重复占高）
    val showTyping = canTyping && bodyText.isBlank() && !hasReasoning
    val showBody = hasContent || showTyping || showError
    // v0.1.26：取消 AI 输出对话的外框（参考 dsh-Go 助手消息无框裸排，整行铺满无边框/底色卡片）
    // v0.5.0（展开卡顿优化）：去掉根容器 animateContentSize —— 流式 70ms 刷新 / 思考条展开时它会不断重启
    // 高度动画、逐帧重排整条消息（含数百行 Markdown），是展开/流式掉帧的主要来源。改为高度直接变化。
    Column(
        modifier = modifier.fillMaxWidth(),
        // v0.3.09：思考条/正文/交付卡之间间距 4dp→2dp，新旧输出衔接更紧凑
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (hasSkill) {
            Box(modifier = Modifier.fillMaxWidth()) {
                SkillUsedRow(name = message.skillName)
            }
        }
        if (hasReasoning) {
            ReasoningStrip(
                text = message.reasoning,
                active = thinkingActive,
                streaming = message.pending,
                translateEnabled = translateThinking,
                onTranslate = onTranslate,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
                elapsedMs = reasoningElapsedMs,
                liveStartedAtMs = reasoningStartedAtMs,
                expandedOverride = reasoningExpanded,
                onToggleExpanded = onToggleReasoning,
                animateTransitions = animateTransitions,
            )
        }
        // v0.5.1：正文区直接渲染（去掉高度展开动画）——流式输出/思考转正文时逐帧重排是卡顿来源之一
        if (showBody) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                showTyping -> Row(verticalAlignment = Alignment.CenterVertically) {
                    TypingDots()
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "思考中，正在准备回复…",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                bodyText.isNotBlank() -> {
                    // 正常输出结果始终完整展示（只有上方思考链可收缩），不再截断为「展开全文」预览；
                    // v0.1.81：默认不包裹 SelectionContainer（长按留给操作菜单），快速双击或菜单「选择复制」后才开启自由选择
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (selectionActive) {
                            SelectionContainer {
                                AssistantMarkdownText(
                                    text = bodyText,
                                    error = message.error && errorText.isBlank(),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            AssistantMarkdownText(
                                text = bodyText,
                                error = message.error && errorText.isBlank(),
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (selectionActive) {
                        Spacer(Modifier.height(4.dp))
                        SelectionModeHint(onExit = onExitSelection)
                    }
                }
                errorText.isNotBlank() -> Unit
                else -> Text(
                    text = displayContent.ifBlank { "（空响应）" },
                    color = if (message.error) palette.danger else palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            if (errorText.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                AssistantMarkdownText(
                    text = errorText,
                    error = true,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // v0.5.5：AI 自检诊断行（红色会话里直接给出原因与建议，用户反馈可一键复制）
            // v0.6.0：流式请求失败（无 errorText 分段）与未完整生成也展示自检归属/类别说明；终止摘要/已含自检块消息不重复生成
            if (chatDiagnosis != null &&
                !displayContent.contains("【任务终止摘要】") &&
                !displayContent.contains("【AI 自检 · 失败原因】") &&
                (errorText.isNotBlank() || bodyText.startsWith("请求失败") ||
                    bodyText.startsWith("（本轮回复未完整") || bodyText.startsWith("（生成未完整") ||
                    bodyText.startsWith("（本轮任务未完成") || bodyText.startsWith("（执行异常中断"))
            ) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "AI 自检 · ${chatDiagnosis.originLabel()}｜${chatDiagnosis.errorClass}\n" +
                        "${chatDiagnosis.classExplanation()}\n建议：${chatDiagnosis.suggestion}",
                    color = palette.danger.copy(alpha = 0.85f),
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            }
        }
        if (showError && !message.pending) {
            Spacer(Modifier.height(2.dp))
            ErrorLogCopyPill(
                id = message.id,
                logText = errorText.ifBlank { bodyText },
                diagnosis = chatDiagnosis,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
        // v0.4.0：中断/失败时在中断位置给出真实可用操作：继续 / 重新对话 / 复制错误（空按钮不再出现）
        if (showError && !message.pending) {
            val clipboard = LocalClipboardManager.current
            val actionScope = rememberCoroutineScope()
            var copiedErr by remember(message.id) { mutableStateOf(false) }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onContinue != null) {
                    ErrorActionChip(text = "继续", icon = MiaoIcons.ArrowUp, tint = palette.primary, onClick = onContinue)
                }
                if (onRetryFailed != null) {
                    ErrorActionChip(text = "重试", icon = Icons.Rounded.Refresh, tint = palette.primary, onClick = onRetryFailed)
                }
                if (onSwitchModel != null) {
                    ErrorActionChip(text = "切换模型", icon = MiaoIcons.Layers, tint = palette.primary, onClick = onSwitchModel)
                }
                if (onRetry != null) {
                    ErrorActionChip(text = "重新对话", icon = Icons.Rounded.Refresh, tint = palette.primary, onClick = onRetry)
                }
                if (errorText.isNotBlank() || bodyText.isNotBlank()) {
                    ErrorActionChip(
                        text = if (copiedErr) "已复制" else "复制错误",
                        icon = MiaoIcons.Copy,
                        tint = if (copiedErr) palette.success else palette.textSub,
                        onClick = {
                            val baseErr = errorText.ifBlank { bodyText }
                            val withDiag = if (chatDiagnosis != null && !baseErr.contains("【AI 自检")) {
                                baseErr + "\n\n" + chatDiagnosis.block()
                            } else baseErr
                            clipboard.setText(AnnotatedString(withDiag))
                            copiedErr = true
                            actionScope.launch {
                                delay(1500L)
                                copiedErr = false
                            }
                        },
                    )
                }
            }
        }
        // 交付文件卡片统一显示在 AI 回复正文下方（本轮全部产物汇总）
        if (hasFiles) {
            DeliveredFilesCard(files = message.files, onOpenFile = onOpenFile)
        }
    }
}

@Composable
private fun FixActionChip(
    text: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .pressable(onClick = onClick, shape = RoundedCornerShape(999.dp), scaleDown = 0.95f)
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.10f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, color = tint, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ErrorActionChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .pressable(onClick = onClick, shape = RoundedCornerShape(999.dp), scaleDown = 0.95f)
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.10f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(text = text, color = tint, fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 把工具消息上的交付文件迁移到紧随其后的 AI 回复下方显示（兼容旧会话）。 */
private fun attachDeliveredFilesToReply(messages: List<ChatMessage>): List<ChatMessage> {
    if (messages.none { it.role == "tool" && it.files.isNotEmpty() }) return messages
    val pending = mutableListOf<String>()
    val out = ArrayList<ChatMessage>(messages.size)
    fun merge(vararg lists: List<String>): List<String> {
        val set = LinkedHashSet<String>()
        lists.forEach { set.addAll(it) }
        return set.toList()
    }
    for (m in messages) {
        when (m.role) {
            "tool" -> if (m.files.isNotEmpty()) {
                pending.addAll(m.files)
                out.add(m.copy(files = emptyList()))
            } else out.add(m)
            "assistant" -> {
                if (pending.isNotEmpty()) {
                    out.add(m.copy(files = merge(m.files, pending)))
                    pending.clear()
                } else out.add(m)
            }
            else -> out.add(m)
        }
    }
    if (pending.isNotEmpty() && out.isNotEmpty()) {
        val last = out.last()
        out[out.lastIndex] = last.copy(files = merge(last.files, pending))
    }
    return out
}

/**
 * 思考区（嵌在 [AssistantCard] 顶部）：淡主色底，默认收起显示摘要，点击展开完整思考过程并可选翻译。
 * 与回复正文同卡但底色/字号/字色不同，形成「一体但可区分」的层次。
 */
/** 流式思考实时窗口行数（恒高三行，文字从底部平滑走进，写满一行继续上滑）。 */
private const val REASONING_WINDOW_LINES = 3

/**
 * 流式思考实时窗口（v0.1.54 重写，参考视频/Aiqyll 的思考链上移效果）：
 * - 渲染完整思考文本（只追加不截断前缀），保证每次更新只会在底部新增行、上方已显示内容布局完全不变；
 * - 窗口高度恒为三行并裁剪，文字高度超过窗口后通过 graphcisLayer 的 translationY 连续向上平移，
 *   新行先在底部出现再平滑上移，不会因为替换 tail 前缀导致重排跳动/抽搐；
 * - 上下边缘做渐隐遮罩，观感与视频里的「文字从底部浮出、顶部淡出」一致；
 * - 50ms 节流刷新文本 + 180ms 线性动画，每帧只更新图层偏移，不重排整段文本。
 */
@Composable
private fun ReasoningTickerWindow(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val density = LocalDensity.current
    val fontSize = 11.sp
    val lineHeight = 16.sp
    val windowPx = with(density) { (lineHeight.value * REASONING_WINDOW_LINES).sp.roundToPx() }
    val latestText = rememberUpdatedState(text)
    var shown by remember { mutableStateOf(text) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(48L)
            val next = latestText.value
            if (next != shown) shown = next
        }
    }
    var textHeightPx by remember { mutableIntStateOf(0) }
    val shift by animateFloatAsState(
        targetValue = (textHeightPx - windowPx).coerceAtLeast(0).toFloat(),
        animationSpec = tween(durationMillis = 180, easing = LinearEasing),
        label = "reasoningTickerShift",
    )
    // 上下渐隐遮罩 + 固定三行裁剪窗口；文字只追加不替换前缀，保证上滑过程无重排跳动
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(with(density) { windowPx.toDp() })
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (textHeightPx > windowPx) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.16f to Color.Black,
                            0.86f to Color.Black,
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Text(
                    text = shown,
                    color = palette.textSub,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    onTextLayout = { result ->
                        val h = result.size.height
                        if (h != textHeightPx) textHeightPx = h
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationY = -shift },
                )
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val placeable = measurables.first().measure(
                Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = Constraints.Infinity),
            )
            layout(width, windowPx) {
                placeable.place(0, 0)
            }
        }
    }
}

/** 折叠行预览要剥掉的 Markdown 记号（参考 Aiqyll reasoningPreviewLine）。 */
private val REASONING_PREVIEW_MARKERS = charArrayOf(' ', '\t', '#', '*', '-', '>', '`', '+')

/** 思考折叠行的一行预览：进行中取最后一行随写随滚，结束后取第一行固定摘要。 */
private fun reasoningPreviewLine(raw: String, live: Boolean): String {
    val line = if (live) {
        var end = raw.length
        while (end > 0 && raw[end - 1].isWhitespace()) end--
        var start = end
        while (start > 0 && raw[start - 1] != '\n') start--
        raw.substring(start, end)
    } else {
        raw.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    }
    return line.trim(*REASONING_PREVIEW_MARKERS).replace("**", "").trim()
}

/**
 * 思考过程折叠行（参考 dsh-Go ThinkingPill + Aiqyll ReasoningBubble）：
 * - 思考进行中自动展开固定三行实时窗口（文字上滑，布局高度不变防抖）；
 * - 思考结束后自动收回收起态，只显示「思考 · 首行摘要」一行；
 * - 点击可手动展开/收起，展开态用次级 Markdown 排版完整思考内容并支持翻译。
 */
@Composable
private fun ReasoningStrip(
    text: String,
    active: Boolean = false,
    streaming: Boolean = false,
    translateEnabled: Boolean = false,
    onTranslate: ((String, (String) -> Unit) -> Unit)? = null,
    modifier: Modifier = Modifier,
    elapsedMs: Long? = null,
    expandedOverride: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
    /** v0.3.08：仅执行中播放展开动画；非执行态直接静态呈现。 */
    animateTransitions: Boolean = false,
    /** v0.5.4：思考进行中起始时间（0.1 秒平滑计时）。 */
    liveStartedAtMs: Long? = null,
) {
    val palette = MiaoColors.current
    // v0.1.90：思考过程支持点击展开/收起；展开后始终展示完整思考链（进行中也可展开看全文），不再只停留在三行摘要
    // v0.3.04（EX-01）：展开态可接入 ViewModel 覆盖表（exec_overrides_v1）跨重组/旋转/重启持久化
    var expandedLocal by remember { mutableStateOf(false) }
    val expanded = expandedOverride ?: expandedLocal
    var userToggled by remember { mutableStateOf(false) }
    var translated by remember(text) { mutableStateOf("") }
    var translating by remember { mutableStateOf(false) }
    val clean = remember(text) { text.trim() }
    // 思考中不计算折叠摘要（标签固定为「思考中」），减少每个 token 的字符串扫描
    val snippet = if (active) "" else remember(clean) { reasoningPreviewLine(clean, false) }.take(30)
    // 一轮结束（streaming true→false）时：用户没手动展开过则自动收成一行动态摘要；用户主动展开则保留阅读
    var wasStreaming by remember { mutableStateOf(streaming) }
    LaunchedEffect(streaming) {
        // 用户未手动切换且无持久化覆盖时，一轮结束自动收起；有覆盖时尊重用户选择
        if (wasStreaming && !streaming && !userToggled && expandedOverride == null) expandedLocal = false
        wasStreaming = streaming
    }
    val showTicker = active && !expanded
    val showFull = expanded
    val showBody = showTicker || showFull
    // v0.5.0（用户要求）：展开思考过程不再播放展开动画，直接展开（完整 Markdown 一次性渲染），
    // 消除展开逐帧重排导致的卡顿；展开/收起本身即时生效。
    fun toggle() {
        userToggled = true
        if (onToggleExpanded != null) onToggleExpanded() else expandedLocal = !expandedLocal
    }
    // v0.5.4：思考进行中 0.1 秒平滑计时（不再 1 秒一跳）；完成后仍显示固定总耗时
    // v0.5.5：进行中但拿不到起始时间时显示「思考中」，不再误显示静态 0.0 秒
    val liveElapsedMs = if (active && liveStartedAtMs != null) rememberSmoothElapsed(liveStartedAtMs, true) else 0L
    val elapsedLabel = if (active) {
        if (liveStartedAtMs != null) "思考 ${"%.1f".format(liveElapsedMs / 1000.0)} 秒" else null
    } else {
        elapsedMs?.let { "思考 ${"%.1f".format(it / 1000.0)} 秒" }
    }
    val label = when {
        active && expanded -> (elapsedLabel?.let { "$it · 完整思考链" } ?: "思考中 · 完整思考链")
        active -> (elapsedLabel ?: "思考中")
        expanded -> (elapsedLabel?.let { "$it · 完整思考链" } ?: "思考 · 完整思考链")
        else -> (elapsedLabel?.let { "$it · $snippet" } ?: ("思考 · " + snippet + if (snippet.length >= 30) "…" else ""))
    }
    // 进行中呼吸透明度：在 graphicsLayer 绘制阶段读取动画值，避免 60fps 重组整个思考行
    val labelPulse: State<Float>? = if (active && !expanded) {
        val transition = rememberInfiniteTransition(label = "thinkPulse")
        transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
            label = "thinkPulseAlpha",
        )
    } else null
    // v0.1.27：思考区去除边框/底色卡片，仅保留裸排思考行
    // v0.4.8（动效优化）：去掉外层 animateContentSize，仅保留内部 AnimatedVisibility 单次高度动画，
    // 避免双层布局动画叠加导致展开/收起时反复重排卡顿。
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { toggle() },
            )
            .semantics {
                contentDescription = if (expanded) "收起思考过程" else "展开完整思考过程"
            }
            .padding(horizontal = 2.dp, vertical = 0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(10.dp),
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = if (active) palette.primary else palette.textSub,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = labelPulse?.value ?: 1f },
            )
            Spacer(Modifier.width(6.dp))
            // 明确的展开/收起文字提示（配合右侧箭头，点击整行即可切换）
            Text(
                text = if (expanded) "收起" else "展开",
                color = if (active || expanded) palette.primary else palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(1.dp))
            // v0.5.0：箭头直接翻转，不做旋转动画（展开本身已无动画，保持同样即时反馈）
            val rotation = if (showBody) 180f else 0f
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (showBody) "收起思考过程" else "展开思考过程",
                tint = if (expanded) palette.primary else palette.textFaint,
                modifier = Modifier
                    .size(15.dp)
                    .rotate(rotation),
            )
        }
        // v0.5.0：直接展开/收起（无高度动画），用户要求「减少动画显示、直接展开」
        if (showBody) {
            // v0.3.09：思考内容改为「浅色主题色思考面板」—— 左侧主题色竖条 + 浅主题色底 + 「思考过程 · 推理」标签，
            // 与深色 `</>` 等宽代码卡片形成强烈对比：浅色面板=思考，深色卡片=代码，一眼可辨。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp, start = 25.dp, end = 2.dp, bottom = 1.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.primary.copy(alpha = 0.065f))
                    .border(1.dp, palette.primary.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .drawBehind {
                        drawRect(
                            color = palette.primary.copy(alpha = 0.58f),
                            topLeft = Offset.Zero,
                            size = size.copy(width = 2.6.dp.toPx()),
                        )
                    }
                    .then(
                        if (!active) Modifier.pressable(
                            onClick = { toggle() },
                            shape = RoundedCornerShape(12.dp),
                            scaleDown = 1f,
                        ) else Modifier,
                    )
                    .padding(start = 10.dp, end = 9.dp, top = 5.dp, bottom = 5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // 思考过程标签行（明确标识：这一块是推理过程，不是代码）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        Text(
                            text = if (active) "思考中 · 推理过程" else "思考过程 · 推理",
                            color = palette.primary,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(palette.primary.copy(alpha = 0.12f)))
                }
                if (active && expanded) {
                    // 思考进行中手动展开：展示完整思考链全文（实时追加），而不是三行滚动窗口
                    Text(
                        text = clean.ifBlank { text },
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (active) {
                    // 流式思考折叠态：固定 3 行实时窗口，平滑上滑露出最新文字，布局高度不变（防抽搐）
                    ReasoningTickerWindow(text = text)
                } else {
                    // 展开全文：完整思考链用次级 Markdown 紧凑渲染（不截断内容）；直接展开无过渡动画
                    AssistantMarkdownText(
                        text = clean,
                        secondary = true,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (translateEnabled && onTranslate != null) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = when {
                            translating -> "翻译中…"
                            translated.isNotBlank() -> "重新翻译"
                            else -> "翻译"
                        },
                        color = palette.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .pressable(
                                onClick = {
                                    if (!translating && onTranslate != null) {
                                        translating = true
                                        onTranslate(clean) { result ->
                                            translating = false
                                            if (result.isNotBlank()) translated = result
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                scaleDown = 0.93f,
                            )
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                    if (translated.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "【译文】$translated",
                            color = palette.text,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
                if (!active) {
                    Spacer(Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "完整思考链 · ${clean.length} 字",
                            color = palette.textFaint,
                            fontSize = 9.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "点击内容收起 ︿",
                            color = palette.textFaint,
                            fontSize = 9.5.sp,
                        )
                    }
                } else if (expanded) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "完整思考链实时更新 · 点击收起 ︿",
                        color = palette.textFaint,
                        fontSize = 9.5.sp,
                    )
                } else {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "点击展开完整思考链 · ${clean.length} 字",
                        color = palette.primary.copy(alpha = 0.78f),
                        fontSize = 9.5.sp,
                    )
                }
            }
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

/** v0.3.08：执行中输出条目从右向左插入（右侧滑入 + 淡入）；非执行态不播放任何动画、直接静态呈现。 */
/** v0.4.9：展开工具组底部操作条 —— 显示已展示/总条数，支持「显示全部 / 仅看最近」与一键「收起列表」。 */
@Composable
private fun ToolGroupFooterRow(
    footer: ExecItem.GroupFooter,
    onToggleAll: () -> Unit,
    onCollapse: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp, start = 26.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (footer.hidden > 0) "已显示最近 ${footer.shown} / 共 ${footer.total} 次调用" else "共 ${footer.total} 次调用",
            color = palette.textFaint,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.weight(1f),
        )
        if (footer.hidden > 0 || footer.allExpanded) {
            Text(
                text = if (footer.allExpanded) "仅看最近" else "显示全部",
                color = palette.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .pressable(onClick = onToggleAll, shape = RoundedCornerShape(8.dp), scaleDown = 0.95f)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = "收起列表",
            color = palette.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .pressable(onClick = onCollapse, shape = RoundedCornerShape(8.dp), scaleDown = 0.95f)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ExecItemEnter(
    animate: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!animate) {
        Box(modifier = modifier.fillMaxWidth()) { content() }
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enterAlpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(320, easing = MiaoMotion.Emphasized),
        label = "execItemEnterAlpha",
    )
    val enterShiftX by animateDpAsState(
        targetValue = if (shown) 0.dp else 56.dp,
        animationSpec = tween(340, easing = MiaoMotion.Emphasized),
        label = "execItemEnterShiftX",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = enterAlpha
                translationX = enterShiftX.toPx() // 从右侧插入向左归位
            },
    ) {
        content()
    }
}

/** 流式生成状态条（v0.1.77：只显示阶段 + 用时；立即读/排队读取按钮移到待发送条右侧）。 */
@Composable
private fun StreamingStatusPill(
    state: MiaoUiState,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
    /** v0.5.1：用于显示阶段（工具调用中/等待结果/压缩上下文/网络重连）与最近动作摘要。 */
    execState: ExecutionUiState? = null,
) {
    val palette = MiaoColors.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        // v0.5.4：100ms 刷新一次 → 计时按 0.1 秒平滑跳动（原 1 秒一跳）
        while (true) {
            delay(100L)
            now = System.currentTimeMillis()
        }
    }
    val started = if (preview) now - 12_000L else (state.taskStartedAt.takeIf { it > 0L } ?: now)
    val elapsedTenths = ((now - started) / 100L).coerceAtLeast(0L)
    val latest = state.currentConversation?.messages?.lastOrNull()
    // v0.5.1（持续有进度感）：阶段按执行状态细分，避免长时间只有「思考中」看起来像卡住
    val runningTool = if (preview) null else execState?.tools?.values?.lastOrNull { it.status == ToolCallStatus.RUNNING }
    val retrying = if (preview) false else execState?.transients?.any { it is TransientStatus.Retrying } == true
    val compacting = if (preview) false else execState?.transients?.any { it is TransientStatus.Compaction } == true
    val actualPhase = when {
        preview -> ""
        state.promptOptimizing -> "优化提示词中"
        compacting -> "压缩上下文"
        retrying -> "网络重连"
        runningTool != null -> "工具调用中"
        latest?.role == "tool" && latest.pending -> "等待结果"
        latest?.role == "assistant" && latest.pending && latest.content.isBlank() -> "思考中"
        latest?.pending == true -> "生成中"
        else -> "思考中"
    }
    val transition = rememberInfiniteTransition(label = "streamPill")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "streamDot",
    )
    val shape = RoundedCornerShape(999.dp)
    val actionText = if (preview) "" else runningTool?.let { t ->
        "正在执行：" + t.actionLabel.ifBlank { t.toolName }.take(18)
    }.orEmpty()
    val summaryText = if (preview) "" else listOf(actionText, state.liveSummary.trim())
        .filter { it.isNotBlank() }.joinToString(" · ")
    val phaseTitle = when {
        preview -> "思考中"
        actualPhase.isNotBlank() -> actualPhase
        else -> "思考中"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadowTint(0.14f),
                spotColor = palette.shadowTint(0.10f),
            )
            .clip(shape)
            .glassSurface(
                shape = shape,
                palette = palette,
                fill = (if (palette.isDark) Color(0xFF1C1C1F) else Color.White).copy(alpha = 0.94f),
                borderColor = palette.hairline,
            )
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiaoIcons.Spark,
            contentDescription = null,
            tint = palette.primary.copy(alpha = dotAlpha),
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(6.dp))
        // v0.3.06：左侧 = 思考内容（阶段） + 调用工具情况（进度总结） + 已思考时间
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = phaseTitle,
                    color = palette.text,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "已用时 %02d:%04.1f".format(elapsedTenths / 600, (elapsedTenths % 600) / 10.0),
                    color = palette.textSub,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            if (summaryText.isNotBlank()) {
                Text(
                    text = summaryText,
                    color = palette.textSub,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        // v0.3.06：右侧 = 余额水滴按钮（点击在剩余余额 ↔ 已消耗之间切换，再点恢复）
        DropletBalanceButton(
            state = state,
            preview = preview,
        )
    }
}

/**
 * v0.1.65：任务进行中刚发送的内容回显（位于输入框上方）。
 * v0.1.77：左侧只留状态短签 + 正文；操作按钮统一放右侧——立即读（排队项立刻插话）、重新编辑（放回输入框）、取消（丢弃）。
 */
@Composable
private fun PendingSendsStrip(
    sends: List<PendingSend>,
    onReadNow: (PendingSend) -> Unit,
    onReedit: (PendingSend) -> Unit,
    onCancel: (PendingSend) -> Unit,
    modifier: Modifier = Modifier,
    /** v0.2.00：当前会话正在执行时才可「立即读」；其他会话执行中排队的消息只显示等待发送。 */
    allowReadNow: Boolean = true,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    val shown = sends.takeLast(3)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.08f))
            .border(1.dp, palette.primary.copy(alpha = 0.22f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        shown.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !item.queued -> "立即读"
                            allowReadNow -> "排队读取"
                            else -> "等待发送"
                        },
                        color = if (item.queued) palette.textSub else palette.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (item.queued) palette.text.copy(alpha = 0.06f) else palette.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.text,
                        color = palette.text,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (item.queued && allowReadNow) {
                    PendingActionButton(text = "立即读", tint = palette.primary, onClick = { onReadNow(item) })
                    Spacer(Modifier.width(4.dp))
                }
                PendingActionButton(text = "重新编辑", tint = palette.textSub, onClick = { onReedit(item) })
                Spacer(Modifier.width(4.dp))
                PendingActionButton(text = "取消", tint = palette.danger, onClick = { onCancel(item) })
            }
        }
        if (sends.size > shown.size) {
            Text(
                text = "还有 ${sends.size - shown.size} 条待处理…",
                color = palette.textFaint,
                fontSize = 9.5.sp,
            )
        }
    }
}

/** 待发送条右侧小操作按钮（28dp 高触控、语义色文字 + 细描边，参考 ui-ux-pro-max 触控规范）。 */
@Composable
private fun PendingActionButton(text: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .height(28.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.93f)
            .clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.28f), shape)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = tint, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Composer(
    state: MiaoUiState,
    inputState: State<String>,
    attachments: List<PendingAttachment>,
    onRemoveAttachment: (Long) -> Unit,
    onClearAttachments: () -> Unit = {},
    onRemoveAttachments: (Set<Long>) -> Unit = {},
    attachmentBusy: String? = null,
    /** v0.4.6：附件读取失败项（展示「N 项读取失败 · 点击重试」）。 */
    attachmentFailed: AttachmentRetry? = null,
    references: List<ChatReference>,
    onRemoveReference: (Long) -> Unit,
    quoted: QuotedMessage?,
    onRemoveQuote: () -> Unit,
    activeSkillName: String?,
    onSkill: () -> Unit,
    onRemoveSkill: () -> Unit,
    onInputChange: (String) -> Unit,
    onAttach: () -> Unit,
    onOptimize: () -> Unit,
    onOptimizeLong: (() -> Unit)? = null,
    promptCanRevert: Boolean = false,
    onRevertPrompt: () -> Unit = {},
    onSend: () -> Unit,
    onStop: () -> Unit,
    onExpand: () -> Unit,
    askMode: String,
    onAskModeChange: (String) -> Unit,
    showProjectBind: Boolean = false,
    projectLabel: String = "",
    onProjectClick: () -> Unit = {},
) {
    val palette = MiaoColors.current
    val input = inputState.value
    // v0.2.00：输入区执行态按当前会话判断；后台其他会话执行中时新会话仍显示正常发送键
    val streaming = state.isCurrentConversationStreaming()
    val hasText = input.isNotBlank()
    val showExpand = input.length >= FULLSCREEN_INPUT_THRESHOLD
    val optimizing = state.promptOptimizing
    val textStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = palette.text)
    val shape = RoundedCornerShape(20.dp)
    // v0.6.0：输入区最多 6 行（随字体缩放自适应），超出后在输入框内部滚动；布局固定高度流，绝不遮挡下方发送/操作按钮
    val maxInputHeight = with(androidx.compose.ui.platform.LocalDensity.current) { 21.sp.toDp() * 6 }
    // v0.4.3：附件队列管理（多选批量移除）
    var attachManage by remember { mutableStateOf(false) }
    var attachSelected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val attachIds = attachments.map { it.id }.toSet()
    val attachValidSelected = attachSelected.intersect(attachIds)
    LaunchedEffect(attachManage, attachIds) {
        if (!attachManage) attachSelected = emptySet()
        else if (attachSelected.any { it !in attachIds }) attachSelected = attachSelected.intersect(attachIds)
    }
    // 输入内容/附件/引用时输入框改为不透明，避免透过输入框看到背后消息文字
    val hasDraft = input.isNotBlank() || attachments.isNotEmpty() || references.isNotEmpty()
    val composerBgAlpha by animateFloatAsState(
        targetValue = if (hasDraft) 1f else 0.76f,
        animationSpec = tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard),
        label = "composerBg",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .tourAnchor("chat.composer")
                // 视频同款 Aiqyll 输入框：圆角 20dp、无可视投影、仅 1dp 细描边，
                // 无输入时 surface 76% 半透明透出背后内容；输入内容/附件/引用时变不透明，防背后文字干扰
                // v0.6.0：玻璃液态模式下由 glassSurface 统一渲染半透明液态渐变 + 高光描边
                .clip(shape)
                .glassSurface(
                    shape = shape,
                    palette = palette,
                    fill = (if (palette.isDark) Color(0xFF1C1C1F) else Color.White).copy(
                        alpha = if (palette.glassLiquid) (if (hasDraft) 0.90f else 0.78f) else composerBgAlpha,
                    ),
                    borderColor = palette.hairline,
                )
                .padding(horizontal = 16.dp)
                .padding(top = 9.dp, bottom = 6.dp),
                // v0.6.0：移除 animateContentSize —— 旧实现高度动画滞后于 EditText 实际测量，
                // 输入多行时文字会短暂溢出到下方操作栏遮挡发送键；改为固定高度流式布局，高度即时生效。
        ) {
            // 主动引用的技能（Skills）：显示在输入区上方可移除
            if (!activeSkillName.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkillRefChip(name = activeSkillName, onRemove = onRemoveSkill)
                }
            }
            // 引用文件和对话（@ 引用）：显示在输入区上方可移除
            if (references.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    references.forEach { ref ->
                        ReferenceChip(ref = ref, onRemove = { onRemoveReference(ref.id) })
                    }
                }
            }
            // 长按消息引用草稿：显示在输入区上方可移除
            if (quoted != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuotedChip(quoted = quoted, onRemove = onRemoveQuote)
                }
            }
            // v0.4.5：附件读取进度提示；v0.4.6：读取失败项显示可点击重试
            if (!attachmentBusy.isNullOrBlank() || (attachmentFailed != null && attachmentFailed.label.isNotBlank())) {
                Row(
                    modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!attachmentBusy.isNullOrBlank()) {
                        Text(
                            text = attachmentBusy,
                            color = palette.textSub,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    if (attachmentFailed != null && attachmentBusy.isNullOrBlank()) {
                        Text(
                            text = "${attachmentFailed.label} · 点击重试",
                            color = palette.warning,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { attachmentFailed.retry() }
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            // 附件预览：图片直接显示图片内容（不带文字）；文件显示格式徽标 + 文件名
            if (attachments.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    if (attachments.size > 1 || attachManage) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val totalBytes = attachments.sumOf { it.bytes }
                            Text(
                                text = if (attachManage) "已选 ${attachValidSelected.size}/${attachments.size} 项" else "已选 ${attachments.size} 项" +
                                    if (totalBytes > 0) " · ${formatFileSize(totalBytes)}" else "",
                                color = palette.textSub,
                                fontSize = 10.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (attachManage) {
                                val allSelected = attachments.isNotEmpty() && attachValidSelected.size == attachments.size
                                Text(
                                    text = if (allSelected) "取消全选" else "全选",
                                    color = palette.textSub,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            attachSelected = if (allSelected) emptySet() else attachIds
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                                Text(
                                    text = "移除 ${attachValidSelected.size}",
                                    color = if (attachValidSelected.isNotEmpty()) palette.danger else palette.textFaint,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(enabled = attachValidSelected.isNotEmpty()) {
                                            if (attachValidSelected.isNotEmpty()) {
                                                onRemoveAttachments(attachValidSelected)
                                                attachSelected = emptySet()
                                                if (attachments.size == attachValidSelected.size) attachManage = false
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (attachments.size > 1) {
                                Text(
                                    text = if (attachManage) "完成" else "管理",
                                    color = palette.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            attachManage = !attachManage
                                            attachSelected = emptySet()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (!attachManage) {
                                Text(
                                    text = "清空",
                                    color = palette.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(onClick = onClearAttachments)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        attachments.forEach { att ->
                            AttachmentChip(
                                att = att,
                                onRemove = { onRemoveAttachment(att.id) },
                                selectable = attachManage,
                                selected = att.id in attachValidSelected,
                                onToggleSelect = {
                                    attachSelected = if (att.id in attachValidSelected) {
                                        attachValidSelected - att.id
                                    } else {
                                        attachValidSelected + att.id
                                    }
                                },
                            )
                        }
                    }
                }
            }
            // v0.1.97：项目绑定按钮仅在全新会话显示，放在输入框内右上角独立一行（参与布局流，不覆盖占位/输入文字）；
            // 已有对话内容后按钮消失，可在侧栏长按会话修改绑定。
            if (showProjectBind) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val chipShape = RoundedCornerShape(999.dp)
                    Row(
                        modifier = Modifier
                            .height(26.dp)
                            .pressable(onClick = onProjectClick, shape = chipShape, scaleDown = 0.93f)
                            .clip(chipShape)
                            .background(palette.primary.copy(alpha = 0.10f))
                            .border(1.dp, palette.primary.copy(alpha = 0.24f), chipShape)
                            .padding(horizontal = 9.dp)
                            .semantics { contentDescription = "绑定项目目录" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MiaoIcons.Folder,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = projectLabel.ifBlank { "绑定项目" }.take(12),
                            color = palette.primary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 128.dp),
                        )
                    }
                }
            }
            // 上排：透明文本输入区（v0.1.95：改用 Android EditText 承载，importantForAutofill=NO +
            // 长按触发本地语音识别并消费事件，彻底规避 OPPO/真我 ColorOS 长按弹出「自动填充」选词浮层）
            val latestOnInputChange by rememberUpdatedState(onInputChange)
            val editRef = remember { mutableStateOf<android.widget.EditText?>(null) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp, max = maxInputHeight + 4.dp)
                    .clipToBounds()
                    .padding(top = 4.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                androidx.compose.ui.viewinterop.AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        android.widget.EditText(ctx).apply {
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setPadding(0, 0, 0, 0)
                            includeFontPadding = false
                            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                            maxLines = 6
                            minLines = 1
                            setSingleLine(false)
                            // v0.6.0：内容超过 6 行时输入框内部纵向滚动（含滚动条/过度滚动），避免文字溢出遮挡按钮
                            setHorizontallyScrolling(false)
                            isVerticalScrollBarEnabled = true
                            scrollBarStyle = android.view.View.SCROLLBARS_INSIDE_INSET
                            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS
                            isScrollContainer = true
                            setGravity(android.view.Gravity.TOP or android.view.Gravity.START)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                            setLineSpacing(0f, 1.12f)
                            setTextColor(palette.text.toArgb())
                            setHintTextColor(palette.textSub.toArgb())
                            hint = "输入消息，与 AI 对话…"
                            // 关键：禁用系统自动填充，避免长按光标/选词时弹出「自动填充」浮层
                            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
                            // v0.3.12：移除长按输入框语音输入功能，长按恢复系统默认的光标/选词行为
                            addTextChangedListener(object : android.text.TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                                override fun afterTextChanged(s: android.text.Editable?) {
                                    val t = s?.toString().orEmpty()
                                    if (t != inputState.value) latestOnInputChange(t)
                                }
                            })
                            editRef.value = this
                        }
                    },
                    update = { et ->
                        val wanted = inputState.value
                        if (et.text.toString() != wanted) {
                            et.setText(wanted)
                            et.setSelection(wanted.length)
                        }
                        et.setTextColor(palette.text.toArgb())
                        et.setHintTextColor(palette.textSub.toArgb())
                        et.highlightColor = palette.primary.copy(alpha = 0.24f).toArgb()
                        et.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
                        runCatching {
                            if (android.os.Build.VERSION.SDK_INT >= 29) {
                                et.textCursorDrawable?.setTint(palette.primary.toArgb())
                            }
                        }
                    },
                )
            }
            // 下排：左下角「模式（默认/计划/危险）」+「项目」绑定；右侧按钮组 [技能（Skills）] [@] [提示词优化（灯泡）] [＋] [发送]
            // v0.1.66：输入框本身恢复 v0.1.64 原大小（9/6 内边距 + 42dp 输入区 + 36dp 底排行高），仅按钮保持 30dp 缩小尺寸
            // v0.1.67：多行输入（出现全屏展开键）时底排改为底部对齐，左侧 30dp 占位与右侧发送行同高居中，避免左下角按钮悬空错位
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // v0.1.62：左下角模式按钮（v0.3.07 起为默认/计划/危险三档，立即影响后续工具调用与执行）
                // v0.1.37：对话开始后隐藏绑定文件夹/项目按钮，给右侧操作按钮腾出空间
                Row(
                    modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    // v0.3.07：左下角模式按钮（默认 / 计划 / 危险；原「硬闸门默认同意」开关已并入「危险」模式）
                    AskModeChip(
                        selectedKey = askMode,
                        onSelect = onAskModeChange,
                        modifier = Modifier.weight(1f, fill = false).tourAnchor("chat.askmode"),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // ≥150 字：全屏输入展开键仍在发送键正上方、同尺寸 36dp 且右缘对齐
                    if (showExpand) {
                        ComposerRoundButton(
                            icon = MiaoIcons.Expand,
                            contentDescription = "全屏输入",
                            onClick = onExpand,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // v0.1.35：Skills 入口图标改为「@」（技能 / 引用文件 / 项目 / 对话）
                        ComposerGlyphButton(
                            glyph = "@",
                            label = if (activeSkillName.isNullOrBlank()) "技能（引用文件 / 项目 / 对话）" else "已引用技能 $activeSkillName",
                            onClick = onSkill,
                            tint = if (!activeSkillName.isNullOrBlank()) palette.primary else null,
                        )
                        // v0.1.87：移除 @ 图标旁的独立终止键，只保留发送键位置的终止键（无输入时红色停止；有输入时绿色插话，长按停止）
                        ComposerRoundButton(
                            icon = if (promptCanRevert) Icons.Rounded.Refresh else MiaoIcons.Bulb,
                            contentDescription = when {
                                optimizing -> "正在优化提示词"
                                promptCanRevert -> "撤回原内容"
                                else -> "优化提示词（长按填写优化要求）"
                            },
                            onClick = {
                                when {
                                    optimizing -> Unit
                                    promptCanRevert -> onRevertPrompt()
                                    else -> onOptimize()
                                }
                            },
                            onLongClick = onOptimizeLong,
                            tint = if (optimizing || promptCanRevert) palette.primary else null,
                            loading = optimizing,
                        )
                        ComposerRoundButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加附件（拍照 / 相册 / 文件）",
                            onClick = onAttach,
                        )
                        SendButton(
                            state = state,
                            streaming = streaming,
                            canSend = hasText,
                            onSend = onSend,
                            onStop = onStop,
                        )
                    }
                }
            }
        }
    }
}

/**
 * v0.1.62：输入框左下角询问模式按钮；v0.1.64 按策略显示短标签与语义色：
 * 默认（按需询问风险，绿色）/ 询问（调用和执行都询问，淡蓝色）/ 危险（全部无需询问，红色）。
 * 点击展开三档策略菜单，选择后立即写入 FeatureSettings 并影响后续工具调用与执行。
 */
@Composable
private fun AskModeChip(
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val mode = ToolPolicy.askModeOf(selectedKey)
    var menuOpen by remember { mutableStateOf(false) }
    val contentColor = when (mode) {
        ToolPolicy.AskMode.PLAN -> palette.primary
        ToolPolicy.AskMode.NONE, ToolPolicy.AskMode.RISK -> Color.White
    }
    // v0.3.07：默认=绿色背景，计划=淡蓝色背景，危险=红色背景
    val bg = when (mode) {
        ToolPolicy.AskMode.PLAN -> palette.primary.copy(alpha = 0.16f)
        ToolPolicy.AskMode.NONE -> palette.danger
        ToolPolicy.AskMode.RISK -> palette.success
    }
    val borderColor = when (mode) {
        ToolPolicy.AskMode.PLAN -> palette.primary.copy(alpha = 0.35f)
        ToolPolicy.AskMode.NONE -> palette.danger
        ToolPolicy.AskMode.RISK -> palette.success
    }
    val shape = RoundedCornerShape(999.dp)
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .border(1.dp, borderColor, shape)
                .pressable(onClick = { menuOpen = true }, shape = shape, scaleDown = 0.94f)
                // v0.1.67：左下角按钮再缩小一号（内边距 5×3dp、字号 9.5sp、图标 9dp）
                .padding(horizontal = 5.dp, vertical = 3.dp)
                .semantics {
                    contentDescription = "模式：${mode.label}，" + when (mode) {
                        ToolPolicy.AskMode.RISK -> "默认，工具调用按风险弹窗确认"
                        ToolPolicy.AskMode.PLAN -> "计划，先给计划再输出，工具调用仍弹窗确认"
                        ToolPolicy.AskMode.NONE -> "危险，全部工具调用默认同意无需询问"
                    } + "，点击切换"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiaoIcons.Shield,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(9.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                // 三档模式短标签：默认 / 计划 / 危险
                text = mode.label,
                color = contentColor,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.width(1.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(9.dp),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(16.dp),
        ) {
            ToolPolicy.AskMode.entries.forEach { option ->
                val active = option.key == mode.key
                val optionAccent = when (option) {
                    ToolPolicy.AskMode.PLAN -> palette.primary
                    ToolPolicy.AskMode.NONE -> palette.danger
                    ToolPolicy.AskMode.RISK -> palette.success
                }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = option.label,
                                color = if (active) optionAccent else palette.text,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = option.description,
                                color = palette.textSub,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onClick = {
                        menuOpen = false
                        onSelect(option.key)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = MiaoIcons.Shield,
                            contentDescription = null,
                            tint = optionAccent,
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    trailingIcon = if (active) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "当前模式",
                                tint = optionAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/**
 * v0.1.62：工具调用/执行确认内联宿主，放在聊天输入框顶部。
 * 参考 dsh-Go 的审批卡（警示细线 + 命令/参数区 + 拒绝/允许 + 本轮不再询问）与 Aiqyll 的
 * ToolPermissionPanel（悬浮在输入框上方、可折叠内联面板）；不复制其源码，按本工程主题与动效令牌实现。
 */
@Composable
private fun InlineToolApprovalHost(
    request: PendingApproval?,
    onAllow: (Long, Boolean) -> Unit,
    onDeny: (Long) -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
) {
    // v0.3.02（EX-08）：消息列表滚动时审批卡淡化到 0.4，停止滚动恢复，避免遮挡阅读
    val approvalAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.4f else 1f,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "approvalDim",
    )
    // 退场动画期间 request 已置空：保留最后一次请求，避免卡片闪空
    var lastRequest by remember { mutableStateOf<PendingApproval?>(null) }
    if (request != null) lastRequest = request
    AnimatedVisibility(
        visible = request != null,
        modifier = modifier.alpha(approvalAlpha),
        enter = fadeIn(tween(MiaoMotion.QUICK_MS)) +
            expandVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
        exit = fadeOut(tween(MiaoMotion.QUICK_MS)) +
            shrinkVertically(tween(MiaoMotion.QUICK_MS, easing = MiaoMotion.Standard)),
    ) {
        lastRequest?.let { req ->
            InlineApprovalCard(
                request = req,
                onAllow = { remember -> onAllow(req.id, remember) },
                onDeny = { onDeny(req.id) },
                // 内边距放在可见内容内：无待确认请求时 AnimatedVisibility 不占据任何高度，避免改变输入框原有位置
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 6.dp),
            )
        }
    }
}

/** v0.1.62：输入框顶部内联确认卡（替代原系统 AlertDialog；视觉与输入框/环境进度条一致）。 */
@Composable
private fun InlineApprovalCard(
    request: PendingApproval,
    onAllow: (Boolean) -> Unit,
    onDeny: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val isMcp = request.tool.startsWith("mcp:")
    val toolLabel = if (isMcp) request.tool.removePrefix("mcp:") else request.tool
    val title = if (isMcp) "允许调用外部 MCP 工具「${request.title.removePrefix("外部 MCP 工具「").removeSuffix("」")}」？" else "允许执行「${request.title}」？"
    val rememberName = if (isMcp) toolLabel else request.title
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.warning.copy(alpha = 0.32f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .animateContentSize(animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.warning.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Shield,
                    contentDescription = null,
                    tint = palette.warning,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.warning.copy(alpha = 0.10f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = toolLabel.take(18),
                            color = palette.warning,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "AI 请求调用/执行工具，确认后才会继续；拒绝则本次不执行。",
                    color = palette.textSub,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (request.detail.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.text.copy(alpha = 0.04f))
                    .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                    .heightIn(max = 84.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                Text(
                    text = request.detail,
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (request.hardGate) {
            // v0.3.07：硬闸门在「默认 / 计划」模式逐次弹窗确认；需要全部自动同意请切换左下角模式为「危险」
            Text(
                text = "硬闸门：默认与计划模式逐次确认；如需全部工具调用自动同意，请把左下角模式切换为「危险」。",
                color = palette.warning,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            // v0.3.02（EX-08）：非硬闸门按前缀记忆「始终允许（前缀）」，本轮有效，新消息/切换模式后失效
            val pattern = request.prefixPattern
            Text(
                text = if (pattern.isNotBlank()) {
                    "始终允许仅按前缀「${ApprovalMemory.labelOf(pattern)}」在本轮内记忆；新消息或切换模式后失效。"
                } else {
                    "该操作未提供可记忆前缀，仅允许一次。"
                },
                color = palette.textSub,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ConfirmActionButton(
                text = "拒绝",
                filled = false,
                tint = palette.danger,
                onClick = onDeny,
                modifier = Modifier.weight(1f),
            )
            if (!request.hardGate && request.prefixPattern.isNotBlank()) {
                ConfirmActionButton(
                    text = "始终允许",
                    filled = false,
                    tint = palette.primary,
                    onClick = { onAllow(true) },
                    modifier = Modifier.weight(1.05f),
                )
            }
            ConfirmActionButton(
                text = "允许一次",
                filled = true,
                tint = palette.primary,
                onClick = { onAllow(false) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** v0.1.62：移动数据安装内置环境确认（原系统弹窗 → 输入框顶部内联卡片，保留允许/暂不安装）。 */
@Composable
private fun InlineMeteredEnvPrompt(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (palette.glassLiquid) {
                    Modifier.glassSurface(
                        shape = shape,
                        palette = palette,
                        fill = (if (palette.isDark) Color(0xFF1C1C1F) else Color.White),
                        borderColor = palette.hairline,
                        centerAlpha = 0.72f,
                    )
                } else {
                    Modifier
                        .background(palette.surface.copy(alpha = 0.98f))
                        .border(1.dp, palette.primary.copy(alpha = 0.25f), shape)
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Shield,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "当前正在使用移动数据",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = "开发环境体积较大，是否允许在后台自动下载安装？WiFi 且充电时会自动安装；暂不安装仍可使用离线开发环境、Alpine 容器终端与 JS 引擎。",
            color = palette.textSub,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConfirmActionButton(
                text = "暂不安装",
                filled = false,
                tint = palette.textSub,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            ConfirmActionButton(
                text = "允许安装",
                filled = true,
                tint = palette.primary,
                onClick = onAllow,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** v0.1.62：内联确认卡操作按钮（36dp 左右等宽，与输入框按钮圆角语言一致）。 */
@Composable
private fun ConfirmActionButton(
    text: String,
    filled: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(12.dp)
    // v0.6.5：玻璃液态模式下填充类操作按钮同样改为无色透明玻璃（主色文字 + 中性发丝描边），不给界面染色
    val glassFilled = filled && palette.glassLiquid
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (glassFilled) {
                    Modifier.glassSurface(
                        shape = shape,
                        palette = palette,
                        fill = (if (palette.isDark) Color(0xFF1C1C1F) else Color.White).copy(alpha = 0.92f),
                        borderColor = palette.hairline,
                        centerAlpha = 0.70f,
                    )
                } else {
                    Modifier
                        .background(if (filled) tint else Color.Transparent)
                        .border(1.dp, if (filled) Color.Transparent else tint.copy(alpha = 0.45f), shape)
                },
            )
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.97f)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (filled) (if (glassFilled) tint else palette.onPrimary) else tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}


/** 已主动引用的技能标签（显示在输入区上方，可移除）。 */
@Composable
private fun SkillRefChip(name: String, onRemove: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.10f))
            .padding(start = 8.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiaoIcons.Spark,
            contentDescription = null,
            tint = palette.primary,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "技能 · $name",
            color = palette.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        Spacer(Modifier.width(3.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .pressable(onClick = onRemove, shape = CircleShape, scaleDown = 0.84f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "取消引用技能",
                tint = palette.primary,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/**
 * Skills 统一选择层（v0.1.27）：技能（支持搜索、置顶）+ 引用工作区文件 + 引用历史对话。
 * 原独立的 Skills 按钮与「@ 引用文件和对话」合并为一个入口。
 */
@Composable
private fun SkillPickerSheet(
    skills: List<SkillItem>,
    activeName: String,
    pinnedNames: Set<String>,
    onTogglePin: (String) -> Unit,
    onPick: (SkillItem) -> Unit,
    onClear: () -> Unit,
    files: List<DevFile>,
    projects: List<DevProject>,
    conversations: List<Conversation>,
    currentConversationId: Long,
    onPickFile: (DevFile) -> Unit,
    onPickProject: (DevProject) -> Unit,
    onPickConversation: (Conversation) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    var query by remember { mutableStateOf("") }
    val keyword = query.trim()
    // 置顶技能排前，其余保持原有顺序；搜索按名称/描述过滤
    val filtered = remember(skills, keyword, pinnedNames) {
        val base = if (keyword.isBlank()) skills else skills.filter { skill ->
            skill.name.contains(keyword, ignoreCase = true) || skill.description.contains(keyword, ignoreCase = true)
        }
        base.sortedWith(compareByDescending<SkillItem> { it.name in pinnedNames })
    }
    val filteredFiles = remember(files, keyword) {
        if (keyword.isBlank()) files else files.filter {
            it.name.contains(keyword, ignoreCase = true) || it.relPath.contains(keyword, ignoreCase = true)
        }
    }
    val filteredProjects = remember(projects, keyword) {
        if (keyword.isBlank()) projects else projects.filter { p ->
            p.name.contains(keyword, ignoreCase = true) ||
                p.relPaths.any { it.contains(keyword, ignoreCase = true) }
        }
    }
    val sortedConvs = remember(conversations, currentConversationId, keyword) {
        conversations.filter { it.messages.isNotEmpty() || it.id != currentConversationId }
            .filter { keyword.isBlank() || it.title.contains(keyword, ignoreCase = true) }
            .sortedByDescending { it.updatedAt }
            .take(12)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadowTint(0.24f),
                spotColor = palette.shadowTint(0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("技能", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "选择技能执行本次消息，或 @ 引用文件 / 项目 / 对话（直接提及 AI 也可继续开发项目）",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            Text(
                text = "关闭",
                color = palette.textSub,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .pressable(onClick = onDismiss, shape = RoundedCornerShape(10.dp), scaleDown = 0.94f)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        MiaoInput(
            value = query,
            onValueChange = { if (it.length <= 40) query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索技能 / 文件 / 对话",
            singleLine = true,
            minHeight = 40.dp,
            shape = RoundedCornerShape(14.dp),
            containerColor = palette.glassSoft,
            textStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = palette.text),
        )
        Spacer(Modifier.height(8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SectionLabel("技能 · 主动引用")
            if (skills.isEmpty()) {
                EmptyHint("还没有启用的技能。可在「设置 → 插件/技能」中启用内置技能或导入新技能。")
            } else if (filtered.isEmpty()) {
                EmptyHint("没有找到匹配的技能，换个关键词试试。")
            } else {
                filtered.forEach { skill ->
                    val active = skill.name == activeName
                    val pinned = skill.name in pinnedNames
                    val rowShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (active) palette.primary.copy(alpha = 0.09f) else palette.text.copy(alpha = 0.025f),
                                rowShape,
                            )
                            .border(
                                1.dp,
                                if (active) palette.primary.copy(alpha = 0.30f) else palette.hairline,
                                rowShape,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .pressable(onClick = { onPick(skill) }, shape = rowShape, scaleDown = 0.985f)
                                .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(MiaoIcons.Spark, contentDescription = null, tint = palette.primary, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(skill.name, color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (skill.description.isNotBlank()) {
                                    Text(skill.description, color = palette.textFaint, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (active) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "已引用", tint = palette.primary, modifier = Modifier.size(17.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .pressable(
                                    onClick = { onTogglePin(skill.name) },
                                    shape = RoundedCornerShape(10.dp),
                                    scaleDown = 0.86f,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiaoIcons.Pin,
                                contentDescription = if (pinned) "取消置顶技能" else "置顶技能",
                                tint = if (pinned) palette.primary else palette.textFaint,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                    }
                }
            }
            if (activeName.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = onClear, shape = RoundedCornerShape(14.dp), scaleDown = 0.985f)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = palette.textSub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("不使用技能", color = palette.textSub, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            SectionDivider()
            SectionLabel("引用工作区文件（Mychangwu 产物）")
            if (filteredFiles.isEmpty()) {
                EmptyHint(if (files.isEmpty()) "还没有可引用的工作区文件。可以让 AI 在开发沙盒中生成文档、代码或应用。" else "没有匹配的文件。")
            } else {
                filteredFiles.forEach { file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(onClick = { onPickFile(file) }, shape = RoundedCornerShape(12.dp), scaleDown = 0.985f)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DevFileBadge(name = file.name, size = 32)
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(file.relPath, color = palette.textFaint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("引用 ›", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SectionDivider()
            SectionLabel("开发项目 · 引用并继续开发")
            if (filteredProjects.isEmpty()) {
                EmptyHint(if (projects.isEmpty()) "还没有开发项目。发起开发任务后会自动生成项目文件夹，也可在输入框左下角「项目」新建。" else "没有匹配的项目。")
            } else {
                filteredProjects.forEach { project ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(onClick = { onPickProject(project) }, shape = RoundedCornerShape(12.dp), scaleDown = 0.985f)
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(MiaoIcons.Folder, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${project.relPaths.joinToString(" · ").ifBlank { "Mychangwu 项目" }} · ${DevWorkspace.sizeLabel(project.sizeBytes)}",
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("继续开发 ›", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SectionDivider()
            SectionLabel("引用对话")
            if (sortedConvs.isEmpty()) {
                EmptyHint("还没有可引用的历史对话")
            } else {
                sortedConvs.forEach { conv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(onClick = { onPickConversation(conv) }, shape = RoundedCornerShape(12.dp), scaleDown = 0.985f)
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("话", color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(conv.title.ifBlank { "未命名对话" }, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${conv.messages.size} 条消息 · ${conv.messages.lastOrNull()?.content?.replace("\n", " ")?.take(30).orEmpty()}",
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text("引用 ›", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
    )
}

@Composable
private fun SectionDivider() {
    val palette = MiaoColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(1.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun EmptyHint(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textFaint,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

/**
 * v0.1.65：按输入框整体收紧尺寸（30dp 圆键 / 17-18dp 图标），底排更整齐。
 */
@Composable
private fun ComposerRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    loading: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    Box(
        modifier = modifier
            .requiredSize(30.dp)
            .then(
                if (onLongClick != null) {
                    Modifier.pressableLong(onClick = onClick, onLongClick = onLongClick, shape = CircleShape, scaleDown = 0.88f)
                } else {
                    Modifier.pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = palette.primary,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: palette.textSub,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 文字符号圆按钮（如输入框的「@」Skills 入口），与 ComposerRoundButton 同尺寸对齐。 */
@Composable
private fun ComposerGlyphButton(
    glyph: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val palette = MiaoColors.current
    Box(
        modifier = modifier
            .requiredSize(30.dp)
            .pressable(onClick = onClick, shape = CircleShape, scaleDown = 0.88f),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = tint ?: palette.textSub,
            fontSize = 17.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun FullScreenInputDialog(
    valueState: State<String>,
    onValueChange: (String) -> Unit,
    optimizing: Boolean,
    onOptimize: () -> Unit,
    canRevert: Boolean = false,
    onRevert: () -> Unit = {},
    onDismiss: () -> Unit,
    onSend: () -> Unit,
) {
    val palette = MiaoColors.current
    val value = valueState.value
    val focusRequester = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
        ),
    ) {
        // v0.3.15：键盘打开时返回键只收键盘，不关闭全屏输入、不丢草稿
        AppDialogBackGuard(onDismiss = onDismiss)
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
                        icon = if (canRevert) Icons.Rounded.Refresh else MiaoIcons.Bulb,
                        contentDescription = if (canRevert) "撤回原内容" else "优化提示词",
                        onClick = {
                            when {
                                canRevert -> onRevert()
                                value.isNotBlank() -> onOptimize()
                            }
                        },
                        tint = if (canRevert || value.isNotBlank()) palette.primary else palette.textFaint,
                    )
                }
                Spacer(Modifier.width(8.dp))
                GlassIconButton(
                    icon = MiaoIcons.ArrowUp,
                    contentDescription = "发送",
                    onClick = { if (value.isNotBlank()) onSend() },
                    tint = if (value.isNotBlank()) SendVividGreen else palette.textFaint,
                )
            }
            // v0.1.93（修复长文本无法下拉/不随字体扩展）：文本区放入纵向滚动容器，
            // 输入框高度随字数/字体自然增长，整块内容可滚动查看，不再被 fillMaxSize 锁死。
            val inputScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 6.dp)
                    .verticalScroll(inputScroll),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = palette.text),
                    cursorBrush = SolidColor(palette.primary),
                    maxLines = Int.MAX_VALUE,
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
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
            // 输入内容变化时保持滚动可用（不强行跳底，用户可自由下拉）；字数显示在顶部栏。
        }
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }
    }
}

/** 主页聊天输入框发送键的鲜艳绿（v0.1.53：不随主题变化，发送/插话始终醒目）。 */
private val SendVividGreen = Color(0xFF12C46A)

/** 视频同款 Aiqyll 发送键：36dp 素圆键；空闲浅灰底，发送/插话为鲜艳绿，停止固定红色不随主题。 */
@Composable
private fun SendButton(
    state: MiaoUiState,
    streaming: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val palette = MiaoColors.current
    // v0.1.32：任务进行中且有输入时，发送键变「插话发送」（带上当前任务上下文继续）；无输入时仍为停止键
    val mode = when {
        streaming && canSend -> "steer"
        streaming -> "stop"
        canSend -> "send"
        else -> "idle"
    }
    val buttonColor = when (mode) {
        // v0.1.53：发送/插话键固定鲜艳绿；终止键保持固定警示红，不跟随主题
        "stop" -> palette.danger
        "steer", "send" -> SendVividGreen
        else -> palette.text.copy(alpha = 0.08f)
    }
    val iconTint = when (mode) {
        "stop", "send", "steer" -> Color.White
        else -> palette.textSub
    }
    // v0.1.87：终止键统一收口到发送键位置——无输入时发送键即红色停止键；有输入时点击插话发送、长按仍可停止生成
    val clickModifier = if (mode == "steer") {
        Modifier.pressableLong(
            onClick = onSend,
            onLongClick = onStop,
            shape = CircleShape,
            scaleDown = MiaoMotion.TAB_SCALE,
        )
    } else {
        Modifier.pressable(
            onClick = {
                when (mode) {
                    "stop" -> onStop()
                    "send" -> onSend()
                    else -> Unit
                }
            },
            shape = CircleShape,
            scaleDown = MiaoMotion.TAB_SCALE,
        )
    }
    Box(
        modifier = Modifier
            .requiredSize(30.dp)
            .then(
                if (palette.glassLiquid && mode != "idle") {
                    val top = androidx.compose.ui.graphics.lerp(buttonColor, Color.White, 0.30f)
                    val bottom = androidx.compose.ui.graphics.lerp(buttonColor, Color.Black, 0.12f)
                    Modifier
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(top, buttonColor, bottom)), CircleShape)
                        .glassAccent(CircleShape, palette)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(buttonColor)
                },
            )
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = mode,
            contentAlignment = Alignment.Center,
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
                    modifier = Modifier.size(16.dp),
                )
                "send" -> Icon(
                    imageVector = MiaoIcons.ArrowUp,
                    contentDescription = "发送",
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
                "steer" -> Icon(
                    imageVector = MiaoIcons.ArrowUp,
                    contentDescription = "插话发送（点击发送 · 长按停止生成）",
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
                else -> Icon(
                    imageVector = MiaoIcons.ArrowUp,
                    contentDescription = "发送（请输入内容）",
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/**
 * v0.1.67：环境下载进度条（与余额同一行左侧）——紧凑胶囊：环境名称 + 细进度条 + 百分比，
 * 与右侧 WhaleBalanceBar 底边/中心对齐，不再单独占据输入框上方一行。
 */
@Composable
private fun EnvProgressInline(
    progress: com.muyun.miao.core.dev.EnvInstallProgress,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val frac = progress.progress.coerceIn(0f, 1f)
    val pct = (frac * 100f).toInt().coerceIn(0, 100)
    val name = progress.title.ifBlank { progress.envKey.ifBlank { "开发环境" } }
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.94f))
            .border(1.dp, palette.hairline, shape)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = "正在下载环境：$name，进度 $pct%" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            color = palette.text,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 56.dp),
        )
        Spacer(Modifier.width(5.dp))
        LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(99.dp)),
            color = palette.primary,
            trackColor = palette.primary.copy(alpha = 0.15f),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$pct%",
            color = palette.primary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}


@Composable
private fun VoiceInputStatusBar(
    status: String,
    partial: String,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.12f))
            .border(1.dp, palette.primary.copy(alpha = 0.28f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.primary),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = status,
                color = palette.text,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (partial.isNotBlank()) {
                Text(
                    text = partial,
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        PillChip(
            text = "结束",
            selected = true,
            onClick = onStop,
        )
    }
}

/**
 * v0.1.92：输入框长按监听——只在 Initial 阶段观察事件、不消费事件，
 * 因此不会影响正常点击聚焦、光标移动与文字选择；长按达到系统阈值后触发语音输入。
 */
private fun Modifier.longPressVoice(onLongPress: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(onLongPress)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val releasedInTime = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis.toLong()) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!change.pressed) return@withTimeoutOrNull false
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }
            if (releasedInTime == null) {
                latest()
                // v0.1.94：长按已触发语音输入，消费后续指针事件避免输入框继续触发长按自动填充/选词
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }
}
