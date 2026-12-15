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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.ui.Screen

/**
 * 设置中心（入口页）：只放入口卡片，点击后进入各分区独立子页面（语义化路由）。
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
    val themeModeLabel = when (state.themeMode) {
        "dark" -> "深色"
        "system" -> "跟随系统"
        else -> "浅色"
    }
    val memoryStatus = if (state.memoryEnabled) "已开启" else "已关闭"
    val reasoningStatus = if (state.showReasoning) "显示思考过程" else "隐藏思考过程"
    val activeProvider = state.activeProvider
    val aiSummary = if (state.config.isConfigured) {
        "${activeProvider?.name ?: state.config.provider.label} · ${state.config.model} · 温度 ${state.temperature}"
    } else {
        "管理 AI 供应商、配置 API Key、拉取模型与生成参数"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(title = "设置", subtitle = "按分区进入各项设置", onBack = onBack)
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("个性化")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntryCard(
                icon = Icons.Rounded.Star,
                title = "外观主题",
                subtitle = "当前：$themeName · $themeModeLabel · 明暗/配色/自定义主色/自定义背景图",
                onClick = { onOpen(Screen.SettingsAppearance) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Favorite,
                title = "对话与记忆",
                subtitle = "记忆$memoryStatus · $reasoningStatus",
                onClick = { onOpen(Screen.SettingsConversation) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Person,
                title = "记忆库",
                subtitle = "根据使用习惯生成，可点击进入微调",
                onClick = { onOpen(Screen.Memory) },
            )
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("AI")
        SettingsEntryCard(
            icon = Icons.Rounded.Build,
            title = "AI 设置",
            subtitle = aiSummary,
            onClick = { onOpen(Screen.SettingsAi) },
        )
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("数据")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntryCard(
                icon = Icons.Rounded.List,
                title = "用量统计",
                subtitle = "会话数、消息数与约 Tokens；云端余额查询",
                onClick = { onOpen(Screen.SettingsUsage) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Delete,
                title = "数据管理",
                subtitle = "清空当前对话或全部会话历史",
                onClick = { onOpen(Screen.SettingsData) },
            )
            SettingsEntryCard(
                icon = Icons.Rounded.Info,
                title = "关于沐云杪AI",
                subtitle = "版本 0.1.8 · 开源许可与来源说明",
                onClick = { onOpen(Screen.SettingsAbout) },
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "设置中心只放入口，各分区独立成页并保留原有校验与状态",
            color = palette.textFaint,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 2.dp),
        )
        Spacer(Modifier.height(28.dp))
    }
}
