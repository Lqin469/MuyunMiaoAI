package com.muyun.miao.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.device.overlay.OverlayPhase
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.pressable

private data class FeatureCell(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val tint: Color,
    val keywords: String = "",
    val toggle: Boolean = false,
    val toggleOn: Boolean = false,
    val onClick: () -> Unit,
)

private data class FeatureGroup(val title: String, val cells: List<FeatureCell>)

/**
 * 全部功能（参考 dsh-Go「全部功能」网格页，v0.1.21 改版）：
 * - 顶部新增搜索框，按标题/副标题/关键词实时过滤；
 * - 去除与设置页/聊天页重叠的重复入口（文件、技能、手机控制、通知、设置、引用、思考翻译、自动清理模型等）；
 * - 保留并集中 悬浮球、防烧屏、后台运行 开关与常用功能入口（含新增的 内置环境、使用手册、导出项目源码）。
 */
@Composable
fun AllFeaturesScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val features = state.features
    var showDetail by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val conv = state.currentConversation
    val messageCount = conv?.messages?.size ?: 0
    val userTurns = conv?.messages?.count { it.role == "user" } ?: 0
    val approxTokens = conv?.messages?.sumOf { (it.content.length + it.reasoning.length) / 2 } ?: 0

    // 悬浮球/防烧屏（Aiqyll 移植）：读取独立 DataStore 开关决定卡片状态
    val overlayEnabled by remember { MiaoServices.overlaySettings.enabledFlow }.collectAsState(initial = false)
    val antiBurnMode by remember { MiaoServices.antiBurnInSettings.modeFlow }
        .collectAsState(initial = AntiBurnInSettingsRepository.MODE_OFF)
    val antiBurnSubtitle = when (antiBurnMode) {
        AntiBurnInSettingsRepository.MODE_ALWAYS -> "始终防烧屏 · 扫描线定时刷新"
        AntiBurnInSettingsRepository.MODE_TASK -> "仅任务运行时 · 扫描线"
        AntiBurnInSettingsRepository.MODE_TASK_BLACK -> "任务运行时黑屏"
        else -> "已关闭 · 点此配置防烧屏"
    }

    val groups = listOf(
        FeatureGroup(
            title = "常用",
            cells = listOf(
                FeatureCell(
                    key = "terminal", icon = Icons.Rounded.PlayArrow, title = "终端", subtitle = "真实 Linux 环境与沙盒 shell",
                    keywords = "终端 命令行 shell linux 命令 开发",
                    tint = Color(0xFF0F766E), onClick = { onOpen(Screen.Terminal) },
                ),
                FeatureCell(
                    key = "output", icon = MiaoIcons.Folder, title = "产出的文件", subtitle = "Mychangwu 产物浏览、预览、删除",
                    keywords = "文件 产物 workspace 沙盒 预览 应用 代码",
                    tint = Color(0xFF7C5CE6), onClick = { onOpen(Screen.Workspace) },
                ),
                FeatureCell(
                    key = "env", icon = MiaoIcons.Layers, title = "内置环境", subtitle = "真实 Alpine Linux · Android / 快速开发 / 逆向 / 编译",
                    keywords = "内置环境 android 开发 逆向 编译 apk 工具 统一目录 linux 下载 ai 环境",
                    tint = palette.primary, onClick = { onOpen(Screen.SettingsEnv) },
                ),
                FeatureCell(
                    key = "exportSource", icon = MiaoIcons.FileDoc, title = "导出项目源码", subtitle = "选择项目打包为 zip 到 Mychangwu/导出",
                    keywords = "导出 源码 zip 项目 打包 下载 备份",
                    tint = Color(0xFFD97706), onClick = { showExportDialog = true },
                ),
                FeatureCell(
                    key = "manual", icon = MiaoIcons.FileDoc, title = "使用手册", subtitle = "离线图文手册与搜索",
                    keywords = "使用手册 手册 帮助 教程 指南 文档 manual 搜索",
                    tint = Color(0xFF2563EB), onClick = { onOpen(Screen.Manual) },
                ),
                FeatureCell(
                    key = "browser", icon = MiaoIcons.Layers, title = "浏览器", subtitle = "内置浏览器，AI 可直接调用",
                    keywords = "浏览器 网页 搜索 网址 browse",
                    tint = Color(0xFF2563EB), onClick = { onOpen(Screen.Browser("")) },
                ),
                FeatureCell(
                    key = "ball", icon = MiaoIcons.CircleOutline, title = "悬浮球",
                    subtitle = if (overlayEnabled) "已开启 · 任务时显示小鲸鱼状态气泡" else "已关闭 · 点此进入悬浮窗助手",
                    keywords = "悬浮球 悬浮窗 小鲸鱼 气泡 桌面 助手 状态",
                    tint = palette.primary, toggle = true, toggleOn = overlayEnabled,
                    onClick = { onOpen(Screen.SettingsOverlay) },
                ),
                FeatureCell(
                    key = "burn", icon = Icons.Rounded.Refresh, title = "防烧屏",
                    subtitle = antiBurnSubtitle,
                    keywords = "防烧屏 扫描线 黑屏 烧屏 amoled 屏幕保护",
                    tint = Color(0xFF0F766E), toggle = true, toggleOn = antiBurnMode != AntiBurnInSettingsRepository.MODE_OFF,
                    onClick = { onOpen(Screen.SettingsAntiBurn) },
                ),
                FeatureCell(
                    key = "bg", icon = MiaoIcons.Spark, title = "后台运行",
                    subtitle = if (features.backgroundRun) "已开启 · 前台保活服务" else "已关闭",
                    keywords = "后台 运行 保活 前台 服务 常驻",
                    tint = palette.primaryDeep, toggle = true, toggleOn = features.backgroundRun,
                    onClick = { vm.updateFeatures { it.copy(backgroundRun = !it.backgroundRun) } },
                ),
            ),
        ),
        FeatureGroup(
            title = "更多",
            cells = listOf(
                FeatureCell(
                    key = "tavern", icon = Icons.Rounded.Favorite, title = "酒馆", subtitle = "角色卡扮演对话",
                    keywords = "酒馆 角色卡 扮演 角色",
                    tint = Color(0xFFBE123C), onClick = { onOpen(Screen.Tavern) },
                ),
                FeatureCell(
                    key = "subagent", icon = MiaoIcons.Grid, title = "子代理", subtitle = "谱系与状态，点开接着聊",
                    keywords = "子代理 任务 调研 编码 审查 写作",
                    tint = Color(0xFF7C5CE6), onClick = { onOpen(Screen.SubAgent) },
                ),
                FeatureCell(
                    key = "detail", icon = MiaoIcons.Grid, title = "对话详情", subtitle = "轨迹、改动与进度",
                    keywords = "详情 轨迹 进度 消息 上下文 token 模型",
                    tint = palette.primary, onClick = { showDetail = true },
                ),
                FeatureCell(
                    key = "export", icon = Icons.Rounded.Edit, title = "导出对话日志", subtitle = "保存为 Markdown 到 Mychangwu",
                    keywords = "导出 对话 日志 markdown 记录",
                    tint = Color(0xFF0F766E), onClick = { vm.exportCurrentConversationLog() },
                ),
                FeatureCell(
                    key = "tasks", icon = Icons.Rounded.List, title = "后台任务", subtitle = "查看输出、子代理与停止",
                    keywords = "后台 任务 子代理 输出 停止",
                    tint = palette.primaryDeep, onClick = { onOpen(Screen.BackgroundTasks) },
                ),
            ),
        ),
    )

    val trimmed = query.trim()
    val allCells = remember(groups, trimmed) {
        if (trimmed.isBlank()) emptyList()
        else groups.flatMap { it.cells }.filter { c ->
            c.title.contains(trimmed, true) || c.subtitle.contains(trimmed, true) ||
                c.keywords.contains(trimmed, true) || c.key.contains(trimmed, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitleRow(title = "全部功能", onBack = onBack)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "网页版的功能，也都在这里",
            color = palette.textFaint,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
        )
        // 功能搜索框（v0.1.21）：按标题 / 副标题 / 关键词实时过滤卡片
        MiaoInput(
            value = query,
            onValueChange = { if (it.length <= 30) query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索功能",
            singleLine = true,
            minHeight = 44.dp,
            shape = RoundedCornerShape(999.dp),
            containerColor = palette.surface.copy(alpha = 0.78f),
            leading = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailing = if (query.isNotEmpty()) {
                {
                    Text(
                        text = "清空",
                        color = palette.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .pressable(onClick = { query = "" }, shape = RoundedCornerShape(8.dp), scaleDown = 0.92f)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            } else null,
        )
        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (trimmed.isNotBlank()) {
                item(span = { GridItemSpan(2) }) {
                    Text(
                        text = if (allCells.isEmpty()) "没有找到匹配「$trimmed」的功能" else "搜索结果 · ${allCells.size} 项",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp, bottom = 2.dp),
                    )
                }
                items(allCells, key = { "q_${it.key}" }) { cell -> FeatureGridCard(cell) }
            } else {
                groups.forEach { group ->
                    item(span = { GridItemSpan(2) }, key = "h_${group.title}") { SectionHeader(group.title) }
                    items(group.cells, key = { "${group.title}_${it.key}" }) { cell -> FeatureGridCard(cell) }
                }
            }
        }
    }

    ExportSourceDialog(
        show = showExportDialog,
        onDismiss = { showExportDialog = false },
        onExport = { project -> vm.exportProjectSource(project) },
    )

    if (showDetail) {
        AlertDialog(
            onDismissRequest = { showDetail = false },
            containerColor = palette.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("对话详情", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("标题：${conv?.title ?: "（还没有对话）"}", color = palette.text, fontSize = 13.sp)
                    Text("消息：$messageCount 条 · 用户提问 $userTurns 轮", color = palette.textSub, fontSize = 13.sp)
                    Text("估算上下文：约 $approxTokens tokens", color = palette.textSub, fontSize = 13.sp)
                    Text(
                        "模型：${state.config.model.ifBlank { "未配置" }} · 思考强度：${com.muyun.miao.core.model.reasoningEffortLabel(conv?.reasoningEffort.orEmpty())}",
                        color = palette.textSub,
                        fontSize = 13.sp,
                    )
                    if (conv?.tavernCardId != 0L) {
                        Text("酒馆角色：${state.tavernCards.firstOrNull { it.id == conv?.tavernCardId }?.name ?: "未知"}", color = palette.textSub, fontSize = 13.sp)
                    }
                    Text(
                        "最近更新：${conv?.let { java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(it.updatedAt)) } ?: "—"}",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetail = false }) {
                    Text("好的", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun ScreenTitleRow(title: String, onBack: () -> Unit) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            icon = Icons.Rounded.KeyboardArrowLeft,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.size(12.dp))
        Text(
            text = title,
            color = palette.text,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    val palette = MiaoColors.current
    Text(
        text = text,
        color = palette.textSub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 6.dp, start = 2.dp, bottom = 2.dp),
    )
}

@Composable
private fun FeatureGridCard(cell: FeatureCell) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = cell.onClick, shape = shape, scaleDown = 0.97f)
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.74f))
            .border(1.dp, if (cell.toggle && cell.toggleOn) palette.primary.copy(alpha = 0.35f) else palette.hairline, shape)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(cell.tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = cell.icon,
                    contentDescription = null,
                    tint = cell.tint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (cell.toggle) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (cell.toggleOn) palette.primary.copy(alpha = 0.14f) else palette.text.copy(alpha = 0.06f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (cell.toggleOn) "已开启" else "已关闭",
                        color = if (cell.toggleOn) palette.primary else palette.textFaint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = cell.title,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = cell.subtitle,
            color = palette.textSub,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
