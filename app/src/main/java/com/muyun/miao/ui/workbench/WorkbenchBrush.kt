// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll V2.22 feature/livedev/presentation/LiveDevBrush.kt (GPL-3.0)
// Modified by MuyunMiaoAI 2026-12-17: 适配本项目包名；宽度档位与颜色文案改为本地常量；
// 用于开发直显「涂画」层（四色墨水/笔宽/光晕/双指让位滚动/撤销与清空）。
package com.muyun.miao.ui.workbench

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/**
 * 画笔颜色（顺序 = 工具条圆点顺序；参考 Aiqyll BrushColor）。
 * 红=重点、蓝=备注、绿=保留、黄=待确认；红/蓝/绿/黄在白底与深底上都可辨。
 * 这是本文件唯一硬编码的颜色（用户可选的"墨水"，不随主题变化）。
 */
enum class BrushColor(val color: Color, val label: String) {
    RED(Color(0xFFE02B2B), "红色"),
    BLUE(Color(0xFF0F62E6), "蓝色"),
    GREEN(Color(0xFF10844A), "绿色"),
    YELLOW(Color(0xFFFFC53D), "黄色"),
}

/** 黄色在白底对比度低，需要一层深色 keyline；其余颜色不需要。 */
private fun needsKeyline(color: Color): Boolean = color == BrushColor.YELLOW.color

/** 笔迹描边色：需要 keyline 的用黑 60%，其余用本色的半透明光晕。 */
private fun inkHaloColor(color: Color): Color = if (needsKeyline(color)) {
    Color(0x99000000)
} else {
    color.copy(alpha = HALO_ALPHA)
}

/** 笔迹颜色对应中文名（用于告诉 AI 每一笔是什么颜色）。 */
fun brushColorLabel(color: Color): String =
    BrushColor.entries.firstOrNull { it.color == color }?.label ?: "标注"

/** 笔宽档位（dp）：细 / 中 / 粗（参考 Aiqyll BRUSH_WIDTH_PRESETS）。 */
private data class BrushWidthPreset(val widthDp: Float, val label: String)

private val BRUSH_WIDTH_PRESETS = listOf(
    BrushWidthPreset(2f, "细"),
    BrushWidthPreset(4f, "中"),
    BrushWidthPreset(7f, "粗"),
)

val BRUSH_WIDTH_STEP_COUNT: Int get() = BRUSH_WIDTH_PRESETS.size

const val DEFAULT_BRUSH_WIDTH_INDEX: Int = 1

fun brushWidthDp(index: Int): Float =
    BRUSH_WIDTH_PRESETS[index.coerceIn(0, BRUSH_WIDTH_PRESETS.lastIndex)].widthDp

fun brushWidthLabel(index: Int): String =
    BRUSH_WIDTH_PRESETS[index.coerceIn(0, BRUSH_WIDTH_PRESETS.lastIndex)].label

/** 一笔标注：坐标是内容坐标（相对预览区左上角的 px）；颜色与笔宽记在每一笔自身。 */
data class BrushStroke(
    val color: Color,
    val points: List<Offset>,
    val widthPx: Float,
)

/** 画笔层的全部可变状态（参考 Aiqyll BrushState）。 */
class BrushState {
    private companion object {
        const val MIN_STEP_PX = 0.6f
    }

    val strokes = mutableStateListOf<BrushStroke>()

    var livePoints: List<Offset> by mutableStateOf(emptyList())
        private set

    val strokeCount: Int get() = strokes.size

    val livePointsSnapshot: List<Offset> get() = livePoints

    fun begin(point: Offset) {
        livePoints = listOf(point)
    }

    fun append(point: Offset) {
        val last = livePoints.lastOrNull()
        if (last != null && (point - last).getDistance() < MIN_STEP_PX) return
        livePoints = livePoints + point
    }

    /** 落笔成一条笔画：颜色与笔宽在此刻记入，换色/换档不影响已画的笔。 */
    fun commit(color: Color, widthPx: Float) {
        if (livePoints.isEmpty()) return
        strokes.add(BrushStroke(color = color, points = livePoints, widthPx = widthPx))
        livePoints = emptyList()
    }

    /** 取消当前正在画的笔迹（双指滚动让位时使用，不产生笔画）。 */
    fun cancelLive() {
        livePoints = emptyList()
    }

    fun undo(): Boolean {
        if (livePoints.isNotEmpty()) {
            livePoints = emptyList()
            return true
        }
        return strokes.removeLastOrNull() != null
    }

    fun clear() {
        strokes.clear()
        livePoints = emptyList()
    }

    fun restore(snapshot: List<BrushStroke>) {
        strokes.clear()
        strokes.addAll(snapshot)
        livePoints = emptyList()
    }
}

/**
 * 画笔手势（参考 Aiqyll collectBrushStrokes 并增强）：
 * - 单指画线（消费事件，避免触发页面滚动/误触）；
 * - 出现第二根手指时取消当前笔迹并进入双指滚动：按两指平均 Y 位移回调 onScrollBy 驱动 WebView 滚动；
 * - 松手后若为多指滚动不落笔。
 */
suspend fun PointerInputScope.collectBrushStrokes(
    state: BrushState,
    color: () -> Color,
    widthPx: () -> Float,
    onScrollBy: (Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        state.begin(down.position)
        down.consume()
        val pointerId = down.id
        var multiTouch = false
        var lastAvgY: Float? = null
        try {
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    multiTouch = true
                    state.cancelLive()
                    val avgY = pressed.map { it.position.y }.average().toFloat()
                    val prev = lastAvgY
                    if (prev != null) {
                        val dy = prev - avgY
                        if (abs(dy) > 0.4f) onScrollBy(dy)
                    }
                    lastAvgY = avgY
                    event.changes.forEach { it.consume() }
                    continue
                }
                if (multiTouch) break
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) break
                state.append(change.position)
                change.consume()
            }
        } finally {
            if (multiTouch) state.cancelLive() else state.commit(color(), widthPx())
        }
    }
}

/** 压在 WebView 之上的标注层：宽的半透明光晕 + 实色细线（参考 Aiqyll BrushLayer）。 */
@Composable
fun BrushLayer(
    state: BrushState,
    liveColor: Color,
    liveWidthPx: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        state.strokes.forEach { drawInk(it.points, it.color, it.widthPx) }
        if (state.livePoints.isNotEmpty()) {
            drawInk(state.livePoints, liveColor, liveWidthPx)
        }
    }
}

/** 把点列画成一条带光晕的线；单点画成圆点（drawPath 画单点什么都不显示）。 */
private fun DrawScope.drawInk(points: List<Offset>, color: Color, strokeWidthPx: Float) {
    if (points.isEmpty()) return
    val core = strokeWidthPx.coerceAtLeast(MIN_STROKE_PX)
    if (points.size == 1) {
        val center = points.first()
        drawCircle(color = inkHaloColor(color), radius = core * HALO_SCALE / 2f, center = center)
        drawCircle(color = color, radius = core / 2f, center = center)
        return
    }
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (index in 1 until points.size) lineTo(points[index].x, points[index].y)
    }
    drawPath(
        path = path,
        color = inkHaloColor(color),
        style = Stroke(width = core * HALO_SCALE, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = core, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/** 把「预览位图 + 标注层」合成一张图（预留：后续做多模态截图发给 AI 时复用；参考 Aiqyll composeAnnotatedBitmap）。 */
@Suppress("unused")
fun composeAnnotatedBitmap(
    base: Bitmap,
    strokes: List<BrushStroke>,
    contentWidthPx: Float,
): Bitmap {
    if (strokes.isEmpty()) return base
    val composed = runCatching { base.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return base
    val canvas = android.graphics.Canvas(composed)
    val factor = if (contentWidthPx > 0f) composed.width / contentWidthPx else 1f
    val saveCount = canvas.save()
    if (abs(factor - 1f) > 0.01f) canvas.scale(factor, factor)

    val core = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val halo = Paint(core)

    strokes.forEach { stroke ->
        val widthPx = stroke.widthPx.coerceAtLeast(MIN_STROKE_PX)
        core.strokeWidth = widthPx
        halo.strokeWidth = widthPx * HALO_SCALE
        core.color = stroke.color.toArgb()
        halo.color = inkHaloColor(stroke.color).toArgb()
        if (stroke.points.size == 1) {
            val only = stroke.points.first()
            canvas.drawCircle(only.x, only.y, widthPx * HALO_SCALE / 2f, halo)
            canvas.drawCircle(only.x, only.y, widthPx / 2f, core)
            return@forEach
        }
        val path = android.graphics.Path().apply {
            moveTo(stroke.points.first().x, stroke.points.first().y)
            for (index in 1 until stroke.points.size) lineTo(stroke.points[index].x, stroke.points[index].y)
        }
        canvas.drawPath(path, halo)
        canvas.drawPath(path, core)
    }
    canvas.restoreToCount(saveCount)
    return composed
}

/** 画笔手势挂载器：非涂画模式不挂 pointerInput，不参与命中。 */
fun Modifier.brushGestures(
    enabled: Boolean,
    state: BrushState,
    color: () -> Color,
    widthPx: () -> Float,
    onScrollBy: (Float) -> Unit = {},
): Modifier = if (!enabled) {
    this
} else {
    this.pointerInput(state) {
        collectBrushStrokes(state = state, color = color, widthPx = widthPx, onScrollBy = onScrollBy)
    }
}

/** 光晕透明度：够压住页面内容，又不至于把下面的字糊成一片。 */
private const val HALO_ALPHA = 0.30f

/** 光晕比实线宽多少倍。 */
private const val HALO_SCALE = 2.6f

/** 笔宽下限：Paint.strokeWidth ≤ 0 在部分 ROM 上会被跳过（整笔不显示）。 */
private const val MIN_STROKE_PX = 0.8f
