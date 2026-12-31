package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.util.ReplyTextSanitizer
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.nav.Screen
import com.muyun.miao.ui.manual.ManualCatalog
import com.muyun.miao.ui.manual.tourAnchor

private data class SettingEntry(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val section: String,
    val screen: Screen,
    val keywords: String = "",
    /** 非跳转类功能（导出等）的直接执行动作；为空时打开 [screen]。 */
    val action: (() -> Unit)? = null,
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
    val themeName = when (state.themeId) {
        "custom" -> "自定义"
        "image" -> "图片主题"
        else -> MiaoPalettes.byId(state.themeId).name
    }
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
    val customServers = state.mcpServers.filter { it.builtin.isBlank() }
    val enabledTools = customServers.filter { it.enabled }.sumOf { srv -> srv.tools.count { it.enabled } }
    val mcpSummary = if (customServers.isEmpty()) {
        "添加全局或项目 MCP 服务"
    } else {
        "全局 ${customServers.count { it.scope != "project" }} · 项目 ${customServers.count { it.scope == "project" }} · $enabledTools 个工具启用"
    }
    val features = state.features
    val phoneSummary = "缺少权限检测 · 直连内置工具与权限状态（权限模式 ${features.phoneMode}）"
    val notifySummary = "通知${if (features.notifyEnabled) "已开启" else "已关闭"} · 完成/出错/确认/提问 · 实时活动${if (features.liveActivity) "开" else "关"}"
    val storageSummary = "细粒度存储占用与逐项清理 · 对话/笔记/附件/缓存/统一数据(MuyunData)/产物"
    val personaAlias = ReplyTextSanitizer.sanitizeNickname(state.userMemory.nickname)
    val personaSummary = (if (personaAlias.isBlank()) "未设置称呼" else "称呼「$personaAlias」") +
        " · 记忆 · 语音（本地识别/播报）"

    val entries = remember(
        aiSummary, localSummary, skillSummary, mcpSummary, themeName, modeLabel, personaSummary,
        notifySummary, storageSummary, features,
    ) {
        listOf(
            SettingEntry(Icons.Rounded.Build, "AI 设置", aiSummary, "模型与对话", Screen.SettingsAi, "api key 供应商 模型 参数 温度 路由 token 缓存"),
            SettingEntry(MiaoIcons.Grid, "本地模型参数", localSummary, "模型与对话", Screen.SettingsLocalModel, "rnn mnn gguf 线程 上下文 本地模型"),
            SettingEntry(MiaoIcons.Spark, "插件/skills", skillSummary, "模型与对话", Screen.SettingsSkills, "插件 skills 技能 导入"),
            SettingEntry(MiaoIcons.Layers, "MCP 服务", mcpSummary, "模型与对话", Screen.SettingsMcp, "mcp 工具 服务器"),
            SettingEntry(MiaoIcons.Grid, "AI 功能模块", "已安装 ${state.modules.size} 个 · 逆向分析模块 / 本地开发模块 / 硬闸门与审计", "模型与对话", Screen.SettingsModules, "模块 插件 逆向 工具 manifest miumod 开发者 启用 卸载 撤销 许可 能力"),
            SettingEntry(MiaoIcons.Shield, "设备连接与本地文件", "本地文件访问${if (features.localFileAccess) "已开启" else "默认关闭"} · 授权单 ${state.deviceGrants.size} 个 · 后台读屏${if (features.backgroundScreenRead) "开" else "关"}", "扩展与帮助", Screen.SettingsDeviceLink, "设备直连 本地文件 授权 文件夹 读写 危险内容 虚拟屏 后台 全自动"),
            SettingEntry(MiaoIcons.Spark, "个性", personaSummary, "个性化", Screen.SettingsPersona, "个性 记忆 记忆库 语音 语音识别 本地识别 播报 称呼 昵称 提示词 人设 persona nickname memory voice"),
            SettingEntry(Icons.Rounded.Star, "外观主题", "$themeName · $modeLabel · 背景图", "个性化", Screen.SettingsAppearance, "主题 深色 浅色 壁纸 背景 颜色"),
            SettingEntry(Icons.Rounded.Notifications, "通知", notifySummary, "扩展与帮助", Screen.SettingsNotifications, "通知 完成 提醒 灵动岛 实时活动 横幅"),
            SettingEntry(MiaoIcons.Grid, "更多功能", "终端、产物、内置环境、设备控制、悬浮球、防烧屏、酒馆、子代理、备份恢复、运行日志等", "扩展与帮助", Screen.AllFeatures, "更多功能 全部功能 扩展 终端 浏览器 酒馆 子代理 导出源码 搜索 产物 内置环境 设备控制 悬浮球 防烧屏 备份 恢复 运行日志"),
            SettingEntry(MiaoIcons.FileDoc, "使用手册", "离线图文手册 · ${ManualCatalog.all.size} 篇 · 支持搜索", "扩展与帮助", Screen.Manual, "使用手册 手册 帮助 教程 指南 文档 manual 功能引导 教学 聚光灯"),
            SettingEntry(Icons.Rounded.List, "使用统计", "Token、余额消耗、上下文与缓存、启动次数、使用时长", "数据与关于", Screen.SettingsUsage, "使用统计 token 金额 时间 应用时长 启动 超级详情 余额 消耗 统计 刷新 缓存 上下文"),
            SettingEntry(Icons.Rounded.Delete, "存储空间", storageSummary, "数据与关于", Screen.SettingsData, "数据管理 存储 空间 清理 缓存 待办 记忆 日志 内置环境 linux"),
            SettingEntry(Icons.Rounded.Info, "关于", "版本 ${com.muyun.miao.BuildConfig.VERSION_NAME} · 检测更新 · 免责声明", "数据与关于", Screen.SettingsAbout, "版本 关于 许可 开源 更新 检查更新 免责声明"),
        )
    }

    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val filtered = remember(entries, trimmed) {
        if (trimmed.isBlank()) entries
        else entries.filter { e -> fuzzyEntryMatch(e.title, e.subtitle, e.section, e.keywords, trimmed) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "设置",
            subtitle = "模型与对话 · 个性（个性/记忆/语音）· 数据",
            onBack = onBack,
        )
        Spacer(Modifier.height(14.dp))

        // 设置搜索框
        MiaoInput(
            value = query,
            onValueChange = { if (it.length <= 40) query = it },
            modifier = Modifier.fillMaxWidth().tourAnchor("settings.search"),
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
                            onClick = { entry.action?.invoke() ?: onOpen(entry.screen) },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}


/** 模糊搜索：支持直接包含、忽略空格/大小写、以及按顺序的字符子序列匹配（记错字序/漏字也能搜到）。 */
private fun fuzzyEntryMatch(title: String, subtitle: String, section: String, keywords: String, query: String): Boolean {
    val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return true
    val fields = listOf(title, subtitle, section, keywords).map { it.lowercase() }
    return tokens.all { tok ->
        val compact = tok.filterNot { it.isWhitespace() || it == '-' || it == '_' }
        fields.any { f ->
            f.contains(tok) ||
                fuzzySubsequence(compact, f.filterNot { it.isWhitespace() || it == '-' || it == '_' })
        }
    }
}

private fun fuzzySubsequence(needle: String, haystack: String): Boolean {
    if (needle.isEmpty()) return true
    var i = 0
    for (c in haystack) {
        if (c == needle[i]) {
            i++
            if (i == needle.length) return true
        }
    }
    return i == needle.length
}

