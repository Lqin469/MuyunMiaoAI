// MCP 服务器管理与编辑（参考 Aiqyll 设置页的 MCP 区块与服务器编辑弹窗精简）：
// - 列表：服务器名称、URL、连接状态、工具数、启用开关、测试连接/编辑
// - 编辑：名称、Streamable HTTP 地址、自定义请求头（每行 Key: Value）、启用开关、保存/测试/删除
// - 仅支持远程 Streamable HTTP（JSON-RPC 2.0）；stdio / OAuth 未移植
package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import com.muyun.miao.core.ui.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.pressableLong

/** MCP 服务器列表页。 */
@Composable
fun SettingsMcpScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val palette = MiaoColors.current
    // v0.5.5：进入 MCP 设置页时把工作区里的 mcp.json 同步进来（AI 配对后写文件也能立即显示）
    LaunchedEffect(Unit) { runCatching { vm.syncMcpFromWorkspace(true) } }
    val customServers = state.mcpServers.filter { it.builtin.isBlank() }
    val connected = customServers.count { it.enabled && it.tools.isNotEmpty() && it.lastStatus.startsWith("已连接") }
    val globalServers = customServers.filter { it.scope != "project" }
    val projectServers = customServers.filter { it.scope == "project" }
    // v0.6.6：长按卡片进入多选删除模式（含 AI 自动添加的 MCP，可批量删除）
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }
    val currentIds = remember(customServers) { customServers.map { it.id }.toSet() }
    LaunchedEffect(currentIds) {
        if (selecting) {
            val kept = selectedIds.intersect(currentIds)
            if (kept != selectedIds) selectedIds = kept
            if (currentIds.isEmpty()) {
                selecting = false
                selectedIds = emptySet()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selecting) "已选择 ${selectedIds.size} 项" else "MCP 服务",
                    color = palette.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (selecting) "点击卡片勾选 · 可长按进入多选 · 支持批量删除"
                    else "全局 ${globalServers.size} · 项目 ${projectServers.size} · 已连接 $connected · 长按可多选删除",
                    color = palette.textSub,
                    fontSize = 12.sp,
                )
            }
            GlassIconButton(
                icon = Icons.Rounded.Add,
                contentDescription = "添加 MCP 服务器",
                onClick = onAdd,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip(
                text = "从工作区导入 mcp.json",
                selected = false,
                onClick = { runCatching { vm.syncMcpFromWorkspace(false) } },
            )
            Text(
                text = "AI 配对 MCP 后（调用 mcp_register 或写入 mcp.json）会自动出现在这里",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                modifier = Modifier.weight(1f),
            )
        }
        if (selecting && customServers.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val allSelected = selectedIds.size == customServers.size
                PillChip(
                    text = if (allSelected) "取消全选" else "全选",
                    selected = false,
                    onClick = { selectedIds = if (allSelected) emptySet() else currentIds },
                )
                PillChip(
                    text = "删除 (${selectedIds.size})",
                    selected = selectedIds.isNotEmpty(),
                    onClick = { if (selectedIds.isNotEmpty()) confirmBatchDelete = true },
                )
                PillChip(
                    text = "取消",
                    selected = false,
                    onClick = {
                        selecting = false
                        selectedIds = emptySet()
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        if (customServers.isEmpty()) {
            EmptyHint(
                icon = MiaoIcons.Layers,
                title = "还没有自定义 MCP 服务器",
                description = "点右上角 ＋ 添加，或点上方「从工作区导入 mcp.json」；让 AI 配对 MCP 时它会调用 mcp_register 自动注册到这里。内置的逆向与系统控制能力请在「设置 → 设备控制与权限」管理",
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (globalServers.isNotEmpty()) {
                    Column {
                        SettingsGroupLabel("全局服务")
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            globalServers.forEach { server ->
                                McpServerCard(
                                    server = server,
                                    selecting = selecting,
                                    selected = server.id in selectedIds,
                                    onOpen = { onEdit(server.id) },
                                    onLongPress = {
                                        selecting = true
                                        selectedIds = selectedIds + server.id
                                    },
                                    onToggleSelect = {
                                        selectedIds = if (server.id in selectedIds) selectedIds - server.id else selectedIds + server.id
                                    },
                                    onToggle = { vm.toggleMcpServer(server.id, it) },
                                    onTest = { vm.testMcpServer(server.id) },
                                )
                            }
                        }
                    }
                }
                if (projectServers.isNotEmpty()) {
                    Column {
                        SettingsGroupLabel("项目服务")
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            projectServers.forEach { server ->
                                McpServerCard(
                                    server = server,
                                    selecting = selecting,
                                    selected = server.id in selectedIds,
                                    onOpen = { onEdit(server.id) },
                                    onLongPress = {
                                        selecting = true
                                        selectedIds = selectedIds + server.id
                                    },
                                    onToggleSelect = {
                                        selectedIds = if (server.id in selectedIds) selectedIds - server.id else selectedIds + server.id
                                    },
                                    onToggle = { vm.toggleMcpServer(server.id, it) },
                                    onTest = { vm.testMcpServer(server.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "连接后将执行 initialize → tools/list；对话中模型输出调用标记时由应用执行 tools/call。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Spacer(Modifier.height(24.dp))
    }

    if (confirmBatchDelete) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("批量删除 MCP 服务器", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除选中的 $count 个 MCP 服务器吗？其工具将不再出现在对话中，AI 自动添加的配置也会从工作区 mcp.json 中移除，避免再次出现。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteMcpServers(selectedIds)
                    confirmBatchDelete = false
                    selecting = false
                    selectedIds = emptySet()
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatchDelete = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServer,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongPress: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(20.dp)
    val connected = server.lastStatus.startsWith("已连接")
    val testing = server.lastStatus == "连接中…"
    val failed = server.lastStatus.startsWith("连接失败")
    val dotColor = when {
        !server.enabled -> palette.textFaint
        testing -> palette.warning
        connected -> palette.success
        failed -> palette.danger
        else -> palette.textFaint
    }
    val statusText = when {
        !server.enabled -> "已停用"
        server.lastStatus.isBlank() -> "未连接 · 点测试连接"
        else -> server.lastStatus
    }
    val enabledTools = server.tools.count { it.enabled }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressableLong(
                onClick = { if (selecting) onToggleSelect() else onOpen() },
                onLongClick = onLongPress,
                shape = shape,
                scaleDown = 0.985f,
            ),
        shape = shape,
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            selecting && selected -> palette.primary
                            selecting -> palette.text.copy(alpha = 0.06f)
                            else -> palette.primary.copy(alpha = 0.10f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selecting) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.Check else MiaoIcons.CircleOutline,
                        contentDescription = if (selected) "已选中" else "未选中",
                        tint = if (selected) palette.onPrimary else palette.textFaint,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = MiaoIcons.Layers,
                        contentDescription = null,
                        tint = if (server.enabled) palette.primary else palette.textFaint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name.ifBlank { "未命名服务器" },
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (server.scope == "project") palette.primary.copy(alpha = 0.10f)
                                else palette.text.copy(alpha = 0.06f),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (server.scope == "project") "项目" else "全局",
                            color = if (server.scope == "project") palette.primary else palette.textSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (server.token.isNotBlank()) {
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.success.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "已配令牌",
                                color = palette.success,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = server.url,
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (!selecting) {
                MiaoSwitch(checked = server.enabled, onCheckedChange = onToggle)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = statusText,
                color = when {
                    failed -> palette.danger
                    connected -> palette.success
                    else -> palette.textSub
                },
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!selecting) {
                Spacer(Modifier.width(8.dp))
                PillChip(
                    text = if (testing) "连接中…" else "测试连接",
                    selected = false,
                    onClick = { if (!testing) onTest() },
                )
            }
        }
        if (server.tools.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "工具 $enabledTools / ${server.tools.size} 个已启用 · 点击卡片进入「工具」页管理",
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** MCP 服务器编辑页（新建 / 编辑 / 删除）：顶部「配置 / 工具」双切换；工具清单与单独开关迁移到本页。 */
@Composable
fun SettingsMcpEditScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    serverId: Long?,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val existing = serverId?.let { id -> state.mcpServers.firstOrNull { it.id == id } }
    var tab by remember(serverId) { mutableStateOf("config") }
    var toolQuery by remember(serverId) { mutableStateOf("") }
    // v0.3.14：MCP 编辑草稿（内存保留），返回/键盘关闭后再次进入可继续编辑
    val draftKey = "mcp:${serverId ?: 0L}"
    val draft = remember(serverId) { vm.formDraft(draftKey) }
    var name by remember(serverId) { mutableStateOf(draft?.get("name") ?: existing?.name.orEmpty()) }
    var url by remember(serverId) { mutableStateOf(draft?.get("url") ?: existing?.url.orEmpty()) }
    var headers by remember(serverId) { mutableStateOf(draft?.get("headers") ?: existing?.headers.orEmpty()) }
    var token by remember(serverId) { mutableStateOf(draft?.get("token") ?: existing?.token.orEmpty()) }
    var scope by remember(serverId) { mutableStateOf(draft?.get("scope") ?: (existing?.scope ?: "global")) }
    var enabled by remember(serverId) { mutableStateOf(draft?.get("enabled")?.toBooleanStrictOrNull() ?: (existing?.enabled ?: true)) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(name, url, headers, token, scope, enabled) {
        vm.saveFormDraft(
            draftKey,
            mapOf(
                "name" to name,
                "url" to url,
                "headers" to headers,
                "token" to token,
                "scope" to scope,
                "enabled" to enabled.toString(),
            ),
        )
    }

    SettingsPage(
        title = if (existing == null) "添加 MCP 服务器" else "编辑 MCP 服务器",
        subtitle = "远程 Streamable HTTP 端点（JSON-RPC 2.0）",
        onBack = onBack,
    ) {
        // 两个切换按钮：配置（编辑内容）/ 工具（可调用工具 + 单独开关）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillChip(
                text = "配置",
                selected = tab == "config",
                onClick = { tab = "config" },
            )
            PillChip(
                text = "工具",
                selected = tab == "tools",
                onClick = { tab = "tools" },
            )
            Spacer(Modifier.weight(1f))
            if (existing != null) {
                Text(
                    text = "${existing.tools.count { it.enabled }} / ${existing.tools.size} 个工具启用",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        if (tab == "tools") {
            McpToolsTab(
                existing = existing,
                query = toolQuery,
                onQueryChange = { if (it.length <= 40) toolQuery = it },
                vm = vm,
            )
            return@SettingsPage
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text("名称", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = name,
                onValueChange = { if (it.length <= 32) name = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：filesystem",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("服务地址", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = url,
                onValueChange = { if (it.length <= 500) url = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "https://example.com/mcp",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text("访问令牌（可选）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = token,
                onValueChange = { if (it.length <= 512) token = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "留空不使用；自动作为 Authorization: Bearer <令牌> 发送",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(14.dp),
            )
            if (token.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "请求头已显式填写 Authorization 时，以请求头为准；令牌仅保存在本机应用设置中。",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("服务作用域", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(
                    text = "全局服务",
                    selected = scope == "global",
                    onClick = { scope = "global" },
                )
                PillChip(
                    text = "项目服务",
                    selected = scope == "project",
                    onClick = { scope = "project" },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (scope == "project") "项目内使用的服务，适合只在当前项目/工作中启用的工具" else "全局可用的服务，所有对话都可以调用其已启用工具",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            Text("请求头（可选）", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            MiaoInput(
                value = headers,
                onValueChange = { headers = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "每行一条，例如 Authorization: Bearer xxx",
                singleLine = false,
                minHeight = 82.dp,
                shape = RoundedCornerShape(14.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            elevation = 2.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用服务器", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("保存后自动测试连接并拉取工具清单", color = palette.textFaint, fontSize = 11.sp)
                }
                MiaoSwitch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = "保存",
            onClick = {
                val ok = vm.saveMcpServer(
                    McpServer(
                        id = existing?.id ?: 0L,
                        name = name,
                        url = url,
                        headers = headers,
                        token = token.trim(),
                        scope = scope,
                        enabled = enabled,
                        tools = existing?.tools.orEmpty(),
                        lastStatus = existing?.lastStatus.orEmpty(),
                    ),
                    autoTest = enabled,
                )
                if (ok) {
                    vm.clearFormDraft(draftKey)
                    onBack()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && url.isNotBlank(),
        )
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip(
                    text = if (existing.lastStatus == "连接中…") "连接中…" else "测试连接",
                    selected = false,
                    onClick = { vm.testMcpServer(existing.id) },
                    modifier = Modifier.weight(1f),
                )
                PillChip(
                    text = "删除服务器",
                    selected = false,
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                )
            }
            if (existing.lastStatus.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "最近状态：${existing.lastStatus}",
                    color = if (existing.lastStatus.startsWith("连接失败")) palette.danger else palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除 MCP 服务器", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定删除「${existing.name}」吗？其工具将不再出现在对话中。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteMcpServer(existing.id)
                    vm.clearFormDraft(draftKey)
                    confirmDelete = false
                    onBack()
                }) {
                    Text("删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消", color = palette.textSub)
                }
            },
        )
    }
}

/** MCP 编辑页「工具」标签：上方搜索框 + 该服务可调用的工具清单，逐个开关。 */
@Composable
private fun McpToolsTab(
    existing: McpServer?,
    query: String,
    onQueryChange: (String) -> Unit,
    vm: MiaoViewModel,
) {
    val palette = MiaoColors.current
    if (existing == null) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text("先保存服务器配置", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "回到「配置」填写名称与地址并保存，连接成功后会拉取该 MCP 服务可调用的工具，再回来即可逐个开关。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        return
    }

    // 工具上方搜索框：按名称/描述过滤
    MiaoInput(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = "搜索工具名称或描述…",
        singleLine = true,
        minHeight = 44.dp,
        shape = RoundedCornerShape(999.dp),
    )
    Spacer(Modifier.height(10.dp))

    val testing = existing.lastStatus == "连接中…"
    val failed = existing.lastStatus.startsWith("连接失败")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "可调用工具 ${existing.tools.size} 个 · 已启用 ${existing.tools.count { it.enabled }}",
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = when {
                    existing.lastStatus.isBlank() -> "尚未连接 · 点右侧「刷新工具」拉取"
                    else -> "最近状态：${existing.lastStatus}"
                },
                color = if (failed) palette.danger else palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        PillChip(
            text = if (testing) "连接中…" else "刷新工具",
            selected = false,
            onClick = { if (!testing) vm.testMcpServer(existing.id) },
        )
    }
    Spacer(Modifier.height(10.dp))

    val keyword = query.trim()
    val filtered = existing.tools.filter { tool ->
        keyword.isBlank() ||
            tool.name.contains(keyword, ignoreCase = true) ||
            tool.description.contains(keyword, ignoreCase = true)
    }
    when {
        existing.tools.isEmpty() -> GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 2.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Text("还没有工具清单", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点上方「刷新工具」测试连接并拉取该 MCP 服务暴露的工具。",
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        filtered.isEmpty() -> Text(
            text = "没有匹配「$keyword」的工具",
            color = palette.textFaint,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
        )
        else -> GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            filtered.forEachIndexed { index, tool ->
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
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.name,
                            color = if (tool.enabled) palette.text else palette.textFaint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (tool.description.isNotBlank()) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = tool.description,
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    MiaoSwitch(
                        checked = tool.enabled,
                        onCheckedChange = { vm.toggleMcpTool(existing.id, tool.name, it) },
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        text = "关闭的工具不会注入对话提示，也无法被模型调用；重新连接会保留已有开关状态。",
        color = palette.textFaint,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}
