package com.muyun.miao.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * v0.6.2：苹果风格玻璃液态模式（Liquid Glass）表面材质。
 *
 * 设计目标：通透、有厚度的液态玻璃 —— 中心清透透出背景、边缘有内壁增亮（bevel）、
 * 菲涅尔亮线、RGB 棱镜色散细边、左上镜面高光与右下环境色回光；文字仍用主题高对比前景色。
 *
 * 性能约束（硬性要求：流畅不卡顿、不影响功能）：
 * - 全部通过 `drawWithCache` 在 draw 阶段矢量绘制（Path + 渐变 Brush），**不引入实时模糊 / RenderEffect / 纹理采样 / 逐帧动画**，
 *   不会触发重组或重新布局，只在尺寸/主题变化时重建缓存，滚动与输入路径零额外开销；
 * - 不新增任何依赖，不改变原有 `background/border` 的布局与命中区域；
 * - 每个表面最多 8 次轻量 draw 调用（GPU 渐变填充），数量级与原实现（2 次 background+border）同阶。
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
    return this.drawWithCache {
        val path = buildGlassPath(shape, size, layoutDirection, this)
        onDrawBehind {
            drawLiquidGlassSurface(path, size, palette, fill, borderColor)
        }
    }
}

/**
 * 主色玻璃控件（主按钮 / 开关轨道 / 发送键）的液态高光覆盖层：
 * 在原有主色渐变上叠加顶部镜面高光、斜向反光带、内壁亮边与 RGB 色散细边。
 * 非液态模式直接返回原 Modifier（零变化）。
 */
fun Modifier.glassAccent(
    shape: Shape,
    palette: MiaoPalette,
    enabled: Boolean = true,
): Modifier {
    if (!palette.glassLiquid || !enabled) return this
    return this.drawWithCache {
        val path = buildGlassPath(shape, size, layoutDirection, this)
        onDrawBehind {
            drawLiquidGlassAccent(path, size, palette)
        }
    }
}

/** 构建与 Shape 完全一致的裁剪路径（圆角矩形 / 圆形 / 任意路径通用）。 */
private fun buildGlassPath(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): Path {
    val outline = shape.createOutline(size, layoutDirection, density)
    return Path().apply {
        when (outline) {
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
            is Outline.Rectangle -> addRect(outline.rect)
        }
    }
}

private fun DrawScope.drawLiquidGlassSurface(
    path: Path,
    size: Size,
    palette: MiaoPalette,
    fill: Color,
    borderColor: Color,
) {
    val dark = palette.isDark
    val w = size.width
    val h = size.height
    // 基础填充透明度下限：保证输入框/卡片上的文字在彩色流体背景下依然可读
    val a = fill.alpha.coerceIn(0.38f, 0.94f)

    // 1. 玻璃主体：顶部受光更亮 → 中部清透（透出背景流体）→ 底部带主色折射
    val core = Brush.verticalGradient(
        0.00f to lerp(fill, Color.White, if (dark) 0.12f else 0.30f).copy(alpha = (a * 0.94f).coerceAtMost(0.95f)),
        0.46f to fill.copy(alpha = (a * 0.80f).coerceAtLeast(0.26f)),
        1.00f to lerp(fill, palette.primary, if (dark) 0.18f else 0.06f).copy(alpha = (a * 0.90f).coerceAtMost(0.94f)),
        startY = 0f,
        endY = h,
    )
    drawPath(path = path, brush = core)

    clipPath(path) {
        // 2. 单一斜向渐变同时承担：左上镜面高光 + 右下环境色回光 + 底部主色折射。
        //    v0.6.2 性能收敛：把原来的 3 层全表面径向渐变 + 1 层斜向带合并为 1 次 draw，
        //    每个玻璃表面只保留“主体填充 + 斜向光泽”2 次全表面绘制，降低大面积 overdraw。
        drawRect(
            brush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = if (dark) 0.34f else 0.68f),
                0.16f to Color.White.copy(alpha = if (dark) 0.12f else 0.26f),
                0.36f to Color.Transparent,
                0.62f to Color.Transparent,
                0.84f to lerp(palette.accent, Color.White, if (dark) 0.06f else 0.18f)
                    .copy(alpha = if (dark) 0.26f else 0.34f),
                1.00f to palette.primary.copy(alpha = if (dark) 0.20f else 0.12f),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            topLeft = Offset.Zero,
            size = size,
        )

        // 3. 内壁厚度（bevel）：宽描边被圆角裁剪后只保留内半圈，形成渐变发光内缘
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.42f else 0.85f),
                    Color.White.copy(alpha = 0.16f),
                    Color.Transparent,
                    palette.primary.copy(alpha = if (dark) 0.24f else 0.16f),
                    palette.accent.copy(alpha = if (dark) 0.36f else 0.30f),
                ),
                startY = 0f,
                endY = h,
            ),
            style = Stroke(width = 10.dp.toPx()),
        )

        // 7. RGB 棱镜色散：左（青蓝）→ 右（粉红）的极细内缘彩边
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF63E6FF).copy(alpha = if (dark) 0.36f else 0.55f),
                    Color.Transparent,
                    Color.Transparent,
                    Color(0xFFFF9AD8).copy(alpha = if (dark) 0.32f else 0.50f),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            style = Stroke(width = 2.6.dp.toPx()),
        )

        // 8. 菲涅尔锐利亮线（上缘最亮，向下渐弱再轻微回亮）
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.62f else 0.96f),
                    Color.White.copy(alpha = 0.20f),
                    Color.White.copy(alpha = if (dark) 0.28f else 0.42f),
                ),
                startY = 0f,
                endY = h,
            ),
            style = Stroke(width = 1.8.dp.toPx()),
        )
    }

    // 9. 最外发丝线：浅色背景上仍能看清玻璃边界
    drawPath(path = path, color = borderColor, style = Stroke(width = 1.dp.toPx()))
}

private fun DrawScope.drawLiquidGlassAccent(
    path: Path,
    size: Size,
    palette: MiaoPalette,
) {
    val dark = palette.isDark
    val w = size.width
    val h = size.height
    clipPath(path) {
        // 单一斜向高光渐变（顶部镜面高光 → 透明 → 底部压暗），1 次绘制完成主色控件的玻璃光泽
        drawRect(
            brush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = if (dark) 0.30f else 0.42f),
                0.20f to Color.White.copy(alpha = if (dark) 0.12f else 0.16f),
                0.46f to Color.Transparent,
                0.74f to Color.Transparent,
                0.88f to Color.Black.copy(alpha = if (dark) 0.10f else 0.05f),
                1.00f to Color.Black.copy(alpha = if (dark) 0.20f else 0.10f),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            topLeft = Offset.Zero,
            size = size,
        )
        // 内壁高光环
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.52f else 0.88f),
                    Color.White.copy(alpha = 0.18f),
                    Color.Transparent,
                    Color.White.copy(alpha = if (dark) 0.24f else 0.34f),
                ),
                startY = 0f,
                endY = h,
            ),
            style = Stroke(width = 6.dp.toPx()),
        )
        // 色散细边
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF7CEBFF).copy(alpha = if (dark) 0.40f else 0.58f),
                    Color.Transparent,
                    Color.Transparent,
                    Color(0xFFFFA0DC).copy(alpha = if (dark) 0.34f else 0.50f),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            style = Stroke(width = 2.2.dp.toPx()),
        )
        // 顶缘亮线
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.66f else 0.95f),
                    Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = if (dark) 0.28f else 0.40f),
                ),
                startY = 0f,
                endY = h,
            ),
            style = Stroke(width = 1.6.dp.toPx()),
        )
    }
}

/** 液态模式下的主操作按钮画刷（镜面高光 → 主色 → 主色深）；非液态保持原主题主渐变。 */
fun liquidPrimaryBrush(palette: MiaoPalette): Brush =
    if (!palette.glassLiquid) {
        palette.primaryBrush()
    } else {
        Brush.verticalGradient(
            listOf(
                lerp(palette.primary, Color.White, 0.40f).copy(alpha = 0.96f),
                palette.primary.copy(alpha = 0.94f),
                lerp(palette.primaryDeep, palette.primary, 0.22f).copy(alpha = 0.94f),
            ),
        )
    }

/** 液态高光描边画刷（旧入口保留，供聊天页等自定义控件复用）。 */
fun liquidStrokeBrush(palette: MiaoPalette): Brush =
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (palette.isDark) 0.52f else 0.94f),
            Color.White.copy(alpha = 0.16f),
            palette.primary.copy(alpha = if (palette.isDark) 0.32f else 0.22f),
            Color.White.copy(alpha = 0.22f),
        ),
    )
