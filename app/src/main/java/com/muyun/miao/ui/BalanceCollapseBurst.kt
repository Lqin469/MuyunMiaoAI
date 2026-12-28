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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.muyun.miao.core.ui.MiaoColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** v0.3.09：余额展开卡片点击收起时的水球过渡参数（根坐标系，像素）。 */
data class BalanceCollapseSpec(
    val id: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * v0.3.09：余额卡片收起「纯白 Q 弹水球」过渡（root 级覆盖层，绘制在输入框之上）：
 * 1. 整张展开卡片从四周向中心收缩，缩成一颗小巧的纯白水球（约 30dp，275ms）；
 * 2. 水球只掉落到聊天输入框上方（卡片区域底部即输入框正上方），下落带拉伸形变（450ms）；
 * 3. 触底 Q 弹：压扁 → 弹起一次（约 26dp 小跳）→ 再落地压扁（350ms）；
 * 4. 压扁的同时横向展开成胶囊（约 82dp 宽、37dp 高）并与真实余额胶囊交叉淡入（175ms）。
 * 无水球上方尾随小球；全程 1250ms 连续。左右微摆与落点微偏按 id 随机，每次略有差异。
 */
@Composable
fun BalanceCollapseBurst(
    spec: BalanceCollapseSpec,
    onNearEnd: () -> Unit,
    onFinished: () -> Unit,
) {
    val palette = MiaoColors.current
    val surface = palette.surface
    val accent = palette.primary
    val progress = remember(spec.id) { Animatable(0f) }
    val nearEndReported = remember(spec.id) { BooleanArray(1) }
    val rnd = remember(spec.id) { Random(spec.id * 7919 + 17) }
    val swayDir = remember(spec.id) { if (rnd.nextBoolean()) 1f else -1f }
    val swayDp = remember(spec.id) { 3f + rnd.nextFloat() * 5f }
    val driftDp = remember(spec.id) { (rnd.nextFloat() - 0.5f) * 10f }

    LaunchedEffect(spec.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1250, easing = LinearEasing),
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

        val rBall = 15.dp.toPx()
        val startX = w * 0.5f
        val startY = h * 0.5f
        // 落点：卡片区域底部（即聊天输入框正上方），横向对准右下角原胶囊位置
        val landX = w - 41.dp.toPx()
        val landY = h - rBall - 2.dp.toPx()
        val capX = w - 41.dp.toPx()
        val capY = h - 19.dp.toPx()
        val hopPx = 26.dp.toPx()
        val swayPx = swayDp.dp.toPx()
        val driftPx = driftDp.dp.toPx()

        val p = progress.value
        val pA = 0.22f
        val pB = 0.58f
        val pC = 0.86f

        fun drawShadow(cx: Float, cy: Float, rx: Float, ry: Float) {
            drawOval(
                color = Color.Black.copy(alpha = 0.16f),
                topLeft = Offset(cx - rx * 0.92f, cy - ry * 0.72f + 2.5.dp.toPx()),
                size = Size(rx * 1.84f, ry * 1.44f),
            )
        }

        fun drawWhiteBall(cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
            if (alpha <= 0.01f || rx <= 0f || ry <= 0f) return
            drawShadow(cx, cy, rx, ry)
            drawOval(
                color = Color.White.copy(alpha = alpha),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
            )
            drawOval(
                color = Color.Black.copy(alpha = 0.06f * alpha),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        when {
            p < pA -> {
                // 1) 整个展开卡片从四周向中心收缩成一颗纯白水球
                val t = easeInOutCubic((p / pA).coerceIn(0f, 1f))
                val rw = lerpF(w, rBall * 2f, t)
                val rh = lerpF(h, rBall * 2f, t)
                val radius = lerpF(20.dp.toPx(), rBall, t)
                val cardAlpha = 1f - 0.55f * t
                drawRoundRect(
                    color = surface.copy(alpha = 0.95f * cardAlpha),
                    topLeft = Offset(startX - rw / 2f, startY - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.30f * cardAlpha),
                    topLeft = Offset(startX - rw / 2f, startY - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                // 纯白水球在卡片中心成形
                val ballR = rBall * lerpF(0.25f, 1f, easeInOutCubic(((t - 0.25f) / 0.75f).coerceIn(0f, 1f)))
                drawWhiteBall(startX, startY, ballR, ballR, lerpF(0.4f, 1f, t))
            }
            p < pB -> {
                // 2) 纯白水球只掉落到聊天输入框上方（加速下落 + 轻微摆动 + 空中拉伸）
                val t = ((p - pA) / (pB - pA)).coerceIn(0f, 1f)
                val cx = lerpF(startX, landX + driftPx, easeInOutCubic(t)) +
                    swayDir * swayPx * sin(t * PI.toFloat() * 2f) * (1f - t * 0.6f)
                val cy = lerpF(startY, landY, t * t)
                val stretch = sin(t * PI.toFloat())
                val rx = rBall * (1f - 0.14f * stretch)
                val ry = rBall * (1f + 0.30f * stretch)
                drawWhiteBall(cx, cy, rx, ry, 1f)
            }
            p < pC -> {
                // 3) 触底 Q 弹：压扁 → 小跳一次 → 落地再压扁（弹性 squash & stretch）
                val t = ((p - pB) / (pC - pB)).coerceIn(0f, 1f)
                val air = sin(t * PI.toFloat())
                val contact = cos(t * PI.toFloat()) * cos(t * PI.toFloat())
                val cx = landX + driftPx
                val cy = landY - hopPx * air
                val rx = rBall * (1f - 0.12f * air + 0.34f * contact)
                val ry = rBall * (1f + 0.24f * air - 0.26f * contact)
                drawWhiteBall(cx, cy, rx, ry, 1f)
            }
            else -> {
                // 4) 压扁状态横向展开成胶囊，并与真实余额胶囊交叉淡入
                val t = ((p - pC) / (1f - pC)).coerceIn(0f, 1f)
                val e = easeInOutCubic(t)
                val startRx = rBall * 1.34f
                val startRy = rBall * 0.74f
                val cx = lerpF(landX + driftPx, capX, e)
                val cy = lerpF(landY, capY, e)
                val rx = lerpF(startRx, 41.dp.toPx(), e)
                val ry = lerpF(startRy, 18.5.dp.toPx(), e)
                val fade = if (t > 0.35f) (1f - (t - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
                val minX = cx - rx
                val minY = cy - ry
                if (fade > 0.01f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = fade),
                        topLeft = Offset(minX, minY),
                        size = Size(rx * 2f, ry * 2f),
                        cornerRadius = CornerRadius(ry, ry),
                    )
                    drawRoundRect(
                        color = accent.copy(alpha = 0.28f * fade),
                        topLeft = Offset(minX, minY),
                        size = Size(rx * 2f, ry * 2f),
                        cornerRadius = CornerRadius(ry, ry),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
        }
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
