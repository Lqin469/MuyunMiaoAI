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

/** 余额展开卡片点击收起时的水球过渡参数（根坐标系，像素）。 */
data class BalanceCollapseSpec(
    val id: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

/**
 * v0.3.11：余额卡片收起「主题色 Q 弹水球」过渡（root 级覆盖层，绘制在输入框之上；浅色为纯白、深色跟随深色 surface）：
 * 1. 整张展开卡片从四周向右侧余额位置收缩，缩成一颗小巧的纯白水球（约 30dp，280ms）；
 * 2. 水球沿胶囊所在竖线**直直向下**掉落到聊天输入框上方（无左右摆动/随机横移，420ms，加速下落 + 空中拉伸）；
 * 3. 触底 Q 弹：压扁 → 弹起一次（约 22dp 小跳）→ 落回压扁（320ms）；
 * 4. 压扁的同时横向展开成胶囊（约 82dp 宽、37dp 高）并与真实余额胶囊交叉淡入（约 200ms）。
 * 全程约 1220ms 连续。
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
    // v0.3.11：水球与胶囊跟随主题明暗——浅色为纯白，深色取深色 surface，避免深色模式出现白色水球与深色胶囊割裂
    val rimColor = if (palette.isDark) accent.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.06f)
    val shadowColor = Color.Black.copy(alpha = if (palette.isDark) 0.30f else 0.16f)
    val progress = remember(spec.id) { Animatable(0f) }
    val nearEndReported = remember(spec.id) { BooleanArray(1) }

    LaunchedEffect(spec.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1220, easing = LinearEasing),
        ) {
            if (value >= 0.86f && !nearEndReported[0]) {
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
        // 落点：卡片区域底部（即聊天输入框正上方），横向与收起后的余额胶囊中心对齐
        val capX = w - 41.dp.toPx()
        val capY = h - 19.dp.toPx()
        val startX = w * 0.5f
        val startY = h * 0.5f
        val landX = capX
        val landY = h - rBall - 2.dp.toPx()
        val hopPx = 22.dp.toPx()

        val p = progress.value
        val pA = 0.24f   // 收球
        val pB = 0.58f   // 直落
        val pC = 0.84f   // 弹跳
        // 余下 16% 压扁展开成胶囊

        fun drawShadow(cx: Float, cy: Float, rx: Float, ry: Float) {
            drawOval(
                color = shadowColor,
                topLeft = Offset(cx - rx * 0.92f, cy - ry * 0.72f + 2.5.dp.toPx()),
                size = Size(rx * 1.84f, ry * 1.44f),
            )
        }

        fun drawWhiteBall(cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
            if (alpha <= 0.01f || rx <= 0f || ry <= 0f) return
            drawShadow(cx, cy, rx, ry)
            drawOval(
                color = surface.copy(alpha = alpha),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
            )
            drawOval(
                color = rimColor.copy(alpha = rimColor.alpha * alpha),
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        when {
            p < pA -> {
                // 1) 整个展开卡片从四周向余额胶囊所在的右侧位置收缩成一颗纯白水球
                val t = easeInOutCubic((p / pA).coerceIn(0f, 1f))
                val cx = lerpF(startX, landX, t)
                val cy = startY
                val rw = lerpF(w, rBall * 2f, t)
                val rh = lerpF(h, rBall * 2f, t)
                val radius = lerpF(20.dp.toPx(), rBall, t)
                val cardAlpha = 1f - 0.55f * t
                drawRoundRect(
                    color = surface.copy(alpha = 0.95f * cardAlpha),
                    topLeft = Offset(cx - rw / 2f, cy - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.30f * cardAlpha),
                    topLeft = Offset(cx - rw / 2f, cy - rh / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                // 纯白水球在卡片收缩终点成形
                val ballR = rBall * lerpF(0.25f, 1f, easeInOutCubic(((t - 0.25f) / 0.75f).coerceIn(0f, 1f)))
                drawWhiteBall(cx, cy, ballR, ballR, lerpF(0.4f, 1f, t))
            }
            p < pB -> {
                // 2) 纯白水球沿竖线直直下落（加速 + 轻微空中拉伸），不再左右摆动/随机偏移
                val t = ((p - pA) / (pB - pA)).coerceIn(0f, 1f)
                val cx = landX
                val cy = lerpF(startY, landY, t * t)
                val stretch = sin(t * PI.toFloat())
                val rx = rBall * (1f - 0.14f * stretch)
                val ry = rBall * (1f + 0.30f * stretch)
                drawWhiteBall(cx, cy, rx, ry, 1f)
            }
            p < pC -> {
                // 3) 触底 Q 弹：压扁 → 小跳一次 → 落回再压扁（弹性 squash & stretch）
                val t = ((p - pB) / (pC - pB)).coerceIn(0f, 1f)
                val air = sin(t * PI.toFloat())
                val contact = cos(t * PI.toFloat()) * cos(t * PI.toFloat())
                val cx = landX
                val cy = landY - hopPx * air
                val rx = rBall * (1f - 0.12f * air + 0.32f * contact)
                val ry = rBall * (1f + 0.24f * air - 0.24f * contact)
                drawWhiteBall(cx, cy, rx, ry, 1f)
            }
            else -> {
                // 4) 落回压扁状态后横向展开成胶囊，并与真实余额胶囊交叉淡入
                val t = ((p - pC) / (1f - pC)).coerceIn(0f, 1f)
                val e = easeInOutCubic(t)
                val startRx = rBall * 1.32f
                val startRy = rBall * 0.76f
                val cx = lerpF(landX, capX, e)
                val cy = lerpF(landY, capY, e)
                val rx = lerpF(startRx, 41.dp.toPx(), e)
                val ry = lerpF(startRy, 18.5.dp.toPx(), e)
                val fade = if (t > 0.35f) (1f - (t - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
                val minX = cx - rx
                val minY = cy - ry
                if (fade > 0.01f) {
                    drawRoundRect(
                        color = surface.copy(alpha = fade),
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
