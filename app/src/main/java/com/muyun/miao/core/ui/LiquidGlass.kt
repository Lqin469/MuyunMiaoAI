package com.muyun.miao.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/**
 * v0.6.0：玻璃液态模式（Liquid Glass）表面工具。
 *
 * 设计原则：
 * - 非液态模式：与原实现逐像素一致（纯色填充 + 1dp 发丝描边），不影响既有主题；
 * - 液态模式：半透明竖向渐变（顶部高光 → 主体 → 底部主色折射）+ 竖向高光描边，
 *   不启用昂贵的实时模糊，保证列表/输入/滚动帧率；文字仍用主题高对比前景色，确保可读性。
 * - 所有全局按钮、输入框、卡片、开关、状态胶囊与输入区共享同一套表面与描边规则，保持视觉一致。
 */
fun Modifier.glassSurface(
    shape: Shape,
    palette: MiaoPalette,
    fill: Color = palette.glassSoft,
    borderColor: Color = palette.hairline,
): Modifier {
    if (!palette.glassLiquid) {
        return this
            .background(fill, shape)
            .border(1.dp, borderColor, shape)
    }
    val dark = palette.isDark
    val baseAlpha = fill.alpha.coerceIn(0.48f, 0.94f)
    val topFill = lerp(fill, Color.White, if (dark) 0.16f else 0.24f)
        .copy(alpha = (baseAlpha + 0.04f).coerceAtMost(0.95f))
    val midFill = fill.copy(alpha = (baseAlpha - 0.03f).coerceAtLeast(0.44f))
    val bottomFill = lerp(fill, palette.primary, if (dark) 0.16f else 0.08f).copy(alpha = baseAlpha)
    val topLine = Color.White.copy(alpha = if (dark) 0.44f else 0.92f)
    val bottomLine = palette.primary.copy(alpha = if (dark) 0.36f else 0.22f)
    return this
        .background(Brush.verticalGradient(listOf(topFill, midFill, bottomFill)), shape)
        .border(1.dp, Brush.verticalGradient(listOf(topLine, borderColor, bottomLine)), shape)
}

/** 液态模式下的主操作按钮画刷（高光 → 主色 → 主色深）；非液态保持原主题主渐变。 */
fun liquidPrimaryBrush(palette: MiaoPalette): Brush =
    if (!palette.glassLiquid) {
        palette.primaryBrush()
    } else {
        Brush.verticalGradient(
            listOf(
                lerp(palette.primary, Color.White, 0.24f).copy(alpha = 0.94f),
                palette.primary.copy(alpha = 0.92f),
                palette.primaryDeep.copy(alpha = 0.90f),
            ),
        )
    }

/** 液态高光描边画刷（按钮 / 图标键 / 开关 / 圆形主键共用）。 */
fun liquidStrokeBrush(palette: MiaoPalette): Brush =
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (palette.isDark) 0.46f else 0.90f),
            palette.primary.copy(alpha = if (palette.isDark) 0.32f else 0.22f),
            Color.White.copy(alpha = 0.18f),
        ),
    )
