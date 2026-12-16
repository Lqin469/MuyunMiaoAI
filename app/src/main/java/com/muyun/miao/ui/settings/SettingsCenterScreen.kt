package com.muyun.miao.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.Screen
import com.muyun.miao.ui.manual.ManualCatalog

private data class SettingEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val section: String,
    val screen: Screen,
    val keywords: String = "",
)

/**
 * 设置中心（简洁入口页 + 搜索）：
 * 顶部搜索框支持按标题 / 副标题 / 分组 / 关键词实时过滤全部设置入口；点击进入对应子页。
 */
@Composable
fun SettingsScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val themeName = if (state.themeId == "custom") "自定义" else MiaoPalettes.byId(state.themeId).name
    val modeLabel = when (state.themeMode) {
        "dark" -> "深色"
        "system" -> "跟随系统"
        else -> "浅色"
    }
    val active = state.effectiveProvider
    val aiSummary = if (state.config.isConfigured) {
        "${active?.name ?: state.config.provider.label} · ${state.config.model}"
    } else {
        "供应商、API Key、模型与参数"
    }
    val localSummary = if (state.localModel.isConfigured) {
        "已选模型 · ${state.localModel.contextTokens / 1024}K 上下文"
    } else {
        "模型文件、线程、上下文与采样"
    }
    val pluginCount = state.skills.count { it.kind != "skill" }
    val skillCount = state.skills.count { it.kind == "skill" }
    val skillSummary = "已启用 ${state.skills.count { it.enabled }} / ${state.skills.size} · 插件 $pluginCount · Skills $skillCount"
    val enabledTools = state.mcpServers.filter { it.enabled }.sumOf { srv -> srv.tools.count { it.enabled } }
    val mcpSummary = if (state.mcpServers.isEmpty()) {
        "添加全局或项目 MCP 服务"
    } else {
        "全局 ${state.mcpServers.count { it.scope != "project" }} · 项目 ${state.mcpServers.count { it.scope == "project" }} · $enabledTools 个工具启用"
    }
    val features = state.features
    val phoneSummary = "手机控制${if (features.phoneControlEnabled) "已启用" else "已关闭"} · 模式 ${features.phoneMode} · 无障碍/Shizuku/Root"
    val notifySummary = "通知${if (features.notifyEnabled) "已开启" else "已关闭"} · 完成/出错/确认/提问 · 实时活动${if (features.liveActivity) "开" else "关"}"
    val storageSummary = "细粒度存储空间分析与清理 · 对话/笔记/附件/缓存/沙盒产物"
    // 悬浮窗助手 / 防烧屏（Aiqyll 移植）：直接订阅其 DataStore 设置流显示当前状态
    val overlayEnabled by remember { MiaoServices.overlaySettings.enabledFlow }.collectAsState(initial = false)
    val antiBurnMode by remember { MiaoServices.antiBurnInSettings.modeFlow }
        .collectAsState(initial = AntiBurnInSettingsRepository.MODE_OFF)
    val overlaySummary = if (overlayEnabled) "已开启 · 任务时显示小鲸鱼状态气泡" else "已关闭 · 悬浮球与状态气泡"
    val antiBurnSummary = when (antiBurnMode) {
        AntiBurnInSettingsRepository.MODE_ALWAYS -> "始终防烧屏 · 扫描线定时刷新像素"
        AntiBurnInSettingsRepository.MODE_TASK -> "仅任务运行时 · 扫描线定时刷新像素"
        AntiBurnInSettingsRepository.MODE_TASK_BLACK -> "任务运行时黑屏 · 点击屏幕临时点亮"
        else -> "已关闭 · 扫描线 / 任务运行时黑屏"
    }

    val entries = remember(aiSummary, localSummary, skillSummary, mcpSummary, themeName, modeLabel, state.memoryEnabled, state.showReasoning, phoneSummary, notifySummary, storageSummary, overlaySummary, antiBurnSummary) {
        listOf(
            SettingEntry(Icons.Rounded.Build, "AI 设置", aiSummary, "AI 与扩展", Screen.SettingsAi, "api key 供应商 模型 参数 温度"),
            SettingEntry(MiaoIcons.Grid, "本地模型参数", localSummary, "AI 与扩展", Screen.SettingsLocalModel, "rnn mnn gguf 线程 上下文"),
            SettingEntry(MiaoIcons.Spark, "插件/skills", skillSummary, "AI 与扩展", Screen.SettingsSkills, "插件 skills 技能 导入"),
            SettingEntry(MiaoIcons.Layers, "MCP 服务", mcpSummary, "AI 与扩展", Screen.SettingsMcp, "mcp 工具 服务器"),
            SettingEntry(Icons.Rounded.Phone, "手机控制", phoneSummary, "AI 与扩展", Screen.SettingsPhoneControl, "无障碍 shizuku root 手机 文件 控制 权限 shell"),
            SettingEntry(Icons.Rounded.Notifications, "通知", notifySummary, "AI 与扩展", Screen.SettingsNotifications, "通知 完成 提醒 灵动岛 实时活动 横幅"),
            SettingEntry(MiaoIcons.CircleOutline, "悬浮窗助手", overlaySummary, "AI 与扩展", Screen.SettingsOverlay, "悬浮球 悬浮窗 小鲸鱼 气泡 状态 形象 进度 显示内容"),
            SettingEntry(Icons.Rounded.Refresh, "防烧屏", antiBurnSummary, "AI 与扩展", Screen.SettingsAntiBurn, "防烧屏 扫描线 黑屏 烧屏 amoled 任务运行时"),
            SettingEntry(MiaoIcons.Grid, "全部功能", "终端、浏览器、酒馆、子代理、悬浮球、防烧屏、后台运行等", "AI 与扩展", Screen.AllFeatures, "全部功能 扩展 终端 浏览器 酒馆 子代理 悬浮球 防烧屏 后台 导出源码 搜索"),
            SettingEntry(MiaoIcons.Layers, "内置环境", "Android 开发 · 快速开发 · 逆向 · 编译 APK · 统一工具目录", "AI 与扩展", Screen.SettingsEnv, "内置环境 android 应用开发 快速开发 逆向 编译 apk 工具 下载 统一目录 manifest 删除"),
            SettingEntry(MiaoIcons.FileDoc, "使用手册", "离线图文手册 · ${ManualCatalog.all.size} 篇 · 支持搜索", "AI 与扩展", Screen.Manual, "使用手册 手册 帮助 教程 指南 文档 manual"),
            SettingEntry(Icons.Rounded.Star, "外观主题", "$themeName · $modeLabel · 背景图", "个性化", Screen.SettingsAppearance, "主题 深色 浅色 壁纸 背景 颜色"),
            SettingEntry(Icons.Rounded.Favorite, "对话与记忆", "记忆${if (state.memoryEnabled) "已开启" else "已关闭"} · 思考过程${if (state.showReasoning) "显示" else "隐藏"}", "个性化", Screen.SettingsConversation, "记忆 思考 折叠 对话"),
            SettingEntry(Icons.Rounded.Person, "记忆库", "按使用习惯生成，可进入微调", "个性化", Screen.Memory, "用户记忆 画像 微调"),
            SettingEntry(Icons.Rounded.List, "使用统计", "Token、金额、每日 AI 与应用使用时间（今天/昨天/本月/上月/全部）", "数据", Screen.SettingsUsage, "使用统计 token 金额 时间 应用时长"),
            SettingEntry(Icons.Rounded.Delete, "存储空间分析与清理", storageSummary, "数据", Screen.SettingsData, "数据管理 存储 清理 缓存 空间 细粒度"),
            SettingEntry(Icons.Rounded.Info, "关于", "版本 0.1.21 · 开源许可", "数据", Screen.SettingsAbout, "版本 关于 许可 开源"),
        )
    }

    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val filtered = remember(entries, trimmed) {
        if (trimmed.isBlank()) entries
        else entries.filter { e ->
            e.title.contains(trimmed, ignoreCase = true) ||
                e.subtitle.contains(trimmed, ignoreCase = true) ||
                e.section.contains(trimmed, ignoreCase = true) ||
                e.keywords.contains(trimmed, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "设置", subtitle = "AI 与扩展 · 外观 · 数据", onBack = onBack)
        Spacer(Modifier.height(14.dp))

        // 设置搜索框
        MiaoInput(
            value = query,
            onValueChange = { if (it.length <= 40) query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索设置",
            singleLine = true,
            minHeight = 46.dp,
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
        if (trimmed.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "找到 ${filtered.size} 个相关设置",
                color = palette.textFaint,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        Spacer(Modifier.height(16.dp))

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 30.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Text("没有找到匹配「$trimmed」的设置项", color = palette.textSub, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text("试试：通知、存储、酒馆、终端…", color = palette.textFaint, fontSize = 12.sp)
            }
        } else {
            val grouped = if (trimmed.isBlank()) {
                filtered.groupBy { it.section }
            } else {
                linkedMapOf("搜索结果" to filtered)
            }
            grouped.forEach { (section, list) ->
                SettingsGroupLabel(section)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { entry ->
                        SettingsEntryCard(
                            icon = entry.icon,
                            title = entry.title,
                            subtitle = entry.subtitle,
                            onClick = { onOpen(entry.screen) },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
