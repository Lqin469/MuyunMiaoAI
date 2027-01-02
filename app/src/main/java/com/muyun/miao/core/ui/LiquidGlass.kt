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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * v0.6.5：无色透明玻璃液态模式（Clear Liquid Glass）表面材质。
 *
 * 两条渲染路径：
 * 1. **API 33+（首选）**：AGSL RuntimeShader 真实采样环境光场位图（[LiquidGlassEnv]），
 *    按圆角矩形 SDF 曲率在边缘做偏移折射 + 菲涅尔描边；**全部为中性色**（浅色白 / 深色中性灰），
 *    不混入主题主色/强调色，中心 `bend=0` 只按 uCenterAlpha 决定透明程度（卡片/胶囊为 0 = 背景 1:1 透出）；
 * 2. **API < 33 / 着色器创建失败（回退）**：纯 `drawWithCache` 矢量分层（中性白薄层 + 斜向高光 +
 *    中性 bevel 内壁 + 菲涅尔亮线 + 发丝线），同样不含任何色相，零逐帧开销。
 *
 * 性能与稳定性：
 * - 每条玻璃表面只缓存 1 个 RuntimeShader + 1 次 drawPath（比矢量版多次 draw 更少）；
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
    // 基础填充透明度：仅决定不透明度系数，不再带入任何主题色（v0.6.5 无色透明玻璃）
    val k = (fill.alpha / 0.9f).coerceIn(0.35f, 1f)

    // 1. 玻璃主体：中性白（深色为中性浅灰）薄层 —— 顶部受光略亮 → 中部最清透 → 底部轻微回光，不含任何色相
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = (if (dark) 0.22f else 0.40f) * k),
            0.46f to Color.White.copy(alpha = (if (dark) 0.05f else 0.08f) * k),
            1.00f to Color.White.copy(alpha = (if (dark) 0.14f else 0.22f) * k),
            startY = 0f,
            endY = h,
        ),
    )

    clipPath(path) {
        // 2. 单一斜向镜面光泽（左上白 → 透明 → 右下极淡白），不再混入主色/强调色
        drawRect(
            brush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = if (dark) 0.30f else 0.56f),
                0.16f to Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                0.36f to Color.Transparent,
                0.62f to Color.Transparent,
                0.84f to Color.White.copy(alpha = if (dark) 0.10f else 0.16f),
                1.00f to Color.White.copy(alpha = if (dark) 0.06f else 0.10f),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            topLeft = Offset.Zero,
            size = size,
        )

        // 3. 内壁厚度（bevel）：中性白渐变内缘（顶部最亮 → 透明 → 底部略回亮）
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.40f else 0.80f),
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent,
                    Color.White.copy(alpha = if (dark) 0.16f else 0.24f),
                ),
                startY = 0f,
                endY = h,
            ),
            style = Stroke(width = 10.dp.toPx()),
        )

        // 4. 菲涅尔锐利亮线（上缘最亮，向下渐弱再轻微回亮）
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

    // 5. 最外发丝线：浅色背景上仍能看清玻璃边界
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
        // 单一斜向中性光泽（顶部镜面高光 → 透明 → 底部轻微压暗），1 次绘制完成玻璃控件的镜面质感
        drawRect(
            brush = Brush.linearGradient(
                0.00f to Color.White.copy(alpha = if (dark) 0.30f else 0.46f),
                0.20f to Color.White.copy(alpha = if (dark) 0.12f else 0.18f),
                0.46f to Color.Transparent,
                0.74f to Color.Transparent,
                0.88f to Color.Black.copy(alpha = if (dark) 0.10f else 0.04f),
                1.00f to Color.Black.copy(alpha = if (dark) 0.20f else 0.08f),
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
    // 中性发丝描边：保证无色玻璃控件在浅色/深色底上都有清晰边界
    drawPath(
        path = path,
        color = if (dark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/**
 * 液态模式下的主操作按钮画刷：v0.6.5 起为**无色透明玻璃**（浅色中性白 / 深色中性浅灰），
 * 不再使用主色渐变染色；文字与图标颜色由调用方按明暗切换为主色/白色。
 * 非液态保持原主题主渐变。
 */
fun liquidPrimaryBrush(palette: MiaoPalette): Brush =
    if (!palette.glassLiquid) {
        palette.primaryBrush()
    } else if (palette.isDark) {
        Brush.verticalGradient(listOf(Color(0xCC2C2C30), Color(0x991D1D20)))
    } else {
        Brush.verticalGradient(listOf(Color(0xE6FFFFFF), Color(0xB8FFFFFF)))
    }

/** 液态高光描边画刷（无色版：仅中性白，供聊天页等自定义控件复用）。 */
fun liquidStrokeBrush(palette: MiaoPalette): Brush =
    Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (palette.isDark) 0.52f else 0.94f),
            Color.White.copy(alpha = 0.16f),
            Color.White.copy(alpha = if (palette.isDark) 0.28f else 0.34f),
            Color.White.copy(alpha = 0.22f),
        ),
    )
