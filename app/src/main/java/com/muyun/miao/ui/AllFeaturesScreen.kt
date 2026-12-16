package com.muyun.miao.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.pressable

private data class FeatureCell(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val tint: Color,
    val toggle: Boolean = false,
    val toggleOn: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 全部功能（参考 dsh-Go「全部功能」网格页）：
 * 当前对话（对话详情 / 产出的文件 / 文件 / 终端 / 导出对话日志 / 后台任务 / 技能）
 * + 扩展（手机控制 / 浏览器 / 酒馆 / 子代理 / 引用文件和对话 / 通知 / 全部设置）
 * + 快捷开关（悬浮球 / 防烧屏 / 后台运行 / 思考过程翻译 / 自动清理无效模型）。
 */
@Composable
fun AllFeaturesScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
    onOpenChat: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val features = state.features
    var showDetail by remember { mutableStateOf(false) }
    val conv = state.currentConversation
    val messageCount = conv?.messages?.size ?: 0
    val userTurns = conv?.messages?.count { it.role == "user" } ?: 0
    val approxTokens = conv?.messages?.sumOf { (it.content.length + it.reasoning.length) / 2 } ?: 0

    fun toggleFloatingBall() {
        val next = !features.floatingBall
        if (next && !Settings.canDrawOverlays(context)) {
            vm.updateFeatures { it.copy(floatingBall = true) }
            vm.notify("请授权「显示在其他应用上层」，返回后悬浮球自动出现")
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                )
            }
            return
        }
        vm.updateFeatures { it.copy(floatingBall = next) }
        vm.notify(if (next) "悬浮球已开启" else "悬浮球已关闭")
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
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
        )

        val conversationCells = listOf(
            FeatureCell(
                key = "detail", icon = MiaoIcons.Grid, title = "对话详情", subtitle = "轨迹、改动与进度",
                tint = palette.primary, onClick = { showDetail = true },
            ),
            FeatureCell(
                key = "output", icon = MiaoIcons.Folder, title = "产出的文件", subtitle = "预览、分享、保存",
                tint = Color(0xFF7C5CE6), onClick = { onOpen(Screen.Workspace) },
            ),
            FeatureCell(
                key = "files", icon = MiaoIcons.FileDoc, title = "文件", subtitle = "浏览与预览",
                tint = palette.primary, onClick = { onOpen(Screen.Workspace) },
            ),
            FeatureCell(
                key = "terminal", icon = Icons.Rounded.PlayArrow, title = "终端", subtitle = "工作区里的终端",
                tint = Color(0xFF0F766E), onClick = { onOpen(Screen.Terminal) },
            ),
            FeatureCell(
                key = "export", icon = Icons.Rounded.Edit, title = "导出对话日志", subtitle = "保存为 Markdown 到 Mychangwu",
                tint = Color(0xFFD97706), onClick = { vm.exportCurrentConversationLog() },
            ),
            FeatureCell(
                key = "tasks", icon = Icons.Rounded.List, title = "后台任务", subtitle = "查看输出、停止",
                tint = palette.primaryDeep, onClick = { onOpen(Screen.BackgroundTasks) },
            ),
            FeatureCell(
                key = "skills", icon = MiaoIcons.Layers, title = "技能", subtitle = "在对话里用技能",
                tint = palette.success, onClick = { onOpen(Screen.SettingsSkills) },
            ),
        )
        val extensionCells = listOf(
            FeatureCell(
                key = "phone", icon = MiaoIcons.Spark, title = "手机控制", subtitle = "无障碍 / Shizuku / Root",
                tint = palette.primary, onClick = { onOpen(Screen.SettingsPhoneControl) },
            ),
            FeatureCell(
                key = "browser", icon = MiaoIcons.Layers, title = "浏览器", subtitle = "内置浏览器，AI 可直接调用",
                tint = Color(0xFF2563EB), onClick = { onOpen(Screen.Browser("")) },
            ),
            FeatureCell(
                key = "tavern", icon = Icons.Rounded.Favorite, title = "酒馆", subtitle = "角色卡扮演对话",
                tint = Color(0xFFBE123C), onClick = { onOpen(Screen.Tavern) },
            ),
            FeatureCell(
                key = "subagent", icon = MiaoIcons.Grid, title = "子代理", subtitle = "谱系与状态，点开接着聊",
                tint = Color(0xFF7C5CE6), onClick = { onOpen(Screen.SubAgent) },
            ),
            FeatureCell(
                key = "reference", icon = Icons.Rounded.Star, title = "引用文件和对话", subtitle = "在输入框用 @ 引用",
                tint = palette.primary, onClick = {
                    onOpenChat()
                    vm.notify("在输入框输入 @ 或点 @ 按钮，引用文件与对话")
                },
            ),
            FeatureCell(
                key = "notify", icon = Icons.Rounded.Notifications, title = "通知", subtitle = "完成 / 出错 / 确认 / 提问",
                tint = Color(0xFFD97706), onClick = { onOpen(Screen.SettingsNotifications) },
            ),
            FeatureCell(
                key = "settings", icon = Icons.Rounded.Settings, title = "设置", subtitle = "全部设置与搜索",
                tint = palette.textSub, onClick = { onOpen(Screen.Settings) },
            ),
        )
        val switchCells = listOf(
            FeatureCell(
                key = "ball", icon = MiaoIcons.CircleOutline, title = "悬浮球",
                subtitle = if (features.floatingBall) "已开启 · 可拖动返回应用" else "已关闭 · 需要悬浮窗权限",
                tint = palette.primary, toggle = true, toggleOn = features.floatingBall,
                onClick = { toggleFloatingBall() },
            ),
            FeatureCell(
                key = "burn", icon = Icons.Rounded.Refresh, title = "防烧屏",
                subtitle = if (features.burnInProtection) "已开启 · 移动像素与轻微压暗" else "已关闭",
                tint = Color(0xFF0F766E), toggle = true, toggleOn = features.burnInProtection,
                onClick = { vm.updateFeatures { it.copy(burnInProtection = !it.burnInProtection) } },
            ),
            FeatureCell(
                key = "bg", icon = MiaoIcons.Spark, title = "后台运行",
                subtitle = if (features.backgroundRun) "已开启 · 前台保活服务" else "已关闭",
                tint = palette.primaryDeep, toggle = true, toggleOn = features.backgroundRun,
                onClick = { vm.updateFeatures { it.copy(backgroundRun = !it.backgroundRun) } },
            ),
            FeatureCell(
                key = "think", icon = Icons.Rounded.List, title = "思考过程翻译",
                subtitle = if (features.thinkingTranslate) "已开启 · 展开思考可点翻译" else "已关闭",
                tint = Color(0xFF7C5CE6), toggle = true, toggleOn = features.thinkingTranslate,
                onClick = { vm.updateFeatures { it.copy(thinkingTranslate = !it.thinkingTranslate) } },
            ),
            FeatureCell(
                key = "prune", icon = Icons.Rounded.Delete, title = "自动移除无效模型",
                subtitle = if (features.autoPruneModels) "已开启 · 拉取模型后自动清理" else "已关闭",
                tint = Color(0xFF16A36A), toggle = true, toggleOn = features.autoPruneModels,
                onClick = { vm.updateFeatures { it.copy(autoPruneModels = !it.autoPruneModels) } },
            ),
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(2) }) { SectionHeader("当前对话") }
            items(conversationCells, key = { "c_${it.key}" }) { cell -> FeatureGridCard(cell) }
            item(span = { GridItemSpan(2) }) { SectionHeader("扩展") }
            items(extensionCells, key = { "e_${it.key}" }) { cell -> FeatureGridCard(cell) }
            item(span = { GridItemSpan(2) }) { SectionHeader("自动化与开关") }
            items(switchCells, key = { "s_${it.key}" }) { cell -> FeatureGridCard(cell) }
        }
    }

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
