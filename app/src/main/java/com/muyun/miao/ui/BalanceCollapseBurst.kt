package com.muyun.miao.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.muyun.miao.core.ui.MiaoColors
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** v0.3.08：余额展开卡片点击收起时的水球过渡参数（根坐标系，像素）。 */
data class BalanceCollapseSpec(
    val id: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * v0.3.08：余额卡片收起「水流」过渡（root 级覆盖层，绘制在输入框之上）：
 * 1. 整个展开卡片从四周向中心收缩成一个水球（圆角矩形 → 圆形，390ms）；
 * 2. 水球呈水流状向下方随机摆动掉落（重力加速 + 左右摆动 + 轻微拉伸 + 尾随小水滴，560ms）；
 * 3. 水球触底后弹回右上角余额胶囊位置（过冲回弹），并压扁拉长成胶囊形状（540ms）；
 * 4. 末尾 14% 与真实余额胶囊交叉淡入，落回原位变为余额。
 * 全程 1500ms 连续动画；参数（摆动幅度/方向/掉落深度）按 id 随机，每次掉落形态略有差异。
 */
@Composable
fun BalanceCollapseBurst(
    spec: BalanceCollapseSpec,
    onNearEnd: () -> Unit,
    onFinished: () -> Unit,
) {
    val palette = MiaoColors.current
    val accent = palette.primary
    val surface = palette.surface
    val border = accent.copy(alpha = 0.32f)
    val progress = remember(spec.id) { Animatable(0f) }
    val nearEndReported = remember(spec.id) { BooleanArray(1) }
    val rnd = remember(spec.id) { Random(spec.id * 7919 + 17) }
    val wobbleAmp = remember(spec.id) { 10f + rnd.nextFloat() * 12f } // dp
    val wobbleDir = remember(spec.id) { if (rnd.nextBoolean()) 1f else -1f }
    val fallDp = remember(spec.id) { 120f + rnd.nextFloat() * 70f }
    val driftDp = remember(spec.id) { (rnd.nextFloat() - 0.5f) * 28f }

    LaunchedEffect(spec.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = LinearEasing),
        ) {
            if (value >= 0.86f && nearEndReported[0] == false) {
                nearEndReported[0] = true
                onNearEnd()
            }
        }
        onFinished()
    }

    val density = LocalDensity.current
    val widthDp = with(density) { spec.width.toDp() }
    val heightDp = with(density) { spec.height.toDp() }
    if (spec.width <= 0 || spec.height <= 0) return

    Canvas(
        modifier = Modifier
            .offset { IntOffset(spec.left, spec.top) }
            .size(widthDp, heightDp),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val rBall = 25.dp.toPx()
        val ballCx = w * 0.54f
        val ballCy = h * 0.48f
        // 目标胶囊中心：卡片槽右上角（余额胶囊原位置）
        val capCx = w - 44.dp.toPx()
        val capCy = 19.dp.toPx()
        val fallPx = fallDp.dp.toPx()
        val wobblePx = wobbleAmp.dp.toPx()
        val driftPx = driftDp.dp.toPx()

        val p = progress.value
        val phaseA = 0.26f
        val phaseB = 0.64f
        when {
            p < phaseA -> {
                // 1) 整个卡片从四周收缩成一个球
                val t = easeInOutCubic((p / phaseA).coerceIn(0f, 1f))
                val cx = lerpF(w / 2f, ballCx, t)
                val cy = lerpF(h / 2f, ballCy, t)
                val rw = lerpF(w, rBall * 2f, t)
                val rh = lerpF(h, rBall * 2f, t)
                val radius = lerpF(20.dp.toPx(), rBall, t)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            surface.copy(alpha = 0.97f),
                            surface.copy(alpha = 0.93f),
                            accent.copy(alpha = 0.14f),
                        ),
                        startY = cy - rh / 2f,
                        endY = cy + rh / 2f,
                    ),
                    topLeft = Offset(cx - rw / 2f, cy - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                )
                drawRoundRect(
                    color = border.copy(alpha = 0.75f),
                    topLeft = Offset(cx - rw / 2f, cy - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                if (t > 0.42f) {
                    val a = ((t - 0.42f) / 0.58f).coerceIn(0f, 1f)
                    drawOval(
                        color = Color.White.copy(alpha = 0.34f * a),
                        topLeft = Offset(cx - rw * 0.26f, cy - rh * 0.36f),
                        size = Size(rw * 0.34f, rh * 0.20f),
                    )
                }
            }
            p < phaseB -> {
                // 2) 水球向下随机掉落（加速 + 左右摆动 + 拉伸 + 尾随水滴）
                val t = ((p - phaseA) / (phaseB - phaseA)).coerceIn(0f, 1f)
                val cy = ballCy + fallPx * t * t
                val cx = ballCx + driftPx * t + wobbleDir * wobblePx * sin(t * PI.toFloat() * 2.2f)
                val squeeze = sin(t * PI.toFloat() * 3f)
                val rx = rBall * (1f + 0.16f * squeeze)
                val ry = rBall * (1f - 0.13f * squeeze + 0.12f * t)
                // 尾随小水滴（上方渐隐）
                for (i in 0 until 3) {
                    val k = (i + 1) / 4f
                    val tr = (t - k * 0.18f).coerceAtLeast(0f)
                    val tx = ballCx + driftPx * tr + wobbleDir * wobblePx * 0.6f * sin(tr * PI.toFloat() * 2.2f)
                    val ty = ballCy + fallPx * tr * tr - rBall * (1.1f + k * 0.9f)
                    val dropAlpha = (0.35f - k * 0.08f).coerceAtLeast(0.08f) * (0.4f + 0.6f * t)
                    drawCircle(
                        color = surface.copy(alpha = dropAlpha),
                        radius = rBall * (0.30f - k * 0.06f),
                        center = Offset(tx, ty),
                    )
                    drawCircle(
                        color = border.copy(alpha = dropAlpha * 0.8f),
                        radius = rBall * (0.30f - k * 0.06f),
                        center = Offset(tx, ty),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                drawWaterBlob(cx, cy, rx, ry, surface, border, accent, 1f)
            }
            else -> {
                // 3) 触底弹回右上角余额胶囊位置，并压扁成胶囊；末尾与真实胶囊交叉淡入
                val t = ((p - phaseB) / (1f - phaseB)).coerceIn(0f, 1f)
                val lowT = 1f
                val lowX = ballCx + driftPx * lowT + wobbleDir * wobblePx * sin(lowT * PI.toFloat() * 2.2f)
                val lowY = ballCy + fallPx
                // 水平先平滑回位，垂直用 easeOutBack 过冲再回弹（弹回胶囊位置）
                val hx = easeInOutCubic(t)
                val vy = easeOutBack(t, 1.9f)
                val cx = lerpF(lowX, capCx, hx)
                val cy = lerpF(lowY, capCy, vy)
                // 形状：椭球 → 胶囊（横向拉长、高度压到 18dp）
                val morph = easeInOutCubic(((t - 0.30f) / 0.70f).coerceIn(0f, 1f))
                val rx = lerpF(rBall, 40.dp.toPx(), morph)
                val ry = lerpF(rBall * 1.08f, 18.dp.toPx(), morph)
                val fade = if (t > 0.84f) (1f - (t - 0.84f) / 0.16f).coerceIn(0f, 1f) else 1f
                drawWaterBlob(cx, cy, rx, ry, surface, border, accent, fade)
            }
        }
    }
}

private fun DrawScope.drawWaterBlob(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    surface: Color,
    border: Color,
    accent: Color,
    alpha: Float,
) {
    if (rx <= 0f || ry <= 0f || alpha <= 0f) return
    drawOval(
        brush = Brush.verticalGradient(
            colors = listOf(
                surface.copy(alpha = 0.98f * alpha),
                surface.copy(alpha = 0.94f * alpha),
                accent.copy(alpha = 0.16f * alpha),
            ),
            startY = cy - ry,
            endY = cy + ry,
        ),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
    )
    drawOval(
        color = border.copy(alpha = 0.8f * alpha),
        topLeft = Offset(cx - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = 1.2.dp.toPx()),
    )
    // 水光高光
    drawOval(
        color = Color.White.copy(alpha = 0.36f * alpha),
        topLeft = Offset(cx - rx * 0.52f, cy - ry * 0.62f),
        size = Size(rx * 0.52f, ry * 0.34f),
    )
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

/** 过冲缓出（弹回过冲）：t=0→0，中途 >1（高于目标），末尾回到 1。 */
private fun easeOutBack(t: Float, overshoot: Float): Float {
    val c1 = overshoot
    val c3 = c1 + 1f
    val u = t - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}
