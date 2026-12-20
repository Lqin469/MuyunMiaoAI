package com.muyun.miao.ui.workbench

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.BuiltinPermissions
import com.muyun.miao.core.dev.DevFile
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.PhoneFileScanner
import com.muyun.miao.core.model.ReasoningEffortOptions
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
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale

private enum class LiveMode(val label: String) {
    INTERACT("交互"),
    PICK("点选"),
    DRAW("涂画"),
}

private data class PickedDraft(
    val id: Int,
    val selector: String,
    val tag: String,
    val text: String,
    /** 该选中元素对应的修改要求（多选逐项填写）。 */
    val request: String = "",
)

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
  function block(e){
    try { e.preventDefault(); e.stopPropagation(); } catch(err){}
    try { if(e.stopImmediatePropagation) e.stopImmediatePropagation(); } catch(err){}
  }
  // 点选模式下输入框/按钮：拦截按下与聚焦，避免弹出软键盘（点击输入框也只选中元素，不进入输入）
  window.__muyunPickBlocker = function(e){
    block(e);
    var t = e && e.target;
    try {
      if (t && t.blur && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.tagName === 'SELECT' || t.isContentEditable)) t.blur();
      if (document.activeElement && document.activeElement !== document.body && document.activeElement.blur) document.activeElement.blur();
    } catch(err){}
  };
  window.__muyunPickFocus = function(e){
    block(e);
    try { if (e && e.target && e.target.blur) e.target.blur(); } catch(err){}
  };
  // v0.1.31：持久选择框 —— 高亮 outline 直接画在元素自身（不受祖先 transform/zoom 影响，参考 Aiqyll highlight），
  // 不再 650ms 后自动消失；每个选择器保存原样式，移除/退出点选/卸载时还原。
  window.__muyunPickMarks = window.__muyunPickMarks || {};
  function applyMark(el, sel, index){
    if(!el || el.nodeType !== 1) return;
    var marks = window.__muyunPickMarks;
    if(!marks[sel]) marks[sel] = { el: el, outline: el.style.outline, offset: el.style.outlineOffset };
    var m = marks[sel];
    m.el = el;
    try {
      el.style.outline = '2px solid #0F62E6';
      el.style.outlineOffset = '2px';
      el.setAttribute('data-muyun-pick', String(index || 1));
    } catch(err){}
  }
  function clearMark(sel){
    var marks = window.__muyunPickMarks || {};
    var m = marks[sel];
    if(!m) return;
    try {
      if (m.el) {
        m.el.style.outline = m.outline;
        m.el.style.outlineOffset = m.offset;
        m.el.removeAttribute('data-muyun-pick');
      }
    } catch(err){}
    delete marks[sel];
  }
  // 宿主在点选变化 / 页面刷新后调用：按当前已选项集合重画选择框（单选只剩 1 个，多选全部保留）
  window.__muyunSyncPicks = function(list){
    try {
      var marks = window.__muyunPickMarks || {};
      var want = {};
      (list || []).forEach(function(sel, idx){ want[sel] = idx + 1; });
      Object.keys(marks).forEach(function(sel){ if(!want[sel]) clearMark(sel); });
      (list || []).forEach(function(sel, idx){
        var el = null;
        try { el = document.querySelector(sel); } catch(err){}
        if(el) applyMark(el, sel, idx + 1); else clearMark(sel);
      });
    } catch(err){}
  };
  window.__muyunPickHandler = function(e){
    block(e);
    var el = e && e.target;
    if (!el || el.nodeType !== 1) return;
    var sel = cssPath(el);
    var text = '';
    try { text = (el.innerText || el.textContent || el.value || '').trim().replace(/\s+/g, ' ').slice(0, 140); } catch(err){}
    applyMark(el, sel, Object.keys(window.__muyunPickMarks || {}).length + 1);
    var payload = JSON.stringify({ selector: sel, tag: el.tagName.toLowerCase(), text: text });
    try { if(window.$BRIDGE_NAME && window.$BRIDGE_NAME.onPick) window.$BRIDGE_NAME.onPick(payload); } catch(err){}
  };
  // v0.1.36：点选模式不再拦截 pointerdown/touchstart/mousedown/pointerup，页面可正常滑动浏览；
  // 只能通过 click（点按才触发）选中元素，滑动不会误选；触摸时仅收起输入框焦点避免软键盘。
  window.__muyunPickTouch = function(e){
    try {
      if (document.activeElement && document.activeElement !== document.body && document.activeElement.blur) document.activeElement.blur();
    } catch(err){}
  };
  document.addEventListener('touchstart', window.__muyunPickTouch, { capture: true, passive: true });
  document.addEventListener('focusin', window.__muyunPickFocus, true);
  document.addEventListener('click', window.__muyunPickHandler, true);
  try { if (document.activeElement && document.activeElement.blur) document.activeElement.blur(); } catch(err){}
})();
"""

private const val PICKER_UNINSTALL_JS = """
(function(){
  window.__muyunPickInstalled = false;
  try {
    document.removeEventListener('touchstart', window.__muyunPickTouch, true);
    document.removeEventListener('focusin', window.__muyunPickFocus, true);
    document.removeEventListener('click', window.__muyunPickHandler, true);
  } catch(err){}
  try {
    var marks = window.__muyunPickMarks || {};
    Object.keys(marks).forEach(function(sel){
      var m = marks[sel];
      try {
        if (m && m.el) {
          m.el.style.outline = m.outline;
          m.el.style.outlineOffset = m.offset;
          m.el.removeAttribute('data-muyun-pick');
        }
      } catch(err){}
    });
  } catch(err){}
  window.__muyunPickMarks = {};
  window.__muyunSyncPicks = null;
  window.__muyunPickBlocker = null;
  window.__muyunPickTouch = null;
  window.__muyunPickFocus = null;
  window.__muyunPickHandler = null;
})();
"""

/** 通知页面同步当前已选元素集合（选择框持久显示；页面刷新后恢复）。 */
private fun syncPicksJs(selectors: List<String>): String {
    val arr = JSONArray()
    selectors.forEach { arr.put(it) }
    return "(function(){try{if(window.__muyunSyncPicks)window.__muyunSyncPicks($arr);}catch(e){}})();"
}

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
 * - 信息 Tab：参考截图的工作台信息页（用时/步骤/改动文件/tokens 每秒、上下文占用、工作区/模型/思考深度/权限/计划模式）；模型与思考深度已打通可点切换，权限为真实检测、点按进入设备控制与权限；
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
    onOpenManual: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenModelSheet: () -> Unit,
    fullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    var tab by rememberSaveable { mutableStateOf("info") }
    // v0.1.66：全屏时隐藏顶部「开发工作台」标题/切换页签等（整块顶栏隐藏），面板改为无圆角满屏
    // v0.1.67：退出全屏按钮放在直显底部模式行右侧
    val shape = RoundedCornerShape(
        topStart = if (fullscreen) 0.dp else 28.dp,
        bottomStart = if (fullscreen) 0.dp else 28.dp,
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.985f))
            .border(1.dp, palette.hairline, shape)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (fullscreen) {
            // v0.1.67：退出全屏按钮移到直显底部模式行右侧（不再悬浮在预览右上角）
            WorkbenchLiveTab(
                state = state,
                vm = vm,
                onBackToChat = onOpenChat,
                fullscreen = true,
                onToggleFullscreen = onToggleFullscreen,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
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
                    onOpenManual = onOpenManual,
                    onOpenPermissions = onOpenPermissions,
                    onOpenModelSheet = onOpenModelSheet,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                WorkbenchLiveTab(
                    state = state,
                    vm = vm,
                    onBackToChat = onOpenChat,
                    fullscreen = false,
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
            // v0.1.70：开发工作台底部「扫描手机文件」入口（全盘索引写入知识库，供 AI 快速识别）
            WorkbenchScanBar(vm = vm)
        }
    }
}

/** 开发工作台底部：扫描整个手机文件并写入知识库（缺权限先确认授权，否则拒绝扫描）。 */
@Composable
private fun WorkbenchScanBar(vm: MiaoViewModel) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var showPerm by remember { mutableStateOf(false) }
    var meta by remember { mutableStateOf(PhoneFileScanner.loadMeta(context)) }
    val timeFmt = remember { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA) }

    fun startScan() {
        if (scanning) return
        if (!PhoneFileScanner.hasPermission(context)) {
            showPerm = true
            return
        }
        scanning = true
        status = "正在扫描整个手机文件，请稍候…"
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { PhoneFileScanner.scan(context) }.getOrNull() }
            if (result != null) {
                if (result.ok) vm.applyPhoneScanResult(result)
                status = result.message
                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                meta = PhoneFileScanner.loadMeta(context)
            } else {
                status = "扫描失败：读取存储异常"
            }
            scanning = false
        }
    }

    val readPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startScan() else {
            status = "未获得读取存储权限，无法扫描手机文件"
            Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                val m = meta
                Text(
                    text = if (m != null && m.totalFiles > 0) {
                        "手机文件索引：${m.totalFiles} 个文件 · ${timeFmt.format(java.util.Date(m.scannedAt))}"
                    } else {
                        "尚未扫描手机文件（扫描后写入知识库，AI 可快速识别）"
                    },
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = status,
                        color = if (status.contains("失败") || status.contains("无法") || status.contains("缺少")) palette.danger else palette.textFaint,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            PillChip(
                text = when {
                    scanning -> "扫描中…"
                    meta == null -> "扫描手机文件"
                    else -> "重新扫描"
                },
                selected = true,
                onClick = { if (!scanning) startScan() },
            )
        }
    }

    if (showPerm) {
        AlertDialog(
            onDismissRequest = { showPerm = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("需要所有文件访问权限", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "扫描整个手机文件需要「所有文件访问权限」。缺少权限时无法扫描；授权后返回再点一次「扫描手机文件」即可。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPerm = false
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            )
                            context.startActivity(intent)
                        } else {
                            readPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }.onFailure {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }
                        Toast.makeText(context, "请手动为沐云杪AI开启所有文件访问权限", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("去授权", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPerm = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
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
    onOpenManual: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenModelSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val appContext = LocalContext.current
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
    // 真实权限检测（Root / Shizuku / 无障碍 / 所有文件访问）：用于工作台权限行展示
    val permissionSummary by produceState(
        initialValue = "检测权限…",
        state.features.phoneMode,
    ) {
        value = withContext(Dispatchers.IO) {
            val snap = BuiltinPermissions.snapshot(appContext, detectRoot = true)
            val missing = buildList {
                if (!snap.allFiles) add("文件")
                if (!snap.accessibility && !snap.root) add("无障碍")
                if (!snap.root && !snap.shizuku) add("Root")
            }
            val cap = when {
                (state.features.phoneMode == "root" || state.features.phoneMode == "auto") && snap.root -> "Root"
                state.features.phoneMode == "shizuku" && snap.shizuku -> "Shizuku"
                snap.accessibility -> "无障碍"
                else -> "应用权限"
            }
            if (missing.isEmpty()) "$cap · 权限齐全" else "$cap · 缺 " + missing.joinToString("/")
        }
    }
    val effortList = ReasoningEffortOptions
    val effortValue = conv?.reasoningEffort.orEmpty().trim().lowercase()
    val effortIndex = effortList.indexOfFirst { it.first == effortValue }.let { if (it < 0) 0 else it }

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
                onClick = onOpenModelSheet,
            )
            WorkbenchDivider()
            val nextEffort = effortList[(effortIndex + 1) % effortList.size]
            WorkbenchSettingRow(
                icon = MiaoIcons.Spark,
                title = "深度思考",
                value = "${reasoningEffortLabel(effortValue)} · 点击切换",
                onClick = { vm.setConversationReasoningEffort(nextEffort.first) },
            )
            WorkbenchDivider()
            WorkbenchSettingRow(
                icon = MiaoIcons.Shield,
                title = "权限",
                value = permissionSummary,
                onClick = onOpenPermissions,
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
        }
        Spacer(Modifier.height(12.dp))

        // 底部快捷图标（使用手册 / 产物 / 设置）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkbenchQuickAction(icon = MiaoIcons.FileDoc, label = "使用手册", onClick = onOpenManual)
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

@Composable
private fun WorkbenchLiveTab(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBackToChat: () -> Unit,
    fullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var previewWebView by remember { mutableStateOf<WebView?>(null) }

    var files by remember { mutableStateOf<List<DevFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var scanError by remember { mutableStateOf("") }
    var rootAbs by remember { mutableStateOf("") }
    var selectedRel by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var autoReload by remember { mutableStateOf(true) }
    var pendingReload by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(LiveMode.INTERACT) }
    // 点选模式：picks 保存已选元素与修改要求；activePickId 指向当前编辑项；pickMulti 切换单选/多选（默认多选）
    var picks by remember { mutableStateOf<List<PickedDraft>>(emptyList()) }
    var activePickId by remember { mutableIntStateOf(0) }
    var nextPickId by remember { mutableIntStateOf(1) }
    var pickMulti by rememberSaveable { mutableStateOf(true) }
    // 涂画标注（移植 Aiqyll LiveDevBrush）：四色墨水 + 笔宽 + 撤销/清空，状态集中在 BrushState
    val brush = remember { BrushState() }
    var brushColorName by rememberSaveable { mutableStateOf(BrushColor.RED.name) }
    val brushColor = runCatching { BrushColor.valueOf(brushColorName) }.getOrDefault(BrushColor.RED)
    var brushWidthIndex by rememberSaveable { mutableIntStateOf(DEFAULT_BRUSH_WIDTH_INDEX) }
    val density = LocalDensity.current
    val currentBrushColor by rememberUpdatedState(brushColor)
    val currentBrushWidth by rememberUpdatedState(brushWidthIndex)
    var requestText by remember { mutableStateOf("") }
    var pageLoading by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf("") }

    val currentAutoReload by rememberUpdatedState(autoReload)
    val currentMode by rememberUpdatedState(mode)
    val currentVm by rememberUpdatedState(vm)
    val pickMode = mode == LiveMode.PICK
    val pickedSelectors = picks.map { it.selector }

    /** 涂画笔迹摘要：带颜色与每笔在预览页内的坐标范围，直接转成 AI 可理解的修改定位说明。 */
    fun brushPromptLine(): String {
        if (brush.strokeCount == 0) return ""
        val counts = LinkedHashMap<String, Int>()
        brush.strokes.forEach { st ->
            val label = brushColorLabel(st.color)
            counts[label] = (counts[label] ?: 0) + 1
        }
        val detail = counts.entries.joinToString("、") { "${it.key} ${it.value} 笔" }
        val ranges = brush.strokes.mapIndexed { index, st ->
            val xs = st.points.map { it.x }
            val ys = st.points.map { it.y }
            val x1 = (xs.minOrNull() ?: 0f).roundToInt()
            val x2 = (xs.maxOrNull() ?: 0f).roundToInt()
            val y1 = (ys.minOrNull() ?: 0f).roundToInt()
            val y2 = (ys.maxOrNull() ?: 0f).roundToInt()
            "  第${index + 1}笔 ${brushColorLabel(st.color)}：位置 x=$x1~$x2, y=$y1~$y2（宽 ${x2 - x1}px × 高 ${y2 - y1}px）"
        }.joinToString("\n")
        return "【AI 可识别涂画标注】共 ${brush.strokeCount} 笔（$detail），页面坐标以预览左上角为原点：\n$ranges\n请按以上圈选区域定位并优化对应元素样式与布局。\n"
    }

    // 扫描工作区里可直显的 HTML 页面：优先当前绑定项目，其次全部；index.html 排第一
    LaunchedEffect(refreshNonce, state.currentConversationId, state.messages.size, state.streaming) {
        loading = files.isEmpty()
        val bound = state.currentConversation?.boundDirName.orEmpty()
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val (root, _) = DevWorkspace.resolveRoot(context)
                val all = DevWorkspace.listFiles(root)
                    .filter { it.ext == "html" || it.ext == "htm" }
                    .sortedWith(
                        compareByDescending<DevFile> { it.name.equals("index.html", true) }
                            .thenByDescending { it.lastModified },
                    )
                val projectFiles = if (bound.isNotBlank()) {
                    all.filter { it.relPath.split('/').contains(bound) }
                } else emptyList()
                val use = if (projectFiles.isNotEmpty()) projectFiles else all
                val entry = use.firstOrNull { it.name.equals("index.html", true) } ?: use.firstOrNull()
                Triple(root.absolutePath, use, entry?.relPath)
            }
        }
        loading = false
        res.onSuccess { triple ->
            scanError = ""
            rootAbs = triple.first
            files = triple.second
            val current = selectedRel?.takeIf { rel -> triple.second.any { it.relPath == rel } }
            if (current == null) {
                selectedRel = triple.third
                picks = emptyList()
                activePickId = 0
                requestText = ""
                brush.clear()
                pageError = ""
            }
        }.onFailure { e ->
            scanError = "扫描 HTML 页面失败：${e.message ?: "未知错误"}"
            files = emptyList()
        }
    }

    val selectedFile = files.firstOrNull { it.relPath == selectedRel }
    val htmlFile = if (rootAbs.isNotBlank() && selectedFile != null) File(rootAbs, selectedFile.relPath) else null
    val hasPage = htmlFile != null && htmlFile.isFile

    // 切换正在编辑的选中项时，先同步当前输入
    fun selectDraft(draft: PickedDraft?) {
        activePickId = draft?.id ?: 0
        requestText = draft?.request.orEmpty()
    }

    fun removeDraft(id: Int) {
        val idx = picks.indexOfFirst { it.id == id }
        if (idx < 0) return
        val nextList = picks.filterNot { it.id == id }
        picks = nextList
        if (activePickId == id) {
            selectDraft(nextList.getOrNull(idx.coerceAtMost(nextList.lastIndex)))
        }
    }

    fun updateRequest(next: String) {
        if (next.length > 600) return
        requestText = next
        val id = activePickId
        if (id != 0) picks = picks.map { if (it.id == id) it.copy(request = next) else it }
    }

    val bridge = remember {
        WorkbenchPickBridge { payload ->
            Handler(Looper.getMainLooper()).post {
                val obj = runCatching { JSONObject(payload) }.getOrNull()
                val selector = obj?.optString("selector").orEmpty()
                if (selector.isBlank()) return@post
                val selectedTag = obj?.optString("tag").orEmpty()
                val selectedText = obj?.optString("text").orEmpty()
                // 同一元素重复点选不产生重复项：多选定位到已有项，单选保留原要求
                val existing = picks.firstOrNull { it.selector == selector }
                if (existing != null) {
                    activePickId = existing.id
                    requestText = existing.request
                } else if (!pickMulti) {
                    // 单选：点其它元素直接替换为当前元素；控件信息直接以 AI 可理解格式填入输入框
                    val aiLine = buildString {
                        append("【AI 可识别控件】selector=").append(selector)
                        append(" 标签=<").append(selectedTag.ifBlank { "element" }).append(">")
                        if (selectedText.isNotBlank()) append(" 文本=\"").append(selectedText.take(80)).append("\"")
                        append("\n修改要求：")
                    }
                    val kept = PickedDraft(
                        id = nextPickId,
                        selector = selector,
                        tag = selectedTag,
                        text = selectedText,
                        request = aiLine,
                    )
                    nextPickId += 1
                    picks = listOf(kept)
                    activePickId = kept.id
                    requestText = aiLine
                } else {
                    val aiLine = buildString {
                        append("【AI 可识别控件】selector=").append(selector)
                        append(" 标签=<").append(selectedTag.ifBlank { "element" }).append(">")
                        if (selectedText.isNotBlank()) append(" 文本=\"").append(selectedText.take(80)).append("\"")
                        append("\n修改要求：")
                    }
                    val draft = PickedDraft(
                        id = nextPickId,
                        selector = selector,
                        tag = selectedTag,
                        text = selectedText,
                        request = aiLine,
                    )
                    nextPickId += 1
                    picks = picks + draft
                    activePickId = draft.id
                    requestText = aiLine
                }
                // 每次点选后收起键盘，方便继续在页面上点下一个元素
                runCatching { focusManager.clearFocus(force = true) }
                runCatching {
                    val activity = context as? android.app.Activity
                    val token = activity?.currentFocus?.windowToken ?: activity?.window?.decorView?.windowToken
                    if (token != null) {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                        imm?.hideSoftInputFromWindow(token, 0)
                    }
                }
                currentVm.notify(
                    when {
                        existing != null -> "该元素已在选中列表第 ${picks.indexOf(existing) + 1} 项，无需重复添加"
                        !pickMulti -> "已选中元素，可修改后点「发送给 AI」，或在页面上点其它元素替换"
                        else -> "已选第 ${picks.size} 个元素，可填写修改要求后继续点选下一个；全部完成点「完成」"
                    }
                )
            }
        }
    }

    // 文件变化自动刷新（仅当页面文件或其目录资源变化）
    LaunchedEffect(htmlFile?.absolutePath) {
        val target = htmlFile ?: return@LaunchedEffect
        var fp = ""
        while (true) {
            val next = withContext(Dispatchers.IO) { computeLiveFingerprint(target) }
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
    // 涂画模式下暂缓自动刷新，退出涂画时兑现
    LaunchedEffect(mode) {
        if (mode != LiveMode.DRAW && pendingReload) {
            pendingReload = false
            reloadKey++
        }
    }
    // 涂画完成一笔后，把 AI 可识别的涂画定位说明直接填入输入框（用户可继续补充修改要求）
    LaunchedEffect(brush.strokeCount, mode) {
        if (mode == LiveMode.DRAW && brush.strokeCount > 0) {
            val auto = requestText.isBlank() ||
                requestText.startsWith("【AI 可识别涂画标注】") ||
                requestText.startsWith("页面涂画标注")
            if (auto) requestText = brushPromptLine() + "修改要求："
        }
    }

    Column(modifier = modifier.padding(horizontal = if (fullscreen) 8.dp else 12.dp)) {
        if (!fullscreen) {
            // v0.1.66：直显页重新排列——顶部单行精简工具条（项目/页面 + 自动刷新 + 刷新），去除转 Python / 转 C 按钮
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
                            selectedFile != null -> "直显：${selectedFile.relPath}"
                            else -> "暂无 HTML 页面"
                        },
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                WorkbenchMiniButton(
                    text = if (autoReload) "自动刷新 开" else "自动刷新 关",
                    active = autoReload,
                    enabled = true,
                    onClick = { autoReload = !autoReload },
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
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
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新页面", tint = palette.textSub, modifier = Modifier.size(16.dp))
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
                                if (selectedRel != f.relPath) {
                                    selectedRel = f.relPath
                                    picks = emptyList()
                                    activePickId = 0
                                    requestText = ""
                                    brush.clear()
                                    pageError = ""
                                    mode = LiveMode.INTERACT
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        } else {
            // 全屏：隐藏顶部工作台信息与操作区，仅保留外层顶层悬浮「退出全屏」按钮，预览吃满剩余高度
            Spacer(Modifier.height(4.dp))
        }

        if (!hasPage) {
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
                    Text(
                        text = if (scanError.isNotBlank()) "直显页面读取失败" else "还没有可直显的页面",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = when {
                            scanError.isNotBlank() -> scanError
                            loading -> "正在扫描 Mychangwu…"
                            else -> "让 AI 先开发一个网页应用（如在 Mychangwu/应用 下写入 .html）后，这里会实时预览页面并支持点选元素、涂画标注发给 AI。"
                        },
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                    if (rootAbs.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "工作区：$rootAbs",
                            color = palette.textFaint,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PillChip(text = "重新扫描", selected = true, onClick = { refreshNonce++ })
                }
            }
        } else {
            // 预览框（本地虚拟源 WebView + 加载/错误态 + 涂画层）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp)),
            ) {
                MiaoLocalWebPreview(
                    rootDir = rootAbs,
                    relPath = selectedFile?.relPath.orEmpty(),
                    reloadKey = reloadKey,
                    pickMode = pickMode,
                    pickedSelectors = pickedSelectors,
                    bridge = bridge,
                    onWebViewCreated = { previewWebView = it },
                    onPageState = { loadingNow, error ->
                        pageLoading = loadingNow
                        if (error != null) pageError = error
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (pageLoading || pageError.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (pageError.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("页面加载失败", color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = pageError,
                                    color = palette.textSub,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                PillChip(text = "重试", selected = true, onClick = { pageError = ""; reloadKey++ })
                            }
                        } else {
                            Text("正在加载页面…", color = palette.textSub, fontSize = 12.sp)
                        }
                    }
                }
                if (mode == LiveMode.DRAW) {
                    BrushLayer(
                        state = brush,
                        liveColor = brushColor.color,
                        liveWidthPx = with(density) { brushWidthDp(brushWidthIndex).dp.toPx() },
                        modifier = Modifier
                            .fillMaxSize()
                            .brushGestures(
                                enabled = mode == LiveMode.DRAW,
                                state = brush,
                                color = { currentBrushColor.color },
                                widthPx = { with(density) { brushWidthDp(currentBrushWidth).dp.toPx() } },
                                onScrollBy = { dy -> previewWebView?.scrollBy(0, dy.roundToInt()) },
                            ),
                    )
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
                        Text(
                            text = if (picks.isEmpty()) {
                                if (pickMulti) "点选页面中的元素（可多选）" else "点选页面中的元素（单选）"
                            } else {
                                if (pickMulti) "继续点选 · 已选 ${picks.size} 项" else "已选 1 项 · 点其它元素可替换"
                            },
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(7.dp))

            // 模式切换 + 笔迹/多选状态
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                LiveMode.values().forEach { m ->
                    PillChip(
                        text = m.label,
                        selected = mode == m,
                        onClick = { mode = m },
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (!fullscreen && (picks.isNotEmpty() || brush.strokeCount > 0)) {
                    Text(
                        text = listOfNotNull(
                            picks.takeIf { it.isNotEmpty() }?.let { "已选 ${it.size} 项" },
                            brush.takeIf { it.strokeCount > 0 }?.let { "${it.strokeCount} 笔标注" },
                        ).joinToString(" · "),
                        color = palette.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 90.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                // v0.1.68：全屏/退出全屏按钮统一固定在模式行右侧（绿线位置）
                WorkbenchMiniButton(
                    text = if (fullscreen) "退出全屏" else "全屏",
                    active = true,
                    enabled = true,
                    onClick = onToggleFullscreen,
                )
            }
            if (mode == LiveMode.PICK) {
                Spacer(Modifier.height(5.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("点选方式", color = palette.textFaint, fontSize = 11.sp)
                    PillChip(
                        text = "单选",
                        selected = !pickMulti,
                        onClick = {
                            pickMulti = false
                            if (picks.size > 1) {
                                val keep = picks.firstOrNull { it.id == activePickId } ?: picks.first()
                                picks = listOf(keep)
                                activePickId = keep.id
                                requestText = keep.request
                            }
                        },
                    )
                    PillChip(
                        text = "多选",
                        selected = pickMulti,
                        onClick = { pickMulti = true },
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = if (pickMulti) "点多个元素逐项提要求" else "只保留最后选中的元素",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mode == LiveMode.DRAW) {
                Spacer(Modifier.height(5.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("颜色", color = palette.textFaint, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    BrushColor.entries.forEach { entry ->
                        val selected = entry == brushColor
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(26.dp)
                                .pressable(
                                    onClick = { brushColorName = entry.name },
                                    shape = CircleShape,
                                    scaleDown = 0.86f,
                                )
                                .clip(CircleShape)
                                .background(if (selected) entry.color.copy(alpha = 0.16f) else Color.Transparent)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) entry.color else palette.hairline,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .background(entry.color),
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    WorkbenchMiniButton(
                        text = "笔宽 ${brushWidthLabel(brushWidthIndex)}",
                        active = false,
                        enabled = true,
                        onClick = { brushWidthIndex = (brushWidthIndex + 1) % BRUSH_WIDTH_STEP_COUNT },
                    )
                    Spacer(Modifier.weight(1f))
                    WorkbenchMiniButton(
                        text = "撤销",
                        active = false,
                        enabled = brush.strokeCount > 0 || brush.livePoints.isNotEmpty(),
                        onClick = { brush.undo() },
                    )
                    Spacer(Modifier.width(5.dp))
                    WorkbenchMiniButton(
                        text = "清空",
                        active = false,
                        enabled = brush.strokeCount > 0,
                        onClick = { brush.clear() },
                    )
                }
            }
            // 点选多选：逐项列出已选元素与各自修改要求，点击某行切回编辑它，右侧 × 移除
            if (picks.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 104.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    picks.forEachIndexed { index, draft ->
                        val activeDraft = draft.id == activePickId
                        val rowShape = RoundedCornerShape(10.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (activeDraft) palette.primary.copy(alpha = 0.08f) else palette.text.copy(alpha = 0.03f),
                                    rowShape,
                                )
                                .border(
                                    1.dp,
                                    if (activeDraft) palette.primary.copy(alpha = 0.30f) else palette.hairline,
                                    rowShape,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .pressable(
                                        onClick = { selectDraft(draft) },
                                        shape = rowShape,
                                        scaleDown = 0.985f,
                                    )
                                    .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = palette.primary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.widthIn(min = 14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${draft.selector}${if (draft.text.isNotBlank()) " · ${draft.text.take(36)}" else ""}",
                                        color = palette.textSub,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = draft.request.ifBlank { "点此填写第 ${index + 1} 项修改要求…" },
                                        color = if (draft.request.isBlank()) palette.textFaint else palette.text,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .pressable(
                                        onClick = { removeDraft(draft.id) },
                                        shape = CircleShape,
                                        scaleDown = 0.84f,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "移除第 ${index + 1} 个选中元素",
                                    tint = palette.textFaint,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))

            // 修改要求输入 + 发送/完成
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val activeIndex = picks.indexOfFirst { it.id == activePickId }
                MiaoInput(
                    value = requestText,
                    onValueChange = { updateRequest(it) },
                    modifier = Modifier.weight(1f),
                    placeholder = when {
                        picks.isNotEmpty() -> "填写第 ${if (activeIndex >= 0) activeIndex + 1 else 1} 项的修改要求…"
                        brush.strokeCount > 0 -> "描述涂画区域要怎么改（可留空直接发送）…"
                        else -> "告诉 AI 怎么改这个页面…"
                    },
                    singleLine = false,
                    minHeight = 42.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = palette.text),
                )
                PillChip(
                    text = if (picks.isNotEmpty()) "完成（${picks.size}）" else "发送给 AI",
                    selected = true,
                    onClick = {
                        if (picks.isNotEmpty()) {
                            // 逐项校验：每个选中的元素都必须填写修改要求
                            val missing = picks.indexOfFirst { it.request.isBlank() }
                            if (missing >= 0) {
                                selectDraft(picks[missing])
                                vm.notify("第 ${missing + 1} 个选中元素还没填写修改要求")
                                return@PillChip
                            }
                            val count = picks.size
                            val prompt = buildString {
                                append("【开发工作台 · 开发直显】当前预览页面：").append(selectedRel.orEmpty()).append('\n')
                                if (count == 1) {
                                    append("请修改以下选中的页面元素：\n")
                                } else {
                                    append("请依次修改以下 ").append(count).append(" 个选中的页面元素：\n")
                                }
                                picks.forEachIndexed { idx, p ->
                                    val req = p.request.trim()
                                    if (req.startsWith("【AI 可识别控件】")) {
                                        append(idx + 1).append(". ").append(req).append('\n')
                                    } else {
                                        append(idx + 1).append(". 选中元素：").append(p.selector).append("（<").append(p.tag).append(">")
                                        if (p.text.isNotBlank()) append(" 文本：").append(p.text.take(80))
                                        append("）\n   修改要求：").append(req).append('\n')
                                    }
                                }
                                append(brushPromptLine())
                            }
                            vm.sendMessage(prompt)
                            picks = emptyList()
                            activePickId = 0
                            nextPickId = 1
                            requestText = ""
                            brush.clear()
                            mode = LiveMode.INTERACT
                            vm.notify(
                                if (count == 1) "已发送修改要求，回到主对话查看"
                                else "已完成 $count 项修改要求，回到主对话查看"
                            )
                            onBackToChat()
                            return@PillChip
                        }
                        val text = requestText.trim()
                        if (text.isBlank() && brush.strokeCount == 0) {
                            vm.notify("请先填写修改要求，或切换到「涂画」在页面上圈画标注")
                            return@PillChip
                        }
                        val prompt = buildString {
                            append("【开发工作台 · 开发直显】当前预览页面：").append(selectedRel.orEmpty()).append('\n')
                            val brushInfo = brushPromptLine()
                            if (text.startsWith("【AI 可识别涂画标注】") || text.startsWith("页面涂画标注")) {
                                append(text)
                            } else {
                                append(brushInfo)
                                append("修改要求：").append(text.ifBlank { "请按涂画圈出的位置优化页面样式与布局" })
                            }
                        }
                        vm.sendMessage(prompt)
                        requestText = ""
                        brush.clear()
                        mode = LiveMode.INTERACT
                        vm.notify("已发给 AI，正在开发直显页面")
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 涂画工具条小按钮（颜色/笔宽/撤销/清空）：紧凑尺寸，禁用态变淡不响应。 */
@Composable
private fun WorkbenchMiniButton(
    text: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .pressable(
                onClick = { if (enabled) onClick() },
                shape = shape,
                scaleDown = 0.93f,
            )
            .clip(shape)
            .background(if (active) palette.primary.copy(alpha = 0.14f) else palette.text.copy(alpha = 0.05f))
            .border(1.dp, palette.hairline, shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> palette.textFaint.copy(alpha = 0.55f)
                active -> palette.primary
                else -> palette.textSub
            },
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ============================================================
// 本地页面预览（参考 Aiqyll LiveDevWebView 的生命周期与导航拦截，改用虚拟 https 源 + 拦截请求）
// ============================================================

private const val PREVIEW_HOST = "muyun.local"

/** 把 Mychangwu 内的相对路径编码成虚拟 https 地址（相对 css/js/图片也解析到同一虚拟源）。 */
private fun previewUrlFor(relPath: String): String {
    val encoded = relPath.replace('\\', '/').split('/')
        .filter { it.isNotBlank() }
        .joinToString("/") { Uri.encode(it) }
    return "https://$PREVIEW_HOST/$encoded"
}

private fun previewMimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
    "html", "htm" -> "text/html"
    "css" -> "text/css"
    "js", "mjs" -> "application/javascript"
    "json", "webmanifest" -> "application/json"
    "svg" -> "image/svg+xml"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "ico" -> "image/x-icon"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "ttf" -> "font/ttf"
    "otf" -> "font/otf"
    "mp3" -> "audio/mpeg"
    "mp4" -> "video/mp4"
    "webm" -> "video/webm"
    "wasm" -> "application/wasm"
    "xml" -> "application/xml"
    "txt", "md" -> "text/plain"
    else -> "application/octet-stream"
}

/**
 * 拦截虚拟源 https://muyun.local/ 下的全部请求并从 Mychangwu 目录读取真实文件。
 * 不依赖 file:// 访问（Android 11+ 的 WebView 对公共存储 / 中文路径的 file:// 经常直接白屏），
 * 相对路径的 CSS / JS / 图片 / 字体同样走这里；外部域名返回 null 交给 WebView 正常联网加载。
 */
private fun localAssetResponse(rootDir: String, uri: Uri): WebResourceResponse? {
    if (!uri.host.equals(PREVIEW_HOST, ignoreCase = true)) return null
    fun notFound(msg: String) = WebResourceResponse(
        "text/plain",
        "utf-8",
        404,
        "Not Found",
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(msg.toByteArray()),
    )
    val encodedPath = uri.encodedPath.orEmpty().trimStart('/')
    val rel = runCatching { Uri.decode(encodedPath) }.getOrDefault(encodedPath)
    val root = runCatching { File(rootDir).canonicalFile }.getOrNull() ?: return notFound("工作区不存在")
    val target = if (rel.isNotBlank()) runCatching { File(root, rel).canonicalFile }.getOrNull() else null
    val inside = target != null && (target.path == root.path || target.path.startsWith(root.path + File.separator))
    if (!inside || target == null || !target.isFile) return notFound("文件不存在：$rel")
    val mime = previewMimeOf(target.name)
    val encoding = if (
        mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") ||
        mime.contains("svg") || mime.contains("xml")
    ) "utf-8" else null
    return runCatching {
        WebResourceResponse(
            mime,
            encoding,
            200,
            "OK",
            mapOf("Cache-Control" to "no-store"),
            target.inputStream().buffered(),
        )
    }.getOrNull()
}

@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
private fun MiaoLocalWebPreview(
    rootDir: String,
    relPath: String,
    reloadKey: Int,
    pickMode: Boolean,
    pickedSelectors: List<String>,
    bridge: WorkbenchPickBridge,
    onPageState: (loading: Boolean, error: String?) -> Unit,
    modifier: Modifier = Modifier,
    onWebViewCreated: (WebView) -> Unit = {},
) {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val currentPickMode by rememberUpdatedState(pickMode)
    val currentPickedSelectors by rememberUpdatedState(pickedSelectors)
    val currentOnPageState by rememberUpdatedState(onPageState)
    val currentRootDir by rememberUpdatedState(rootDir)
    val url = remember(relPath) { previewUrlFor(relPath) }
    var carryScrollY by remember { mutableIntStateOf(0) }
    var carryScrollValid by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.loadWithOverviewMode = false
            settings.useWideViewPort = false
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.setSupportZoom(false)
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(android.graphics.Color.WHITE)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    localAssetResponse(currentRootDir, request.url)

                private fun allowNav(uri: Uri?): Boolean {
                    if (uri == null) return false
                    val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
                    return uri.host.equals(PREVIEW_HOST, ignoreCase = true) || scheme == "about" || scheme == "javascript" || scheme == "data" || scheme == "blob"
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !allowNav(request.url)

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(view: WebView, target: String?): Boolean =
                    !allowNav(target?.let { runCatching { Uri.parse(it) }.getOrNull() })

                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    handler.post { currentOnPageState(true, null) }
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    view.evaluateJavascript(
                        if (currentPickMode) PICKER_INSTALL_JS else PICKER_UNINSTALL_JS,
                        null,
                    )
                    // 页面刷新/首次加载后按当前已选项恢复选择框（多选保留全部、单选仅当前项）
                    if (currentPickMode) {
                        view.evaluateJavascript(syncPicksJs(currentPickedSelectors), null)
                    }
                    if (carryScrollValid && carryScrollY > 0) {
                        val y = carryScrollY
                        carryScrollValid = false
                        view.evaluateJavascript("(function(){try{window.scrollTo(0,$y);}catch(e){}})();", null)
                    }
                    handler.post { currentOnPageState(false, null) }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame) {
                        handler.post { currentOnPageState(false, "页面加载失败：${error.description}") }
                    }
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                        handler.post { currentOnPageState(false, "无法打开页面文件（${errorResponse.statusCode}）") }
                    }
                }
            }
            addJavascriptInterface(bridge, BRIDGE_NAME)
        }
    }

    LaunchedEffect(url, reloadKey) {
        currentOnPageState(true, null)
        val hadPage = !webView.url.isNullOrBlank() && !webView.url.orEmpty().startsWith("about")
        if (hadPage) {
            // 先读旧页滚动位置再加载：AI 写盘后的自动刷新不把用户顶回页首
            webView.evaluateJavascript("(function(){return String(window.scrollY||0);})();") { raw ->
                carryScrollY = raw?.trim()?.trim('"')?.toFloatOrNull()?.toInt() ?: 0
                carryScrollValid = true
                webView.loadUrl(url)
            }
        } else {
            webView.loadUrl(url)
        }
    }
    var lastPickMode by remember { mutableStateOf(false) }
    LaunchedEffect(pickMode, pickedSelectors) {
        // 点选模式屏蔽 WebView 焦点并收起键盘（JS 层再拦按下/聚焦，双保险防止点输入框弹键盘）
        if (pickMode != lastPickMode) {
            lastPickMode = pickMode
            if (pickMode) {
                runCatching {
                    webView.clearFocus()
                    webView.isFocusable = false
                    webView.isFocusableInTouchMode = false
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                    imm?.hideSoftInputFromWindow(webView.windowToken, 0)
                }
            } else {
                runCatching {
                    webView.isFocusable = true
                    webView.isFocusableInTouchMode = true
                }
            }
        }
        webView.evaluateJavascript(if (pickMode) PICKER_INSTALL_JS else PICKER_UNINSTALL_JS, null)
        if (pickMode) webView.evaluateJavascript(syncPicksJs(pickedSelectors), null)
    }
    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.removeJavascriptInterface(BRIDGE_NAME)
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.destroy()
            }
        }
    }
    AndroidView(factory = { webView.also { onWebViewCreated(it) } }, modifier = modifier)
}
