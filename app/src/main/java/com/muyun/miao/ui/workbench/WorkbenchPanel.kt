package com.muyun.miao.ui.workbench

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.DevFile
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.model.reasoningEffortLabel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale

private enum class LiveMode(val label: String) {
    INTERACT("交互"),
    PICK("点选"),
    DRAW("涂画"),
}

private data class PickedElement(val selector: String, val tag: String, val text: String)

private const val BRIDGE_NAME = "MuyunWorkbench"

/** JS 桥：点选元素后回调（只接收 JSON 字符串）。 */
internal class WorkbenchPickBridge(private val onPick: (String) -> Unit) {
    @JavascriptInterface
    fun onPick(payload: String) {
        onPick(payload)
    }
}

private const val PICKER_INSTALL_JS = """
(function(){
  if (window.__muyunPickInstalled) return;
  window.__muyunPickInstalled = true;
  function esc(s){ try { return CSS.escape(s); } catch(e) { return s; } }
  function cssPath(el){
    if(!el || el.nodeType !== 1) return '';
    if(el.id) return '#' + esc(el.id);
    var parts = [];
    var cur = el;
    while(cur && cur.nodeType === 1 && parts.length < 6){
      var tag = cur.tagName.toLowerCase();
      if(cur.id){ parts.unshift('#' + esc(cur.id)); break; }
      var idx = 1, sib = cur;
      while((sib = sib.previousElementSibling)){ if(sib.nodeName === cur.nodeName) idx++; }
      parts.unshift(tag + ':nth-of-type(' + idx + ')');
      cur = cur.parentElement;
    }
    return parts.join(' > ');
  }
  window.__muyunPickHandler = function(e){
    e.preventDefault();
    e.stopPropagation();
    if(e.stopImmediatePropagation) e.stopImmediatePropagation();
    var el = e.target;
    if(!el || el.nodeType !== 1) return;
    var oldOutline = el.style.outline;
    var oldOffset = el.style.outlineOffset;
    try { el.style.outline = '2px solid #4F46E5'; el.style.outlineOffset = '2px'; } catch(err){}
    setTimeout(function(){ try { el.style.outline = oldOutline; el.style.outlineOffset = oldOffset; } catch(err){} }, 650);
    var text = '';
    try { text = (el.innerText || el.textContent || el.value || '').trim().replace(/\s+/g, ' ').slice(0, 140); } catch(err){}
    var payload = JSON.stringify({ selector: cssPath(el), tag: el.tagName.toLowerCase(), text: text });
    try { if(window.$BRIDGE_NAME && window.$BRIDGE_NAME.onPick) window.$BRIDGE_NAME.onPick(payload); } catch(err){}
  };
  document.addEventListener('click', window.__muyunPickHandler, true);
})();
"""

private const val PICKER_UNINSTALL_JS = """
(function(){
  window.__muyunPickInstalled = false;
  if(window.__muyunPickHandler){
    document.removeEventListener('click', window.__muyunPickHandler, true);
    window.__muyunPickHandler = null;
  }
})();
"""

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(Locale.US, total / 60L, total % 60L)
}

private fun formatTokensShort(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
    value >= 10_000L -> String.format(Locale.US, "%.1fK", value / 1000.0)
    value >= 1_000L -> String.format(Locale.US, "%.2fK", value / 1000.0)
    else -> value.toString()
}

private fun computeLiveFingerprint(htmlFile: File): String = runCatching {
    val dir = htmlFile.parentFile ?: return ""
    val sb = StringBuilder()
    dir.walkTopDown().maxDepth(2)
        .onEnter { !it.name.startsWith(".") && it.name != "node_modules" }
        .filter { it.isFile && !it.name.startsWith(".") }
        .filter { it.extension.lowercase() in setOf("html", "htm", "css", "js", "mjs", "json", "svg", "png", "jpg", "jpeg", "webp") }
        .take(120)
        .forEach { sb.append(it.name).append(':').append(it.length()).append(':').append(it.lastModified()).append(';') }
    htmlFile.length().toString() + ":" + htmlFile.lastModified() + "|" + sb.toString().hashCode()
}.getOrDefault("")

private fun contextWindowFor(model: String): Int {
    val m = model.lowercase(Locale.ROOT)
    return if (m.contains("v4") || m.contains("gemini") || m.contains("flash") || m.contains("claude")) 1_048_576 else 128_000
}

/**
 * 开发工作台（右侧滑出侧边栏，v0.1.23）：
 * - 信息 Tab：参考截图的工作台信息页（用时/步骤/改动文件/tokens 每秒、上下文占用、工作区/模型/思考深度/权限/计划模式/Agent 预设）；
 * - 直显 Tab：移植 Aiqyll 开发直显能力并优化（实时预览 Mychangwu HTML 项目、自动刷新、点选元素、涂画标注、把修改要求发给 AI）。
 */
@Composable
fun WorkbenchPanel(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onClose: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    var tab by rememberSaveable { mutableStateOf("info") }
    val shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.985f))
            .border(1.dp, palette.hairline, shape)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "开发工作台",
                color = palette.text,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭开发工作台",
                onClick = onClose,
                size = 32.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.05f))
                .padding(3.dp),
        ) {
            WorkbenchTab("信息", selected = tab == "info", modifier = Modifier.weight(1f)) { tab = "info" }
            WorkbenchTab("直显", selected = tab == "live", modifier = Modifier.weight(1f)) { tab = "live" }
        }
        Spacer(Modifier.height(8.dp))
        if (tab == "info") {
            WorkbenchInfoTab(
                state = state,
                vm = vm,
                onOpenChat = onOpenChat,
                onOpenFiles = onOpenFiles,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            WorkbenchLiveTab(
                state = state,
                vm = vm,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun WorkbenchTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .height(32.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.97f)
            .clip(shape)
            .background(if (selected) palette.surface else Color.Transparent)
            .then(if (selected) Modifier.border(1.dp, palette.hairline, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) palette.text else palette.textSub,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

// ============================================================
// 信息 Tab（参考截图：统计卡 + 工作台设置行）
// ============================================================

@Composable
private fun WorkbenchInfoTab(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onOpenChat: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val conv = state.currentConversation
    val messages = conv?.messages.orEmpty()
    val lastUserIndex = messages.indexOfLast { it.role == "user" }
    val turnMessages = if (lastUserIndex >= 0) messages.drop(lastUserIndex + 1) else messages
    val steps = turnMessages.count { it.role == "tool" } + turnMessages.count { it.role == "assistant" && it.content.isNotBlank() }
    val changedFiles = (turnMessages.flatMap { it.files } + messages.flatMap { it.files }).distinct()
    val userTurns = messages.count { it.role == "user" }
    val convTokens = messages.sumOf { (it.content.length + it.reasoning.length) / 2 }.toLong()
    val requestCfgTen = contextWindowFor(state.config.model)
    val contextPct = ((convTokens * 100.0) / requestCfgTen).toInt().coerceIn(0, 100)
    val totalUsed = state.usageRecords.sumOf { it.totalTokens.toLong() }
    val latestUsage = state.usageRecords.lastOrNull()
    val tokensPerSec = latestUsage?.takeIf { it.durationMs > 0L }?.let {
        it.outputTokens * 1000.0 / it.durationMs
    } ?: 0.0
    val turnTokens = turnMessages.sumOf { (it.content.length + it.reasoning.length) / 2 }.toLong()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.streaming) {
        while (state.streaming) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
        now = System.currentTimeMillis()
    }
    val durationMs = when {
        state.streaming && state.taskStartedAt > 0L -> (now - state.taskStartedAt).coerceAtLeast(0L)
        state.lastTaskDurationMs > 0L -> state.lastTaskDurationMs
        lastUserIndex >= 0 -> (messages.lastOrNull()?.ts?.minus(messages[lastUserIndex].ts) ?: 0L).coerceAtLeast(0L)
        else -> 0L
    }

    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember(conv?.id) { mutableStateOf(conv?.title.orEmpty()) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        // 标题 + 状态
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conv?.title?.ifBlank { "新对话" } ?: "新对话",
                        color = palette.text,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .pressable(
                                onClick = {
                                    if (conv != null) {
                                        renameText = conv.title
                                        renameOpen = true
                                    }
                                },
                                shape = CircleShape,
                                scaleDown = 0.86f,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "重命名对话",
                            tint = palette.textSub,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "共 $userTurns 轮 · ${if (state.streaming) "进行中" else "已完成"}",
                    color = palette.textSub,
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // 统计卡
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCell(title = "用时", value = formatDuration(durationMs), modifier = Modifier.weight(1f))
                StatCell(title = "步骤", value = steps.toString(), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCell(title = "改动文件", value = changedFiles.size.toString(), modifier = Modifier.weight(1f))
                StatCell(
                    title = "tokens/秒",
                    value = if (tokensPerSec > 0.0) String.format(Locale.US, "%.1f", tokensPerSec) else "—",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("上下文", color = palette.textSub, fontSize = 12.5.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "$contextPct%  ${formatTokensShort(convTokens)} / ${formatTokensShort(requestCfgTen.toLong())}",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(6.dp))
            val barShape = RoundedCornerShape(999.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(barShape)
                    .background(palette.text.copy(alpha = 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((contextPct / 100f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(palette.primary.copy(alpha = 0.82f), barShape),
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = "已用 ${formatTokensShort(totalUsed)} tokens · 本轮 ${formatTokensShort(turnTokens)} · 会话 $userTurns 轮",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(12.dp))

        // 工作台设置行
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
        ) {
            val boundProject = conv?.boundDirName.orEmpty()
            WorkbenchSettingRow(
                icon = MiaoIcons.Folder,
                title = "工作区",
                value = boundProject.ifBlank { "workspace" },
                onClick = onOpenFiles,
            )
            WorkbenchDivider()
            WorkbenchSettingRow(
                icon = MiaoIcons.Grid,
                title = "模型",
                value = state.config.model.ifBlank { "未配置" },
                onClick = onOpenSettings,
            )
            WorkbenchDivider()
            WorkbenchSettingRow(
                icon = MiaoIcons.Spark,
                title = "思考深度",
                value = reasoningEffortLabel(conv?.reasoningEffort.orEmpty()),
            )
            WorkbenchDivider()
            WorkbenchSettingRow(
                icon = MiaoIcons.Layers,
                title = "权限",
                value = "工作区内修改",
            )
            WorkbenchDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = MiaoIcons.Layers,
                    contentDescription = null,
                    tint = palette.textSub,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "计划模式",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                MiaoSwitch(
                    checked = state.planMode,
                    onCheckedChange = { vm.setPlanMode(it) },
                )
            }
            WorkbenchDivider()
            WorkbenchSettingRow(
                icon = Icons.Rounded.Build,
                title = "Agent 预设",
                value = "标准模式",
            )
        }
        Spacer(Modifier.height(12.dp))

        // 底部快捷图标（对话 / 产物 / 设置）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkbenchQuickAction(icon = MiaoIcons.Spark, label = "对话", onClick = onOpenChat)
            WorkbenchQuickAction(icon = MiaoIcons.Folder, label = "产物", onClick = onOpenFiles)
            WorkbenchQuickAction(icon = Icons.Rounded.Settings, label = "设置", onClick = onOpenSettings)
        }
    }

    if (renameOpen && conv != null) {
        AlertDialog(
            onDismissRequest = { renameOpen = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("重命名对话", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                MiaoInput(
                    value = renameText,
                    onValueChange = { if (it.length <= 40) renameText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "输入对话名称",
                    singleLine = true,
                    minHeight = 46.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) vm.renameConversation(conv.id, renameText)
                    renameOpen = false
                }) {
                    Text("保存", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameOpen = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun StatCell(title: String, value: String, modifier: Modifier = Modifier) {
    val palette = MiaoColors.current
    Column(modifier = modifier) {
        Text(
            text = value,
            color = palette.text,
            fontSize = 23.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(1.dp))
        Text(text = title, color = palette.textSub, fontSize = 11.5.sp)
    }
}

@Composable
private fun WorkbenchSettingRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.pressable(onClick = onClick, shape = shape, scaleDown = 0.985f)
                else Modifier,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.textSub,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = palette.textSub,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp),
        )
        if (onClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun WorkbenchDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun WorkbenchQuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.92f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = palette.textSub, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = palette.textFaint, fontSize = 10.5.sp)
    }
}

// ============================================================
// 直显 Tab（移植 Aiqyll 开发直显并优化）
// ============================================================

@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
private fun WorkbenchLiveTab(
    state: MiaoUiState,
    vm: MiaoViewModel,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }

    var files by remember { mutableStateOf<List<DevFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedRel by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var autoReload by remember { mutableStateOf(true) }
    var pendingReload by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(LiveMode.INTERACT) }
    var pickInfo by remember { mutableStateOf<PickedElement?>(null) }
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var requestText by remember { mutableStateOf("") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var rootAbs by remember { mutableStateOf("") }

    val currentAutoReload by rememberUpdatedState(autoReload)
    val currentMode by rememberUpdatedState(mode)
    val pickModeRef = remember { mutableStateOf(false) }

    // 扫描工作区 HTML 项目文件（优先当前绑定项目）
    LaunchedEffect(refreshNonce, state.currentConversationId, state.messages.size, state.streaming) {
        loading = files.isEmpty()
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val (root, _) = DevWorkspace.resolveRoot(context)
                val all = DevWorkspace.listFiles(root).filter { it.ext == "html" || it.ext == "htm" }
                val bound = state.currentConversation?.boundDirName.orEmpty()
                val projectFiles = if (bound.isNotBlank()) {
                    all.filter { it.relPath.split('/').contains(bound) }
                } else emptyList()
                val use = if (projectFiles.isNotEmpty()) projectFiles else all
                Triple(root.absolutePath, use, use.firstOrNull { it.name.equals("index.html", true) }?.relPath ?: use.firstOrNull()?.relPath)
            }.getOrNull()
        }
        loading = false
        if (res != null) {
            rootAbs = res.first
            files = res.second
            val current = selectedRel?.takeIf { rel -> res.second.any { it.relPath == rel } }
            val target = current ?: res.third
            if (target != selectedRel) {
                selectedRel = target
                pickInfo = null
                strokes = emptyList()
            }
        }
    }

    val selectedFile = files.firstOrNull { it.relPath == selectedRel }
    val htmlPath = if (rootAbs.isNotBlank() && selectedRel != null) File(rootAbs, selectedRel!!).absolutePath else ""
    val htmlFile = if (htmlPath.isNotBlank()) File(htmlPath) else null

    val bridge = remember {
        WorkbenchPickBridge { payload ->
            handler.post {
                val obj = runCatching { JSONObject(payload) }.getOrNull()
                pickInfo = PickedElement(
                    selector = obj?.optString("selector").orEmpty(),
                    tag = obj?.optString("tag").orEmpty(),
                    text = obj?.optString("text").orEmpty(),
                )
                mode = LiveMode.INTERACT
                pickModeRef.value = false
                vm.notify("已选中元素，可在下方输入修改要求")
            }
        }
    }

    // 文件变化自动刷新（仅当页面文件或其目录资源变化）
    LaunchedEffect(htmlPath) {
        var fp = ""
        while (htmlPath.isNotBlank()) {
            val file = File(htmlPath)
            val next = withContext(Dispatchers.IO) { computeLiveFingerprint(file) }
            if (fp.isEmpty()) {
                fp = next
            } else if (next != fp) {
                fp = next
                if (currentAutoReload) {
                    if (currentMode == LiveMode.DRAW) pendingReload = true else reloadKey++
                }
            }
            delay(1400L)
        }
    }
    LaunchedEffect(mode) {
        pickModeRef.value = mode == LiveMode.PICK
        webView?.evaluateJavascript(if (mode == LiveMode.PICK) PICKER_INSTALL_JS else PICKER_UNINSTALL_JS, null)
        if (mode != LiveMode.DRAW && pendingReload) {
            pendingReload = false
            reloadKey++
        }
    }
    LaunchedEffect(htmlPath, reloadKey, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (htmlPath.isBlank()) return@LaunchedEffect
        wv.loadUrl(Uri.fromFile(File(htmlPath)).toString())
    }
    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView?.removeJavascriptInterface(BRIDGE_NAME)
                webView?.stopLoading()
                webView?.destroy()
            }
        }
    }

    Column(modifier = modifier.padding(horizontal = 12.dp)) {
        // 顶部：项目与操作
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.currentConversation?.boundDirName?.ifBlank { null } ?: "workspace",
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        loading -> "正在扫描 HTML 页面…"
                        selectedRel != null -> "直显：$selectedRel"
                        else -> "暂无 HTML 页面"
                    },
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PillChip(
                text = if (autoReload) "自动刷新 开" else "自动刷新 关",
                selected = autoReload,
                onClick = { autoReload = !autoReload },
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .pressable(
                        onClick = {
                            refreshNonce++
                            reloadKey++
                        },
                        shape = CircleShape,
                        scaleDown = 0.88f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新页面", tint = palette.textSub, modifier = Modifier.size(17.dp))
            }
        }
        if (files.size > 1) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                files.forEach { f ->
                    PillChip(
                        text = f.relPath,
                        selected = f.relPath == selectedRel,
                        onClick = {
                            selectedRel = f.relPath
                            pickInfo = null
                            strokes = emptyList()
                            mode = LiveMode.INTERACT
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (htmlFile == null || !htmlFile.exists()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(20.dp),
                elevation = 2.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(MiaoIcons.FileDoc, contentDescription = null, tint = palette.textFaint, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("还没有可直显的页面", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = if (loading) "正在扫描 Mychangwu…" else "让 AI 先开发一个网页应用（如 应用/xxx.html）后，这里会实时预览并支持点选元素、涂画标注发给 AI。",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    PillChip(text = "重新扫描", selected = true, onClick = { refreshNonce++ })
                }
            }
        } else {
            // 预览框（WebView + 涂画层）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp)),
            ) {
                AndroidView(
                    factory = { ctx: Context ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = true
                            settings.allowContentAccess = true
                            @Suppress("DEPRECATION")
                            settings.allowFileAccessFromFileURLs = true
                            @Suppress("DEPRECATION")
                            settings.allowUniversalAccessFromFileURLs = true
                            settings.loadWithOverviewMode = false
                            settings.useWideViewPort = false
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            setBackgroundColor(android.graphics.Color.WHITE)
                            overScrollMode = View.OVER_SCROLL_NEVER
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String?) {
                                    super.onPageFinished(view, url)
                                    view.evaluateJavascript(
                                        if (pickModeRef.value) PICKER_INSTALL_JS else PICKER_UNINSTALL_JS,
                                        null,
                                    )
                                }
                            }
                            addJavascriptInterface(bridge, BRIDGE_NAME)
                            webView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (mode == LiveMode.DRAW) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(mode) {
                                detectDragGestures(
                                    onDragStart = { offset -> currentStroke = listOf(offset) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentStroke = currentStroke + change.position
                                    },
                                    onDragEnd = {
                                        if (currentStroke.isNotEmpty()) {
                                            strokes = strokes + listOf(currentStroke)
                                            currentStroke = emptyList()
                                        }
                                    },
                                    onDragCancel = { currentStroke = emptyList() },
                                )
                            },
                    ) {
                        val strokeColor = Color(0xFFE11D48)
                        val strokeWidth = 3.dp.toPx()
                        fun drawStroke(points: List<Offset>) {
                            if (points.size < 2) {
                                points.firstOrNull()?.let { drawCircle(strokeColor, strokeWidth, it) }
                                return
                            }
                            val path = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                            }
                            drawPath(
                                path = path,
                                color = strokeColor.copy(alpha = 0.88f),
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        strokes.forEach { drawStroke(it) }
                        drawStroke(currentStroke)
                    }
                }
                if (mode == LiveMode.PICK) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.92f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("点选页面中的元素", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(7.dp))

            // 模式切换 + 笔迹状态
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                LiveMode.values().forEach { m ->
                    PillChip(
                        text = m.label,
                        selected = mode == m,
                        onClick = {
                            mode = m
                            if (m != LiveMode.PICK) pickInfo = null
                        },
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (strokes.isNotEmpty() || pickInfo != null) {
                    Text(
                        text = listOfNotNull(
                            pickInfo?.let { "已选 ${it.tag}" },
                            strokes.takeIf { it.isNotEmpty() }?.let { "${it.size} 笔标注" },
                        ).joinToString(" · "),
                        color = palette.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 130.dp),
                    )
                }
            }
            if (pickInfo != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${pickInfo!!.selector}${if (pickInfo!!.text.isNotBlank()) " · ${pickInfo!!.text.take(60)}" else ""}",
                    color = palette.textSub,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(7.dp))

            // 修改要求输入 + 发送给 AI
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MiaoInput(
                    value = requestText,
                    onValueChange = { if (it.length <= 600) requestText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = when {
                        pickInfo != null -> "描述怎么改选中的元素…"
                        strokes.isNotEmpty() -> "描述涂画区域要怎么改…"
                        else -> "告诉 AI 怎么改这个页面…"
                    },
                    singleLine = false,
                    minHeight = 42.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = palette.text),
                )
                PillChip(
                    text = "发送给 AI",
                    selected = true,
                    onClick = {
                        val text = requestText.trim()
                        if (text.isBlank()) {
                            vm.notify("请先填写修改要求")
                            return@PillChip
                        }
                        val prompt = buildString {
                            append("【开发工作台 · 开发直显】当前预览页面：").append(selectedRel.orEmpty()).append('\n')
                            pickInfo?.let { p ->
                                append("选中元素：").append(p.selector).append("（<").append(p.tag).append("> 文本：")
                                    .append(p.text.take(100)).append("）\n")
                            }
                            if (strokes.isNotEmpty()) {
                                append("页面涂画标注：").append(strokes.size).append(" 笔红色标记（按标记位置修改）\n")
                            }
                            append("修改要求：").append(text)
                        }
                        vm.sendMessage(prompt)
                        requestText = ""
                        pickInfo = null
                        strokes = emptyList()
                        mode = LiveMode.INTERACT
                        vm.notify("已发给 AI，正在开发直显页面")
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
