package com.muyun.miao.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween

/**
 * 动效令牌（全新定义）。
 * 数值参考：dsh-Go 公开动效常量（AGPL-3.0，仅参考数值与曲线，不复制任何 Dart 代码）
 * 以及 Aiqyll 的界面交互节奏（GPL-3.0）。统一为 90 / 160 / 240 / 280ms 四档。
 */
object MiaoMotion {
    const val PRESS_MS = 90
    const val QUICK_MS = 160
    const val SETTLE_MS = 240
    const val PAGE_MS = 280
    /** 输入框开合 / 思考块折叠（参考 dsh-Go AppMotion.collapse = 280ms）。 */
    const val COLLAPSE_MS = 280
    const val STAGGER_MS = 40L

    /** 标准缓动：对应 dsh-Go 的 cubic-bezier(.65, 0, .35, 1)，用于开合/尺寸变化。 */
    val Standard: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    /** 折叠/开合缓动：easeInOutCubic（dsh-Go AppMotion.collapseCurve 同口径）。 */
    val Collapse: Easing = CubicBezierEasing(0.645f, 0.045f, 0.355f, 1f)

    /** 强调缓动：Aiqyll 风格快速进场后缓停，用于页面进入与强调元素。 */
    val Emphasized: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** 线性缓动（极短按压/颜色过渡）。 */
    val Linear: Easing = LinearEasing

    const val PRESS_SCALE = 0.94f
    const val TAB_SCALE = 0.9f

    fun <T> settleSpec(): androidx.compose.animation.core.TweenSpec<T> =
        tween(SETTLE_MS, easing = Emphasized)
}
