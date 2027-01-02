package com.muyun.miao.core.device.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.muyun.miao.core.ui.MiaoTheme
import com.muyun.miao.core.ui.MiaoThemeState

/**
 * 悬浮窗 ComposeView 的主题容器：跟随主界面当前主题（明暗 / 配色 / 自定义主色）。
 * 对应 Aiqyll 中 AgentOverlayService 的 `AIEditorTheme { ... }` 包裹。
 */
@Composable
internal fun OverlayMiaoTheme(content: @Composable () -> Unit) {
    val theme by MiaoThemeState.theme.collectAsState()
    val imageTheme by MiaoThemeState.imageTheme.collectAsState()
    val customColors by MiaoThemeState.customColors.collectAsState()
    val glassLiquid by MiaoThemeState.glassLiquid.collectAsState()
    MiaoTheme(
        themeId = theme.first,
        themeMode = theme.second,
        customColor = theme.third,
        imageTheme = imageTheme,
        customColors = customColors,
        glassLiquid = glassLiquid,
        content = content,
    )
}
