package com.muyun.miao.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.BuiltinEnv
import com.muyun.miao.core.dev.DevEnvironment
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.EnvInstallProgress
import com.muyun.miao.core.dev.EnvRecord
import com.muyun.miao.core.dev.LinuxEnv
import com.muyun.miao.core.util.FileLogger
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 内置真实开发环境（v0.1.22）：
 * - 底层是 APK 内置的 Alpine Linux 3.21（PRoot，离线释放），可运行真实 apk / shell / java / node / python；
 * - 四套环境（Android 应用开发 / 快速开发工具 / 逆向开发 / 编译 APK 与其他内容）在真实 Linux 容器内安装；
 * - 统一目录 MuyunData/环境 记录 manifest.json 与 工具清单.md，支持逐项自定义删除。
 */
@Composable
fun SettingsEnvScreen(
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<EnvRecord>>(emptyList()) }
    var totalBytes by remember { mutableStateOf(0L) }
    var linuxReady by remember { mutableStateOf(false) }
    var linuxBusy by remember { mutableStateOf(false) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var busyLabel by remember { mutableStateOf("") }
    var lastOutput by remember { mutableStateOf("") }
    // v0.1.58：环境检测信息默认收缩，点击标题栏展开/收起
    var outputExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(lastOutput) { if (lastOutput.isNotBlank()) outputExpanded = false }
    var deleteTarget by remember { mutableStateOf<EnvRecord?>(null) }
    val envProgress by DevEnvironment.progress.collectAsState()
    var localPick by remember { mutableStateOf<Pair<File, String>?>(null) }
    var localName by remember { mutableStateOf("") }
    var localAsEnv by remember { mutableStateOf(true) }
    var localExtract by remember { mutableStateOf(true) }
    var localImporting by remember { mutableStateOf(false) }
    // v0.1.74：自定义导出目录 / 自定义导入目录（真实环境包）
    var pendingExport by remember { mutableStateOf<EnvRecord?>(null) }
    var importTreeUri by remember { mutableStateOf<Uri?>(null) }
    var importDirName by remember { mutableStateOf("") }
    var importArchives by remember { mutableStateOf<List<ImportArchive>>(emptyList()) }
    // v0.1.75：多选导出 / 多选导入
    var selectMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingExportList by remember { mutableStateOf<List<EnvRecord>>(emptyList()) }
    var importSelected by remember { mutableStateOf<Set<String>>(emptySet()) }

    val exportDirLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val rec = pendingExport
        val batch = pendingExportList
        pendingExport = null
        pendingExportList = emptyList()
        if (uri == null) {
            if (rec != null || batch.isNotEmpty()) vm.notify("已取消导出")
            return@rememberLauncherForActivityResult
        }
        if (rec == null && batch.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            if (batch.isNotEmpty()) {
                vm.notify("正在批量导出 ${batch.size} 个环境/工具…")
                val msgs = withContext(Dispatchers.IO) {
                    batch.map { item ->
                        val res = runCatching {
                            val ws = DevWorkspace.resolveRoot(context).first
                            DevEnvironment.exportRecord(context, ws, item, uri)
                        }.getOrElse { com.muyun.miao.core.dev.EnvOpResult(false, "导出失败：${it.message ?: "未知错误"}") }
                        FileLogger.i("Env", "多选导出 ${item.name}: ${res.message}")
                        res.message
                    }
                }
                val ok = msgs.count { it.startsWith("已导出") }
                lastOutput = msgs.joinToString("\n")
                vm.notify("多选导出完成：$ok/${batch.size} 个成功，详见运行日志")
            } else {
                val item = rec!!
                vm.notify("正在导出真实环境「${item.name}」…")
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val ws = DevWorkspace.resolveRoot(context).first
                        DevEnvironment.exportRecord(context, ws, item, uri)
                    }.getOrElse { com.muyun.miao.core.dev.EnvOpResult(false, "导出失败：${it.message ?: "未知错误"}") }
                }
                lastOutput = res.message
                FileLogger.i("Env", "导出 ${item.name}: ${res.message}")
                vm.notify(res.message.take(160))
            }
            refresh++
        }
    }

    val importDirLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val scanned = withContext(Dispatchers.IO) { runCatching { listImportArchives(context, uri) }.getOrNull() }
            if (scanned == null || scanned.second.isEmpty()) {
                vm.notify("所选目录中没有可导入的 .zip 环境包")
                return@launch
            }
            importTreeUri = uri
            importDirName = scanned.first
            importArchives = scanned.second
        }
    }

    fun taskBusyGuard(): Boolean {
        if (envProgress.active) {
            vm.notify("已有环境安装/下载任务进行中，可在上方进度条取消或等待完成")
            return true
        }
        return false
    }

    val localFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    runCatching {
                        val display = queryDisplayName(context, uri) ?: "local-import"
                        val safe = display.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "local-import" }
                        val tmp = File(context.cacheDir, "local_env_${System.currentTimeMillis()}_$safe")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().buffered().use { output -> input.copyTo(output, 64 * 1024) }
                        } ?: error("无法读取所选文件")
                        tmp to display
                    }.getOrNull()
                }
                if (picked != null) {
                    localPick = picked
                    localName = picked.second.substringBeforeLast('.').ifBlank { picked.second }
                    localAsEnv = true
                    val low = picked.second.lowercase()
                    localExtract = low.endsWith(".zip") || low.endsWith(".tar.gz") || low.endsWith(".tgz")
                } else {
                    vm.notify("读取本地文件失败")
                }
            }
        }
    }

    fun installLocalPicked() {
        val picked = localPick ?: return
        if (busyKey != null || linuxBusy || envProgress.active) {
            vm.notify("已有环境安装/下载任务进行中，请等待完成或先取消")
            return
        }
        val nameToUse = localName.trim().ifBlank { picked.second.substringBeforeLast('.').ifBlank { picked.second } }
        localImporting = true
        busyKey = "__local__"
        busyLabel = "正在从本地一键导入环境/工具…"
        lastOutput = ""
        scope.launch {
            var msg = "本地导入失败"
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val ws = DevWorkspace.resolveRoot(context).first
                        // v0.1.74：真实环境导出包 → 直接还原安装；普通 zip/脚本 → 原有本地环境导入
                        if (DevEnvironment.isMuyunEnvArchive(picked.first)) {
                            DevEnvironment.importExportedArchive(context, ws, picked.first, picked.second)
                        } else {
                            DevEnvironment.installFromLocalFile(
                                context = context,
                                workspaceRoot = ws,
                                name = nameToUse,
                                sourceFile = picked.first,
                                envKey = "local",
                                asEnvironment = localAsEnv,
                                extractArchive = localExtract,
                            )
                        }
                    }.getOrNull()
                }
                msg = result?.message ?: "本地导入失败"
                FileLogger.i("Env", "本地文件导入 ${picked.second}: $msg")
                lastOutput = msg
            } finally {
                localImporting = false
                busyKey = null
                busyLabel = ""
                runCatching { picked.first.delete() }
                localPick = null
                vm.notify(msg.lineSequence().firstOrNull()?.take(80) ?: "本地导入失败")
                refresh++
            }
        }
    }

    suspend fun doImportOne(tree: Uri, candidate: ImportArchive): String {
        return withContext(Dispatchers.IO) {
            val result = runCatching {
                val tmp = copyImportDocToCache(context, tree, candidate) ?: error("无法读取所选文件")
                try {
                    val ws = DevWorkspace.resolveRoot(context).first
                    if (DevEnvironment.isMuyunEnvArchive(tmp)) {
                        DevEnvironment.importExportedArchive(context, ws, tmp, candidate.name)
                    } else {
                        DevEnvironment.installFromLocalFile(
                            context = context,
                            workspaceRoot = ws,
                            name = candidate.name.substringBeforeLast('.').ifBlank { candidate.name },
                            sourceFile = tmp,
                            envKey = "local",
                            asEnvironment = true,
                            extractArchive = true,
                        )
                    }
                } finally {
                    runCatching { tmp.delete() }
                }
            }.getOrNull()
            result?.message ?: "从导入目录安装失败：${candidate.name}"
        }
    }

    /** 多选/单选导入：顺序还原安装每个环境包（v0.1.75 支持批量）。 */
    fun importArchivesFromDir(candidates: List<ImportArchive>) {
        val tree = importTreeUri ?: return
        if (candidates.isEmpty()) return
        if (localImporting || busyKey != null || linuxBusy || envProgress.active) {
            vm.notify("已有环境任务进行中，请等待完成或先取消")
            return
        }
        localImporting = true
        busyKey = "__import__"
        lastOutput = ""
        importArchives = emptyList()
        importSelected = emptySet()
        scope.launch {
            val msgs = mutableListOf<String>()
            try {
                candidates.forEachIndexed { index, candidate ->
                    busyLabel = "正在导入 ${index + 1}/${candidates.size}：${candidate.name}"
                    val msg = doImportOne(tree, candidate)
                    msgs += msg
                    FileLogger.i("Env", "导入目录 ${candidate.name}: $msg")
                }
                lastOutput = msgs.joinToString("\n")
            } finally {
                localImporting = false
                busyKey = null
                busyLabel = ""
                val ok = msgs.count { it.startsWith("已") }
                vm.notify(if (candidates.size == 1) msgs.firstOrNull()?.lineSequence()?.firstOrNull()?.take(140) ?: "导入完成" else "多选导入完成：$ok/${candidates.size} 个成功")
                refresh++
            }
        }
    }

    fun toggleSelect(key: String) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun allSelectableKeys(): Set<String> {
        val builtinKeys = DevEnvironment.builtinEnvs
            .filter { LinuxEnv.isEnvInstalled(context, it.key) && linuxReady }
            .map { "env-${it.key}" }
        val recordKeys = items.filterNot { it.kind == "environment" && DevEnvironment.isLiteKey(it.envKey) }.map { it.id }
        return (builtinKeys + recordKeys).toSet()
    }

    fun startBatchExport() {
        if (selectedKeys.isEmpty()) {
            vm.notify("请先勾选要导出的环境 / 工具")
            return
        }
        val records = selectedKeys.mapNotNull { key ->
            if (key.startsWith("env-")) {
                val envKey = key.removePrefix("env-")
                val env = DevEnvironment.builtin(envKey) ?: return@mapNotNull null
                items.firstOrNull { it.kind == "environment" && it.envKey == envKey } ?: EnvRecord(
                    id = key,
                    name = env.name,
                    envKey = envKey,
                    kind = "environment",
                    entry = "linux:alpine",
                    source = "built-in-linux",
                    sizeBytes = 0L,
                    note = env.desc,
                )
            } else {
                items.firstOrNull { it.id == key }
            }
        }
        if (records.isEmpty()) {
            vm.notify("所选环境/工具不可导出")
            return
        }
        pendingExportList = records
        runCatching { exportDirLauncher.launch(null) }
            .onFailure { pendingExportList = emptyList(); vm.notify("无法打开导出目录选择器") }
    }

    LaunchedEffect(refresh) {
        loading = true
        val computed = withContext(Dispatchers.IO) {
            runCatching {
                val ws = DevWorkspace.resolveRoot(context).first
                val list = DevEnvironment.refreshSizes(context, ws)
                list to DevEnvironment.totalBytes(ws)
            }.getOrDefault(emptyList<EnvRecord>() to 0L)
        }
        items = computed.first
        totalBytes = computed.second
        linuxReady = withContext(Dispatchers.IO) { LinuxEnv.isInstalled(context) }
        loading = false
    }

    fun initLinux() {
        if (linuxBusy) return
        if (taskBusyGuard()) return
        linuxBusy = true
        lastOutput = ""
        scope.launch {
            var msg = "Linux 环境初始化失败"
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { DevEnvironment.ensureLinuxBase(context) }.getOrNull()
                }
                msg = result?.message ?: "Linux 环境初始化失败"
                lastOutput = msg
            } finally {
                linuxBusy = false
                vm.notify(msg.lineSequence().firstOrNull()?.take(80) ?: "Linux 环境初始化失败")
                refresh++
            }
        }
    }

    fun clearIncompleteDownloads() {
        if (envProgress.active) {
            vm.notify("当前有环境安装任务进行中，请先等待完成或取消后再清理")
            return
        }
        busyKey = "__clear__"
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    DevEnvironment.clearIncompleteDownloads(context, DevWorkspace.resolveRoot(context).first)
                }.getOrNull()
            }
            busyKey = null
            lastOutput = r?.message ?: "清理未完成下载失败"
            vm.notify(r?.message ?: "清理未完成下载失败")
            refresh++
        }
    }

    fun testLinux() {
        if (linuxBusy || busyKey != null) return
        if (taskBusyGuard()) return
        busyKey = "__linux__"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ws = DevWorkspace.resolveRoot(context).first
                    LinuxEnv.checkSandbox(context, ws)
                }.getOrNull()
            }
            busyKey = null
            lastOutput = result?.output ?: "沙箱检测运行失败"
        }
    }

    fun installBuiltin(key: String, force: Boolean = false) {
        if (busyKey != null || linuxBusy) return
        if (taskBusyGuard()) return
        busyKey = key
        busyLabel = "正在真实 Linux 容器内安装（实时进度见上方进度条，可随时取消）…"
        lastOutput = ""
        scope.launch {
            var msg = "安装失败"
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val ws = DevWorkspace.resolveRoot(context).first
                        DevEnvironment.installBuiltin(context, ws, key, force)
                    }.getOrNull()
                }
                msg = result?.message ?: "安装失败"
                lastOutput = msg
            } finally {
                busyKey = null
                busyLabel = ""
                vm.notify(msg.lineSequence().firstOrNull()?.take(80) ?: "安装失败")
                refresh++
            }
        }
    }

    fun callRecord(record: EnvRecord) {
        if (busyKey != null || linuxBusy) return
        if (taskBusyGuard()) return
        busyKey = record.id
        scope.launch {
            var msg = "调用失败"
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val ws = DevWorkspace.resolveRoot(context).first
                        val target = if (record.kind == "environment") record.envKey else record.name
                        DevEnvironment.call(context, ws, target)
                    }.getOrNull()
                }
                msg = result?.message ?: "调用失败"
                lastOutput = msg
            } finally {
                busyKey = null
                vm.notify(msg.lineSequence().take(2).joinToString(" ").take(100))
                refresh++
            }
        }
    }

    SettingsPage(
        title = "内置环境",
        subtitle = "Alpine 3.21 · 默认开发环境已就绪 · 其他按需安装",
        onBack = onBack,
        tourAnchor = "settings.env",
    ) {
        // 真实 Linux 基础环境卡
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("真实 Linux 基础环境 · Alpine 3.21", color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "离线释放 · 容器挂载工作区与安卓共享存储",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillChip(text = if (linuxReady) "Linux 已就绪" else "Linux 未初始化", selected = linuxReady, onClick = { refresh++ })
                PillChip(text = if (loading) "占用 …" else "记录 ${items.count { !(it.kind == "environment" && DevEnvironment.isLiteKey(it.envKey)) }} 项 · ${DevWorkspace.sizeLabel(totalBytes)}", selected = false, onClick = { refresh++ })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillChip(
                    text = when {
                        linuxBusy -> "初始化中…"
                        linuxReady -> "重新释放 rootfs"
                        else -> "初始化 Linux 环境"
                    },
                    selected = true,
                    onClick = { initLinux() },
                )
                if (linuxReady) {
                    PillChip(
                        text = if (busyKey == "__linux__") "检测中…" else "检测沙箱挂载与读写",
                        selected = false,
                        onClick = { testLinux() },
                    )
                }
                PillChip(
                    text = if (busyKey == "__clear__") "清理中…" else "清理未完成下载",
                    selected = false,
                    onClick = { if (busyKey != "__clear__") clearIncompleteDownloads() },
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = "开发环境默认离线就绪；其余环境按需安装，详情默认收起。",
                color = palette.textSub,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
            )
            if (busyKey != null && busyKey != "__linux__" && busyLabel.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(busyLabel, color = palette.primary, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
            if (lastOutput.isNotBlank()) {
                val clipboard = LocalClipboardManager.current
                val isError = lastOutput.contains("失败") || lastOutput.contains("错误") || lastOutput.contains("error", ignoreCase = true)
                val firstLine = lastOutput.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.text.copy(alpha = 0.05f))
                        .border(1.dp, palette.hairline, RoundedCornerShape(12.dp)),
                ) {
                    // 收缩标题栏：默认只显示摘要行，点击展开/收起完整检测信息
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { outputExpanded = !outputExpanded }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isError) "检测信息 · 报错日志" else "检测信息",
                                color = if (isError) palette.danger else palette.textSub,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (!outputExpanded && firstLine.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = firstLine.take(60) + if (firstLine.length > 60 || lastOutput.contains('\n')) "…" else "",
                                    color = palette.textFaint,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (outputExpanded) "收起 ▴" else "展开 ▾",
                            color = palette.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (outputExpanded) {
                        Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
                            if (isError) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "报错日志详情",
                                        color = palette.danger,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    PillChip(
                                        text = "点击复制报错原因",
                                        selected = false,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(lastOutput))
                                            vm.notify("已复制报错日志，可直接粘贴排查")
                                        },
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            Text(
                                text = if (lastOutput.length <= 6000) lastOutput else "…（前部省略，完整日志点击复制）…\n" + lastOutput.takeLast(5800),
                                color = if (isError) palette.danger else palette.textSub,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
        // 实时下载/安装进度卡：进度条 + 当前阶段 + 大文件字节数 + 取消按钮
        if (envProgress.active) {
            Spacer(Modifier.height(12.dp))
            EnvProgressCard(
                progress = envProgress,
                onCancel = { DevEnvironment.cancelActiveTask() },
            )
        }
        Spacer(Modifier.height(14.dp))
        // 本地一键添加安装：离线导入 zip / tar.gz / 脚本 / 二进制到统一环境目录，避免等待联网下载
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.success.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Folder,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("本地导入环境 / 工具", color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "真实环境包还原安装 · 普通 zip/脚本导入到 环境/local/ · 可选导入目录",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillChip(
                    text = if (localImporting) "正在导入…" else "选择本地文件导入",
                    selected = true,
                    onClick = {
                        if (!localImporting && !taskBusyGuard()) {
                            runCatching { localFileLauncher.launch(arrayOf("*/*")) }
                                .onFailure { vm.notify("无法打开文件选择器") }
                        }
                    },
                )
                PillChip(
                    text = "选择导入目录",
                    selected = false,
                    onClick = {
                        if (!localImporting && !taskBusyGuard()) {
                            runCatching { importDirLauncher.launch(null) }
                                .onFailure { vm.notify("无法打开目录选择器") }
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        // v0.1.75：多选导出工具条
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillChip(
                text = if (selectMode) "退出多选" else "多选导出",
                selected = selectMode,
                onClick = {
                    selectMode = !selectMode
                    if (!selectMode) selectedKeys = emptySet()
                },
            )
            if (selectMode) {
                PillChip(text = "全选", selected = false, onClick = {
                    selectedKeys = allSelectableKeys()
                })
                PillChip(text = "清空", selected = false, onClick = { selectedKeys = emptySet() })
                PillChip(
                    text = if (localImporting || busyKey != null) "导出中…" else "导出所选(${selectedKeys.size})",
                    selected = selectedKeys.isNotEmpty(),
                    onClick = {
                        if (!localImporting && busyKey == null && !taskBusyGuard()) startBatchExport()
                    },
                )
            }
        }
        if (selectMode) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "勾选多个内置环境 / 已安装条目后点「导出所选」，一次性导出真实环境包到自定义目录（每项一个 zip，可再次导入安装）。",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        SettingsGroupLabel("可选内置环境（真实 Alpine Linux 内按需安装）")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DevEnvironment.builtinEnvs.forEach { env ->
                val ready = LinuxEnv.isEnvInstalled(context, env.key)
                val record = items.firstOrNull { it.kind == "environment" && it.envKey == env.key }
                BuiltinEnvCard(
                    env = env,
                    record = record,
                    ready = ready && linuxReady,
                    busy = busyKey == env.key || DevEnvironment.isAutoInstalling(env.key),
                    selected = selectMode && ("env-${env.key}" in selectedKeys),
                    onToggleSelect = if (selectMode) ({ toggleSelect("env-${env.key}") }) else null,
                    onInstall = { installBuiltin(env.key, force = ready && linuxReady) },
                    onExport = if (ready && linuxReady) {
                        {
                            pendingExport = record ?: EnvRecord(
                                id = "env-${env.key}",
                                name = env.name,
                                envKey = env.key,
                                kind = "environment",
                                entry = "linux:alpine",
                                source = "built-in-linux",
                                sizeBytes = 0L,
                                note = env.desc,
                            )
                            runCatching { exportDirLauncher.launch(null) }
                                .onFailure { pendingExport = null; vm.notify("无法打开导出目录选择器") }
                        }
                    } else null,
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("已安装与已登记（点击展开详情）")
        // v0.1.58：开发环境 lite 默认就绪，不作为可删除的安装条目展示（记录仍保留在清单中）
        val visibleItems = items.filterNot { it.kind == "environment" && DevEnvironment.isLiteKey(it.envKey) }
        if (visibleItems.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 3.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (loading) "读取中…" else "还没有安装任何环境或工具。先初始化真实 Linux 环境，再安装上方内置环境，或让 AI 在对话中通过 env_install 下载/登记工具到统一目录。",
                    color = palette.textSub,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                )
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = 5.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) {
                visibleItems.forEachIndexed { index, record ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    EnvRecordRow(
                        record = record,
                        busy = busyKey == record.id,
                        selected = selectMode && (record.id in selectedKeys),
                        onToggleSelect = if (selectMode) ({ toggleSelect(record.id) }) else null,
                        onRun = { callRecord(record) },
                        onExport = {
                            pendingExport = record
                            runCatching { exportDirLauncher.launch(null) }
                                .onFailure { pendingExport = null; vm.notify("无法打开导出目录选择器") }
                        },
                        onDelete = { deleteTarget = record },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "统一存放在 MuyunData/环境；导出内置环境会打包真实 Alpine 文件（可自定义导出目录），导出包可通过「选择导入目录」或本地文件再次导入安装。",
            color = palette.textFaint,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    localPick?.let { picked ->
        val origName = picked.second
        val low = origName.lowercase()
        val archiveLike = low.endsWith(".zip") || low.endsWith(".tar.gz") || low.endsWith(".tgz")
        AlertDialog(
            onDismissRequest = {
                if (!localImporting) {
                    runCatching { picked.first.delete() }
                    localPick = null
                }
            },
            properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, decorFitsSystemWindows = false),
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("本地一键添加安装", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.muyun.miao.ui.common.AppDialogBackGuard {
                        if (!localImporting) {
                            runCatching { picked.first.delete() }
                            localPick = null
                        }
                    }
                    Text(
                        text = "本地文件：$origName（${DevWorkspace.sizeLabel(picked.first.length())}）",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    MiaoInput(
                        value = localName,
                        onValueChange = { if (it.length <= 40) localName = it },
                        placeholder = "名称（显示在环境/工具列表）",
                        singleLine = true,
                        minHeight = 40.dp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("类型", color = palette.textSub, fontSize = 11.5.sp)
                        PillChip(text = "本地环境", selected = localAsEnv, onClick = { localAsEnv = true })
                        PillChip(text = "工具", selected = !localAsEnv, onClick = { localAsEnv = false })
                    }
                    if (archiveLike) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("压缩包", color = palette.textSub, fontSize = 11.5.sp)
                            PillChip(text = "自动解压安装", selected = localExtract, onClick = { localExtract = true })
                            PillChip(text = "仅登记文件", selected = !localExtract, onClick = { localExtract = false })
                        }
                    }
                    Text(
                        text = if (archiveLike && localExtract) {
                            "将解压到 环境/local/<名称>/，自动识别 run.sh / start.sh / main.py / main.js 等启动脚本并登记，可直接在 AI 环境调用或终端使用。"
                        } else {
                            "将复制到 环境/local/ 并登记，自动添加可执行权限；离线可用，无需等待下载。"
                        },
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { installLocalPicked() }, enabled = !localImporting && localName.isNotBlank()) {
                    Text(if (localImporting) "正在安装…" else "一键安装", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (!localImporting) {
                        runCatching { picked.first.delete() }
                        localPick = null
                    }
                }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }

    if (importArchives.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {
                importArchives = emptyList()
                importSelected = emptySet()
            },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("从「$importDirName」多选导入", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "勾选要导入安装的环境包（可多选）：真实环境导出包会还原安装（内置环境恢复 rootfs 并写入安装标记）；普通 zip 按本地环境解压登记。",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip(text = "全选", selected = false, onClick = {
                            importSelected = importArchives.map { it.docId }.toSet()
                        })
                        PillChip(text = "清空", selected = false, onClick = { importSelected = emptySet() })
                    }
                    importArchives.forEach { item ->
                        val rowShape = RoundedCornerShape(12.dp)
                        val on = item.docId in importSelected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .clickable {
                                    importSelected = if (on) importSelected - item.docId else importSelected + item.docId
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SelectCheck(selected = on, onClick = {
                                importSelected = if (on) importSelected - item.docId else importSelected + item.docId
                            })
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(DevWorkspace.sizeLabel(item.size), color = palette.textFaint, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = importSelected.isNotEmpty(),
                    onClick = {
                        val chosen = importArchives.filter { it.docId in importSelected }
                        importArchivesFromDir(chosen)
                    },
                ) {
                    Text("导入所选(${importSelected.size})", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    importArchives = emptyList()
                    importSelected = emptySet()
                }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除环境 / 工具", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (target.kind == "environment") {
                        "确定移除内置环境「${target.name}」的安装记录吗？\n共享的真实 Alpine Linux 基础环境会保留，之后可重新安装；同时更新 manifest.json 与 工具清单.md。"
                    } else {
                        "确定删除「${target.name}」（${target.kindLabel} · ${DevWorkspace.sizeLabel(target.sizeBytes)}）吗？\n将删除它的文件并同步更新 manifest.json 与 工具清单.md，删除后不可恢复。"
                    },
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val ws = DevWorkspace.resolveRoot(context).first
                                DevEnvironment.remove(context, ws, target.id)
                            }.getOrNull()
                        }
                        vm.notify(result?.message ?: "删除失败")
                        refresh++
                    }
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun EnvProgressCard(
    progress: EnvInstallProgress,
    onCancel: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.primary.copy(alpha = 0.07f))
            .border(1.dp, palette.primary.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = progress.title.ifBlank { "内置环境任务" },
                    color = palette.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = progress.stage.ifBlank { "处理中…" },
                    color = palette.textSub,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.width(8.dp))
            PillChip(
                text = if (progress.canCancel) "取消下载" else "正在取消…",
                selected = progress.canCancel,
                onClick = { if (progress.canCancel) onCancel() },
            )
        }
        Spacer(Modifier.height(9.dp))
        LinearProgressIndicator(
            progress = { progress.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
            color = palette.primary,
            trackColor = palette.text.copy(alpha = 0.08f),
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (progress.bytesTotal > 0) {
                    "${DevWorkspace.sizeLabel(progress.bytesDone)} / ${DevWorkspace.sizeLabel(progress.bytesTotal)} · ${(progress.progress * 100).toInt().coerceIn(0, 100)}%"
                } else {
                    "${(progress.progress * 100).toInt().coerceIn(0, 100)}%"
                },
                color = palette.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "取消会中断下载并清理临时文件",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
        }
        if (progress.logTail.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.text.copy(alpha = 0.04f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    text = progress.logTail.lines().takeLast(4).joinToString("\n").take(480),
                    color = palette.textSub,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

@Composable
private fun BuiltinEnvCard(
    env: BuiltinEnv,
    record: EnvRecord?,
    ready: Boolean,
    busy: Boolean,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onInstall: () -> Unit,
    onExport: (() -> Unit)? = null,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    // v0.1.64：环境使用详情默认折叠，展开后才显示描述、体积、包含工具等
    var expanded by remember(env.key) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.78f))
            .border(1.dp, if (ready) palette.primary.copy(alpha = 0.28f) else palette.hairline, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onToggleSelect != null) {
                SelectCheck(selected = selected, onClick = onToggleSelect)
                Spacer(Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.primary.copy(alpha = 0.11f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Layers,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = env.name,
                        color = palette.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background((if (ready) palette.success else palette.text).copy(alpha = if (ready) 0.12f else 0.06f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (ready) "已安装" else "未安装",
                            color = if (ready) palette.success else palette.textFaint,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = env.subtitle,
                    color = palette.textSub,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (expanded) "收起详情 ▴" else "详情 ▾",
                color = palette.primary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            if (ready && onExport != null) {
                PillChip(text = "导出", selected = false, onClick = onExport)
                Spacer(Modifier.width(6.dp))
            }
            PillChip(
                text = when {
                    busy -> "安装中…"
                    ready -> "重新安装"
                    else -> "安装"
                },
                selected = true,
                onClick = onInstall,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            Spacer(Modifier.height(7.dp))
            Text(env.desc, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 17.sp)
            if (env.tools.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "包含：${env.tools.joinToString(" · ")}",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    if (env.approxSize.isNotBlank()) append("体积：${env.approxSize} · ")
                    append("调用：env_call name=${env.key}")
                    if (ready && record != null) append(" · 已校验就绪")
                },
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun EnvRecordRow(
    record: EnvRecord,
    busy: Boolean,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onRun: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    val time = remember(record.installedAt) {
        if (record.installedAt > 0) SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(record.installedAt)) else "—"
    }
    // v0.1.64：已安装环境/工具详情默认折叠，点击行展开入口/来源/时间与操作
    var expanded by remember(record.id) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (onToggleSelect != null) onToggleSelect() else expanded = !expanded
                }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onToggleSelect != null) {
                SelectCheck(selected = selected, onClick = onToggleSelect)
                Spacer(Modifier.width(8.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.name,
                        color = palette.text,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = record.kindLabel,
                        color = palette.primary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${DevWorkspace.sizeLabel(record.sizeBytes)} · 环境 ${record.envKey}",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (expanded) "收起 ▴" else "详情 ▾",
                color = palette.primary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(
                    text = if (record.kind == "environment") {
                        "真实 Alpine Linux 内 · 来源 ${record.source} · 安装 $time"
                    } else {
                        "入口 环境/${record.entry} · 来源 ${record.source} · 安装 $time"
                    },
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip(text = if (busy) "运行中…" else "调用", selected = true, onClick = onRun)
                    PillChip(text = "导出", selected = false, onClick = onExport)
                    PillChip(text = "删除", selected = false, onClick = onDelete)
                }
            }
        }
    }
}


/** 查询 SAF 文件显示名（本地一键导入用）。 */
private fun queryDisplayName(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()


/** 所选导入目录中的候选环境包（v0.1.74 自定义导入目录）。 */
private data class ImportArchive(val docId: String, val name: String, val size: Long)

/** 列出 SAF 树目录顶层的 .zip 环境包与目录名。 */
private fun listImportArchives(context: Context, treeUri: Uri): Pair<String, List<ImportArchive>> {
    val resolver = context.contentResolver
    val treeId = DocumentsContract.getTreeDocumentId(treeUri)
    val dirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
    val dirName = runCatching {
        resolver.query(dirUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "所选目录"
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
    val archives = runCatching {
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val nm = c.getString(1) ?: continue
                    if (!nm.lowercase().endsWith(".zip")) continue
                    val sz = if (c.isNull(2)) 0L else c.getLong(2)
                    add(ImportArchive(id, nm, sz))
                }
            }
        } ?: emptyList()
    }.getOrDefault(emptyList()).sortedByDescending { it.size }
    return dirName to archives
}

/** 将导入目录里选中的文档复制到缓存临时文件供 DevEnvironment 解包。 */
private fun copyImportDocToCache(context: Context, treeUri: Uri, item: ImportArchive): File? = runCatching {
    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, item.docId)
    val safe = item.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "import.zip" }
    val tmp = File(context.cacheDir, "dir_env_${System.currentTimeMillis()}_$safe")
    context.contentResolver.openInputStream(uri)?.use { input ->
        tmp.outputStream().buffered().use { output -> input.copyTo(output, 64 * 1024) }
    } ?: error("无法读取所选文件")
    tmp
}.getOrNull()


/** 多选勾选框（v0.1.75 内置环境多选导出/导入）。 */
@Composable
private fun SelectCheck(selected: Boolean, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shape)
            .background(if (selected) palette.primary else palette.text.copy(alpha = 0.05f))
            .border(1.dp, if (selected) palette.primary else palette.hairline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
