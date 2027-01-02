package com.muyun.miao.core.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** v0.6.4 液态 Tabs 固定参数（对齐参考页：uZoom=1.38 / spring 0.42）。 */
object LiquidTabsTokens {
    const val LENS_ZOOM = 1.38f
    const val SPRING_DAMPING = 0.42f
    const val SPRING_STIFFNESS = 420f
}

/**
 * v0.6.4：液态 Tabs（对齐参考页 `web/liquid-glass` 的凸透镜选中块）。
 *
 * - 选中块是一个独立的 AGSL 凸透镜折射透镜（`lensZoom` 固定 1.38）：采样被放大的环境光场 + 桶形畸变 + 棱镜色散 + 菲涅尔；
 * - 切换时用 spring(0.42) 弹性回弹（stiffness 420 / dampingRatio 0.42）；
 * - 标签文字全部在顶层 DOM（Compose Text），不参与折射；
 * - 常规 / AI 等分段切换统一复用本组件，保持视觉一致；非液态模式由调用方保留旧样式。
 */
@Composable
fun LiquidSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tabWidth: Dp = 58.dp,
    contentHeight: Dp = 34.dp,
    containerHeight: Dp = 42.dp,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    // spring 0.42：欠阻尼弹性回弹（选中块凸透镜滑到目标位置后过冲回落）
    val indicatorX by animateDpAsState(
        targetValue = tabWidth * safeIndex,
        animationSpec = spring(
            dampingRatio = LiquidTabsTokens.SPRING_DAMPING,
            stiffness = LiquidTabsTokens.SPRING_STIFFNESS,
        ),
        label = "liquidTabLensX",
    )
    Box(
        modifier = modifier
            .height(containerHeight)
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.16f),
                spotColor = palette.primary.copy(alpha = 0.10f),
            )
            .clip(shape)
            .glassSurface(
                shape = shape,
                palette = palette,
                fill = palette.glassSoft,
                borderColor = palette.hairline,
            )
            .padding(4.dp),
    ) {
        // 选中块：独立凸透镜折射透镜（uZoom = 1.38），位于文字层之下
        Box(
            modifier = Modifier
                .offset(x = indicatorX)
                .size(width = tabWidth, height = contentHeight)
                .glassSurface(
                    shape = shape,
                    palette = palette,
                    fill = palette.glass,
                    borderColor = palette.hairline,
                    lensZoom = LiquidTabsTokens.LENS_ZOOM,
                ),
        )
        // 顶层 DOM 文字：不参与折射，保持锐利
        Row(
            modifier = Modifier.height(contentHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, label ->
                val selected = index == safeIndex
                Box(
                    modifier = Modifier
                        .size(width = tabWidth, height = contentHeight)
                        .pressable(onClick = { onSelect(index) }, shape = shape, scaleDown = 0.94f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) palette.text else palette.textSub,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 非液态模式的分段切换（保持旧版视觉：选中块为主色渐变胶囊）。
 */
@Composable
fun SolidSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tabWidth: Dp = 58.dp,
    contentHeight: Dp = 34.dp,
    containerHeight: Dp = 42.dp,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val safeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    Row(
        modifier = modifier
            .height(containerHeight)
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.16f),
                spotColor = palette.primary.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(palette.glass)
            .border(1.dp, palette.hairline, shape)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            val selected = index == safeIndex
            Box(
                modifier = Modifier
                    .height(contentHeight)
                    .pressable(onClick = { onSelect(index) }, shape = shape, scaleDown = 0.94f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(
                                    elevation = 5.dp,
                                    shape = shape,
                                    clip = false,
                                    ambientColor = palette.primary.copy(alpha = 0.35f),
                                    spotColor = palette.primary.copy(alpha = 0.25f),
                                )
                                .background(palette.primaryBrush(), shape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else palette.textSub,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
