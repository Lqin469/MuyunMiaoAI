package com.muyun.miao.core.device.overlay

/**
 * 悬浮窗的窗口几何（纯函数，便于单测）。
 *
 * V1.75 起窗口锚点改为**底部**（`Gravity.BOTTOM or Gravity.START`）：以形象底边为基准，
 * 气泡向上长、形象不动。之前用顶部锚点时，气泡一变高就把窗口整体撑高、形象被往下推，
 * 撞到屏幕底边后系统再上推，表现为"被气泡顶得抽搐"。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/domain/OverlayWindowGeometry.kt
 * Modified: 仅改包名，逻辑与常量照搬。
 */
object OverlayWindowGeometry {

    /** 展开态气泡基准宽度（dp）；实际宽度 = 基准 × 缩放。 */
    const val BUBBLE_BASE_WIDTH_DP = 240

    /** 收起态/展开态形象基准尺寸（dp）。 */
    const val AVATAR_BASE_SIZE_DP = 56

    /**
     * 悬浮球内容的内边距（dp，**单边**）。窗口宽 = (形象基准 + 2×该值) × 球缩放。
     *
     * 这个值同时被服务（算窗口宽）与 Compose 侧（画内边距）使用，必须只有一处定义：
     * 之前两边各写一份字面量，球缩到 0.6 时内容比窗口宽 1.6dp，头像被压小、状态点被裁。
     */
    const val BALL_PADDING_DP = 2f

    /** 悬浮球窗口基准宽度（dp，未乘球缩放）：形象 + 左右内边距。 */
    const val BALL_WINDOW_BASE_WIDTH_DP = AVATAR_BASE_SIZE_DP + BALL_PADDING_DP * 2

    /** 气泡高度上限占屏幕高度的比例：只在极端长文本时生效，避免把形象顶出屏幕。 */
    const val BUBBLE_MAX_HEIGHT_FRACTION = 0.55f

    /**
     * 旧版「距顶部比例」→ 新版「距底部比例」。
     *
     * 旧值 0 表示贴顶，新语义下贴顶 = 距底部为 1；反之亦然。忽略窗口自身高度带来的误差
     * （≤ 一个气泡高度，视觉上可接受），迁移一次后即写回，不再参与后续计算。
     */
    fun topRatioToBottomRatio(oldTopRatio: Float): Float =
        (1f - oldTopRatio).coerceIn(0f, 1f)

    /** 气泡高度上限（dp）：屏幕高度 × [BUBBLE_MAX_HEIGHT_FRACTION]，至少留 1dp 给滚动。 */
    fun maxBubbleHeightDp(screenHeightDp: Int): Int {
        if (screenHeightDp <= 0) return 1
        return (screenHeightDp * BUBBLE_MAX_HEIGHT_FRACTION).toInt().coerceAtLeast(1)
    }
}

/** 气泡四角，用于"与球贴合的那个角要收小"的视觉处理。 */
enum class BubbleCorner { TOP_START, TOP_END, BOTTOM_START, BOTTOM_END }

/**
 * 气泡相对于球的位置（一体化视觉的关键输入）。
 *
 * 球可能在气泡的左侧/右侧、上方/下方，气泡的**贴合角**必须跟着变：
 * 只有左下角收小，球一旦翻到右边或翻到下方，那个"小尖角"就指向空气，看起来是两张不相关的卡片。
 *
 * @param ballOnRight 球在气泡右侧（气泡在球左边）
 * @param ballBelow 球在气泡下方（气泡在球上方）
 */
data class BubbleAnchor(
    val ballOnRight: Boolean = false,
    val ballBelow: Boolean = true
) {
    /** 面对球的那个角：水平看球在哪一侧，垂直看球在上下哪一侧。 */
    val corner: BubbleCorner
        get() = when {
            ballBelow && !ballOnRight -> BubbleCorner.BOTTOM_START
            ballBelow && ballOnRight -> BubbleCorner.BOTTOM_END
            !ballBelow && !ballOnRight -> BubbleCorner.TOP_START
            else -> BubbleCorner.TOP_END
        }
}

/** 一次气泡落位的结果：窗口坐标（px）+ 由此得出的贴合角。 */
data class BubblePlacement(
    val x: Int,
    val y: Int,
    val anchor: BubbleAnchor
)

/**
 * 计算气泡窗口位置与贴合角（纯函数，JVM 可测）。
 *
 * 三条规则（顺序不能换，都是踩过坑的）：
 * 1. **横向**先试右侧：球右边放得下就贴右边，否则翻到球左边并钳在屏幕内；
 * 2. **纵向**先试上方（y 是距屏幕底部的距离，所以"上方"= 球 y + 球高 + gap），放不下就翻到下方；
 * 3. 两个方向都做一次屏幕内钳制，避免贴边时窗口被裁掉半截。
 *
 * 气泡高度为 0（首帧未测量）时按"放上方"处理，等布局回调再精修。
 */
fun placeBubble(
    ballX: Int,
    ballY: Int,
    ballSize: Int,
    bubbleWidth: Int,
    bubbleHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
    gapPx: Int,
    topInsetPx: Int
): BubblePlacement {
    val safeW = screenWidth.coerceAtLeast(0)
    val safeH = screenHeight.coerceAtLeast(0)
    val bw = bubbleWidth.coerceAtLeast(0)
    val bh = bubbleHeight.coerceAtLeast(0)

    val rightCandidate = ballX + ballSize
    val fitsRight = safeW <= 0 || rightCandidate + bw <= safeW
    val x = if (fitsRight) {
        rightCandidate
    } else {
        (ballX - bw).coerceAtLeast(0)
    }.coerceIn(0, (safeW - bw).coerceAtLeast(0))
    val ballOnRight = !fitsRight

    val aboveY = ballY + ballSize + gapPx
    // 高度还没测量（首帧）时按"放上方"处理：贴合角也要跟着按"球在下方"给，
    // 否则首帧会先画成"球在上方"的圆角，等布局回调再跳一次。
    val ballBelow = bh <= 0 || safeH <= 0 || aboveY + bh <= safeH - topInsetPx
    val y = if (ballBelow) {
        aboveY.coerceAtMost((safeH - bh - topInsetPx).coerceAtLeast(0))
    } else {
        (ballY - gapPx - bh).coerceIn(0, (safeH - bh).coerceAtLeast(0))
    }

    return BubblePlacement(
        x = x,
        y = y,
        anchor = BubbleAnchor(ballOnRight = ballOnRight, ballBelow = ballBelow)
    )
}
