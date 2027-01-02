package com.muyun.miao.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * v0.6.3：苹果风格玻璃液态模式（Liquid Glass）表面材质。
 *
 * 两条渲染路径：
 * 1. **API 33+（首选）**：AGSL RuntimeShader 真实采样环境光场位图（[LiquidGlassEnv]），
 *    按圆角矩形 SDF 曲率在边缘做偏移折射 + RGB 三通道色散 + 菲涅尔描边；中心 `bend=0` 不做偏移、
 *    只保留极薄色调（uCenterAlpha），因此**清透、能透出背后内容且边缘折射清晰可见**；
 * 2. **API < 33 / 着色器创建失败（回退）**：纯 `drawWithCache` 矢量分层（主体渐变 + 斜向高光 +
 *    bevel 内壁 + RGB 色散细边 + 菲涅尔亮线 + 发丝线），继续保证通透观感与零逐帧开销。
 *
 * 性能与稳定性：
 * - 每条玻璃表面只缓存 1 个 RuntimeShader + 1 次 drawPath（比矢量版 6 次 draw 更少）；
 * - 环境位图仅在主题/窗口尺寸变化时生成一次（1/2 分辨率），非逐帧生成；
 * - 无实时模糊 / RenderEffect / 逐帧动画；不改变布局、命中区域与触摸行为。
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    palette: MiaoPalette,
    fill: Color = palette.glassSoft,
    borderColor: Color = palette.hairline,
    lensZoom: Float = 1f,
    /** 中心薄雾透明度覆盖（-1 = 按 fill.alpha 自动；弹窗/遮罩类用较高值保证文字可读） */
    centerAlpha: Float = -1f,
): Modifier {
    if (!palette.glassLiquid) {
        return this
            .background(fill, shape)
            .border(1.dp, borderColor, shape)
    }
    val renderer = remember { LiquidGlassRenderer() }
    return this
        .onGloballyPositioned { coords ->
            val pos = coords.positionInWindow()
            renderer.originX = pos.x.toFloat()
            renderer.originY = pos.y.toFloat()
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = glassPathOf(outline, size)
            val rounded = outline is Outline.Rounded
            val radiusPx = if (outline is Outline.Rounded) {
                val rr = outline.roundRect
                maxOf(
                    rr.topLeftCornerRadius.x,
                    rr.topRightCornerRadius.x,
                    rr.bottomLeftCornerRadius.x,
                    rr.bottomRightCornerRadius.x,
                )
            } else {
                0f
            }
            onDrawBehind {
                // AGSL 真实折射（仅圆角形状）；不可用/失败时走矢量回退，保证任何设备都不花屏
                val agslDrawn = rounded && renderer.draw(this, path, size, radiusPx, palette, fill, lensZoom, centerAlpha)
                if (!agslDrawn) {
                    drawLiquidGlassSurface(path, size, palette, fill, borderColor)
                }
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
): Path = glassPathOf(shape.createOutline(size, layoutDirection, density), size)

private fun glassPathOf(outline: Outline, size: Size): Path = Path().apply {
    when (outline) {
        is Outline.Rounded -> addRoundRect(outline.roundRect)
        is Outline.Generic -> addPath(outline.path)
        is Outline.Rectangle -> addRect(outline.rect)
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
