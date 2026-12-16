package com.muyun.miao.core.ui

import androidx.compose.ui.unit.dp

/**
 * 间距 / 圆角 / 悬浮层动效常量（数值照搬 Aiqyll，保持悬浮窗与设置分区体验一致）。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 core/theme/AIEditorTheme.kt（Spacing / Radius）、core/ui/PageMotion.kt（OVERLAY_ENTER_MS / OVERLAY_EXIT_MS）
 * Modified: 仅摘取悬浮窗与防烧屏设置用到的常量并入沐云杪AI。
 */
object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object Radius {
    val xs = 4.dp
    val sm = 8.dp
    val md = 10.dp
    val mdLarge = 12.dp
    val lg = 14.dp
    val xl = 16.dp
    val pill = 999.dp
}

/** 悬浮窗入场动画时长（ms），与 Aiqyll PageMotion 一致。 */
const val OVERLAY_ENTER_MS = 200

/** 悬浮窗退场动画时长（ms）。 */
const val OVERLAY_EXIT_MS = 160
