package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.DataEntry
import com.muyun.miao.core.dev.DataWorkspace
import com.muyun.miao.core.dev.DevEnvironment
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.EnvRecord
import com.muyun.miao.core.dev.LinuxEnv
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class StorageItem(
    val key: String,
    val title: String,
    val desc: String,
    val bytes: Long,
    val color: Color,
    val cleanLabel: String = "",
)

private data class PendingClean(val title: String, val message: String, val action: () -> Unit)

/** 递归统计目录占用（不跟随符号链接，异常跳过）。 */
private fun dirSize(dir: File): Long = runCatching {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}.getOrDefault(0L)

private fun clearDirContents(dir: File): Long {
    var freed = 0L
    runCatching {
        if (!dir.exists()) return 0L
        dir.listFiles()?.forEach { f ->
            freed += dirSize(f)
            runCatching { if (f.isDirectory) f.deleteRecursively() else f.delete() }
        }
    }
    return freed
}

private fun textBytes(s: String): Long = s.toByteArray(Charsets.UTF_8).size.toLong()

/**
 * 数据管理 → 细粒度存储空间分析与清理：
 * 分别统计 对话记录 / 笔记知识库 / 插件·技能·MCP / 记忆·酒馆·子代理 / 附件 / 应用数据 / 缓存 / Mychangwu 沙盒产物，
 * 用占比条展示，并对可安全清理的项提供单独清理与确认。
 */
@Composable
fun SettingsDataScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var items by remember { mutableStateOf<List<StorageItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pendingClean by remember { mutableStateOf<PendingClean?>(null) }
    var envItems by remember { mutableStateOf<List<EnvRecord>>(emptyList()) }
    var pendingEnvDelete by remember { mutableStateOf<EnvRecord?>(null) }
    // v0.1.32：统一开发数据管理位置（MuyunData）与自定义数据项
    var dataEntries by remember { mutableStateOf<List<DataEntry>>(emptyList()) }
    var dataRootPath by remember { mutableStateOf("") }
    var addDataName by remember { mutableStateOf("") }
    var addDataKind by remember { mutableStateOf(DataWorkspace.DATA_DIR) }
    var pendingDataDelete by remember { mutableStateOf<DataEntry?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        var loadedEnv: List<EnvRecord> = emptyList()
        var loadedDataEntries: List<DataEntry> = emptyList()
        var loadedDataRoot = ""
        val computed = withContext(Dispatchers.IO) {
            val convBytes = state.conversations.sumOf { c ->
                80L + textBytes(c.title) + c.messages.sumOf { m -> textBytes(m.content) + textBytes(m.reasoning) + 70L }
            }
            val noteBytes = (state.notes + state.knowledge).sumOf { n ->
                textBytes(n.title) + textBytes(n.body) + 60L
            }
            val pluginBytes = state.skills.sumOf { textBytes(it.name) + textBytes(it.description) + textBytes(it.instructions) } +
                state.mcpServers.sumOf { s ->
                    textBytes(s.name) + textBytes(s.url) + textBytes(s.headers) + s.tools.sumOf { textBytes(it.name) + textBytes(it.description) + textBytes(it.inputSchema) }
                }
            val memoryBytes = textBytes(
                listOf(
                    state.userMemory.nickname, state.userMemory.identity, state.userMemory.preferences,
                    state.userMemory.habits, state.userMemory.notes,
                ).joinToString(""),
            ) + state.tavernCards.sumOf { textBytes(it.name) + textBytes(it.persona) + textBytes(it.greeting) + textBytes(it.scenario) } +
                state.subAgentRuns.sumOf { textBytes(it.task) + textBytes(it.result) + 60L }
            val attachmentDir = File(context.filesDir, "attachments")
            val attachBytes = dirSize(attachmentDir)
            val cacheBytes = dirSize(context.cacheDir)
            val otherDataBytes = (dirSize(context.filesDir) - attachBytes).coerceAtLeast(0L)
            val (wsRoot, _) = DevWorkspace.resolveRoot(context)
            val wsFiles = DevWorkspace.listFiles(wsRoot)
            val wsBytes = wsFiles.sumOf { it.size }
            loadedEnv = DevEnvironment.refreshSizes(context, wsRoot)
            val envBytes = DevEnvironment.totalBytes(wsRoot) + DevEnvironment.dirSize(LinuxEnv.rootfsDir(context))
            val dataRoot = DataWorkspace.resolveRoot(context).first
            loadedDataRoot = dataRoot.absolutePath
            loadedDataEntries = DataWorkspace.listItems(dataRoot)

            listOf(
                StorageItem("chat", "对话记录", "${state.conversations.size} 个会话 · ${state.conversations.sumOf { it.messages.size }} 条消息", convBytes, palette.primary, if (state.conversations.isNotEmpty()) "清空" else ""),
                StorageItem("notes", "笔记与知识库", "${state.notes.size} 条笔记 · ${state.knowledge.size} 条知识库", noteBytes, palette.success),
                StorageItem("plugin", "插件 · 技能 · MCP", "${state.skills.size} 个插件/技能 · ${state.mcpServers.size} 个 MCP 服务", pluginBytes, palette.accent),
                StorageItem("memory", "记忆 · 酒馆 · 子代理", "${state.tavernCards.size} 张角色卡 · ${state.subAgentRuns.size} 条子代理记录", memoryBytes, Color(0xFF7C5CE6), if (state.subAgentRuns.isNotEmpty()) "清理记录" else ""),
                StorageItem("attach", "附件（拍照/相册文件）", if (attachBytes > 0) "可清理以释放空间" else "暂无附件", attachBytes, Color(0xFFD97706), if (attachBytes > 0) "清理" else ""),
                StorageItem("cache", "应用缓存", "临时文件与 WebView 缓存", cacheBytes, Color(0xFF16A36A), if (cacheBytes > 0) "清理" else ""),
                StorageItem("other", "其他应用数据", "设置、主题、记忆与本地配置", otherDataBytes, Color(0xFF64748B)),
                StorageItem("workspace", "开发产物 Mychangwu", "${wsFiles.size} 个产物文件（仅存放产物）· 在「开发沙盒」中逐个管理", wsBytes, palette.primaryDeep),
                StorageItem("env", "统一数据：环境与软件数据", "${loadedEnv.size} 项环境/工具 + ${loadedDataEntries.size} 项统一数据 · MuyunData + Linux rootfs", envBytes + DataWorkspace.totalBytes(dataRoot), Color(0xFF7C5CE6)),
            )
        }
        items = computed
        envItems = loadedEnv
        dataEntries = loadedDataEntries
        dataRootPath = loadedDataRoot
        loading = false
    }

    val total = items.sumOf { it.bytes }.coerceAtLeast(1L)

    SettingsPage(
        title = "存储空间",
        subtitle = "细粒度查看占用并逐项清理",
        onBack = onBack,
    ) {
        // 总览 + 占比条
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("已用空间（应用内数据）", color = palette.textSub, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (loading) "统计中…" else DevWorkspace.sizeLabel(total),
                        color = palette.text,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = "共 ${items.count { it.bytes > 0 }} 类占用",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            val visible = items.filter { it.bytes > 0 }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.text.copy(alpha = 0.06f)),
            ) {
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight().background(palette.text.copy(alpha = 0.06f)))
                } else {
                    visible.forEach { item ->
                        Box(
                            modifier = Modifier
                                .weight(item.bytes.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(item.color.copy(alpha = 0.82f)),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // 图例（两列）
            visible.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { item ->
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(item.color.copy(alpha = 0.86f)),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "${item.title} ${(item.bytes * 100.0 / total).toInt()}%",
                                color = palette.textSub,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(2.dp))
            }
            if (visible.isEmpty()) {
                Text("暂无存储数据", color = palette.textFaint, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "统计范围：应用内部数据与 Mychangwu 沙盒产物（不含其他应用与系统数据）",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.height(16.dp))

        SettingsGroupLabel("细粒度占用")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.hairline),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(item.color.copy(alpha = 0.80f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(2.dp))
                        Text(item.desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (loading) "…" else DevWorkspace.sizeLabel(item.bytes),
                            color = palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (item.cleanLabel.isNotEmpty() && !loading) {
                            Spacer(Modifier.height(4.dp))
                            PillChip(
                                text = item.cleanLabel,
                                selected = false,
                                onClick = {
                                    when (item.key) {
                                        "chat" -> pendingClean = PendingClean(
                                            title = "清空全部对话记录",
                                            message = "将删除 ${state.conversations.size} 个会话的全部消息记录，不影响笔记、知识库、插件与配置。确定继续吗？",
                                        ) { vm.clearAllConversations(); refresh++ }
                                        "attach" -> pendingClean = PendingClean(
                                            title = "清理附件文件",
                                            message = "将删除应用私有 attachments 目录下的拍照/附件缓存文件，不影响已有对话文本。确定继续吗？",
                                        ) {
                                            scope.launch {
                                                val freed = withContext(Dispatchers.IO) { clearDirContents(File(context.filesDir, "attachments")) }
                                                vm.notify("已清理附件，释放 ${DevWorkspace.sizeLabel(freed)}")
                                                refresh++
                                            }
                                        }
                                        "cache" -> pendingClean = PendingClean(
                                            title = "清理应用缓存",
                                            message = "将删除临时文件与 WebView 缓存，不会影响账号配置与对话记录。确定继续吗？",
                                        ) {
                                            scope.launch {
                                                val freed = withContext(Dispatchers.IO) { clearDirContents(context.cacheDir) }
                                                vm.notify("已清理缓存，释放 ${DevWorkspace.sizeLabel(freed)}")
                                                refresh++
                                            }
                                        }
                                        "memory" -> pendingClean = PendingClean(
                                            title = "清理子代理执行记录",
                                            message = "将清空 ${state.subAgentRuns.size} 条子代理执行记录，保留酒馆角色卡与用户记忆。确定继续吗？",
                                        ) {
                                            vm.clearSubAgentRuns()
                                            refresh++
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // 内置环境与工具：统一目录 环境/ 的逐项自定义删除（v0.1.21）
        if (envItems.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SettingsGroupLabel("内置环境与工具（真实 Linux 环境 · 可自定义删除）")
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = 5.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                envItems.forEachIndexed { index, record ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${record.name} · ${record.kindLabel}",
                                color = palette.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "环境 ${record.envKey} · 入口 ${record.entry} · 来源 ${record.source}",
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                            Text(
                                text = DevWorkspace.sizeLabel(record.sizeBytes),
                                color = palette.textSub,
                                fontSize = 11.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        PillChip(
                            text = "删除",
                            selected = false,
                            onClick = { pendingEnvDelete = record },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "删除某一项只会清理该环境/工具自己的文件，并同步更新环境/manifest.json 与 工具清单.md，不影响其他项；在「设置 → 内置环境」也可管理。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        SettingsGroupLabel("统一开发数据管理（MuyunData · 可自由添加/删除）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = "统一数据根：${dataRootPath.ifBlank { "MuyunData" }}",
                    color = palette.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Mychangwu 仅存放开发产物；开发环境（环境/）、默认软件数据（软件/ 数据/ 模型/ 配置/）统一在此，清单写入 数据清单.md，AI 可用 env_list / data_list 快速调用。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                dataEntries.forEachIndexed { index, entry ->
                    if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.primary.copy(alpha = 0.11f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(entry.kind.take(1), color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Text(
                                text = "${entry.relPath} · ${if (entry.builtin) "内置目录" else "自定义"} · ${DevWorkspace.sizeLabel(entry.sizeBytes)}",
                                color = palette.textFaint,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                            )
                        }
                        if (!entry.builtin) {
                            Spacer(Modifier.width(6.dp))
                            PillChip(text = "删除", selected = false, onClick = { pendingDataDelete = entry })
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DataWorkspace.KINDS.forEach { kind ->
                        PillChip(text = kind, selected = addDataKind == kind, onClick = { addDataKind = kind })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MiaoInput(
                        value = addDataName,
                        onValueChange = { if (it.length <= 24) addDataName = it },
                        modifier = Modifier.weight(1f),
                        placeholder = "新增${addDataKind}数据项名称（如 默认模型配置）",
                        singleLine = true,
                        minHeight = 40.dp,
                        shape = RoundedCornerShape(12.dp),
                        containerColor = palette.glassSoft,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp, color = palette.text),
                    )
                    PillChip(
                        text = "添加",
                        selected = true,
                        onClick = {
                            val raw = addDataName.trim()
                            if (raw.isBlank()) {
                                vm.notify("请先输入数据项名称")
                                return@PillChip
                            }
                            scope.launch {
                                val root = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val r = DataWorkspace.resolveRoot(context).first
                                        DataWorkspace.addItem(r, raw, addDataKind)
                                    }.getOrNull()
                                }
                                if (root != null) {
                                    addDataName = ""
                                    vm.notify("已添加统一数据项「$raw」，写入 ${addDataKind}/ 并同步数据清单")
                                    refresh++
                                } else {
                                    vm.notify("添加失败：同名目录已存在或名称无效")
                                }
                            }
                        },
                    )
                }
                Text(
                    text = "删除仅移除自定义数据项及其文件并同步清单；内置目录由环境页与上方存储项逐项清理。",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Text(
            text = "清理前会二次确认；对话、笔记与配置均保存在本地 DataStore，清理后不可恢复，请谨慎操作。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    pendingDataDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDataDelete = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除统一数据项", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除自定义数据项「${target.name}」（${target.relPath} · ${DevWorkspace.sizeLabel(target.sizeBytes)}）吗？将删除其文件夹并同步更新数据清单，删除后不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDataDelete = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val root = DataWorkspace.resolveRoot(context).first
                                DataWorkspace.removeItem(root, target)
                            }.getOrDefault(false)
                        }
                        vm.notify(if (ok) "已删除数据项「${target.name}」" else "该数据项不可删除")
                        refresh++
                    }
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDataDelete = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }

    pendingEnvDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingEnvDelete = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除环境 / 工具", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除「${target.name}」（${target.kindLabel} · ${DevWorkspace.sizeLabel(target.sizeBytes)}）吗？将清理它的文件并同步更新统一目录清单，删除后不可恢复。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingEnvDelete = null
                    scope.launch {
                        val msg = withContext(Dispatchers.IO) {
                            runCatching {
                                val root = DevWorkspace.resolveRoot(context).first
                                DevEnvironment.remove(context, root, target.id).message
                            }.getOrDefault("删除失败")
                        }
                        vm.notify(msg)
                        refresh++
                    }
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEnvDelete = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }

    pendingClean?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingClean = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(target.title, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text(target.message, color = palette.textSub, fontSize = 13.sp, lineHeight = 20.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingClean = null
                    target.action()
                }) {
                    Text("确定清理", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClean = null }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}
