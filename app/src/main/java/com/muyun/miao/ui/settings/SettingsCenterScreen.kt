package com.muyun.miao.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.ui.Screen

/**
 * 设置中心（简洁入口页）：只放分组入口卡片，点击进入对应子页。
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "设置", subtitle = "AI 与扩展 · 外观 · 数据", onBack = onBack)
        Spacer(Modifier.height(16.dp))

        SettingsGroupLabel("AI 与扩展")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntryCard(
                icon = Icons.Rounded.Build,
                title = "AI 设置",
                subtitle = aiSummary,
                onClick = { onOpen(Screen.SettingsAi) },
            )
            SettingsEntryCard(
                icon = MiaoIcons.Grid,
                title = "本地模型参数",
                subtitle = localSummary,
                onClick = { onOpen(Screen.SettingsLocalModel) },
            )
            SettingsEntryCard(
                icon = MiaoIcons.Spark,
                title = "插件/skills",
                subtitle = skillSummary,
                onClick = { onOpen(Screen.SettingsSkills) },
            )
            SettingsEntryCard(
                icon = MiaoIcons.Layers,
                title = "MCP 服务",
                subtitle = mcpSummary,
                onClick = { onOpen(Screen.SettingsMcp) },
            )
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("个性化")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntryCard(
                icon = Icons.Rounded.Star,
                title = "外观主题",
                subtitle = "$themeName · $modeLabel · 背景图",
                onClick = { onOpen(Screen.SettingsAppearance) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Favorite,
                title = "对话与记忆",
                subtitle = "记忆${if (state.memoryEnabled) "已开启" else "已关闭"} · 思考过程${if (state.showReasoning) "显示" else "隐藏"}",
                onClick = { onOpen(Screen.SettingsConversation) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Person,
                title = "记忆库",
                subtitle = "按使用习惯生成，可进入微调",
                onClick = { onOpen(Screen.Memory) },
            )
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("数据")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntryCard(
                icon = Icons.Rounded.List,
                title = "使用统计",
                subtitle = "Token、金额、每日 AI 与应用使用时间（今天/昨天/本月/上月/全部）",
                onClick = { onOpen(Screen.SettingsUsage) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Delete,
                title = "数据管理",
                subtitle = "清空对话记录",
                onClick = { onOpen(Screen.SettingsData) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Info,
                title = "关于",
                subtitle = "版本 0.1.17 · 开源许可",
                onClick = { onOpen(Screen.SettingsAbout) },
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}
