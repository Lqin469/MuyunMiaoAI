package com.muyun.miao.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * v0.6.4：全局统一的弹窗（替换 app 内全部 Material3 AlertDialog 调用，接口保持兼容）。
 *
 * - 非玻璃液态模式：原样委托 Material3 AlertDialog（视觉零变化）；
 * - 玻璃液态模式：自定义 Dialog + 无色透明液态玻璃底板（AGSL 中性白/深灰底板 + 折射/菲涅尔，不含任何主题色），
 *   复用 `glassSurface`（centerAlpha 0.76 保留可读底雾，同时边缘仍透出折射），
 *   使全部弹窗与主页/按钮保持一致的液态玻璃视觉。
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = Color.Unspecified,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    val palette = MiaoColors.current
    if (!palette.glassLiquid) {
        MaterialAlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            tonalElevation = tonalElevation,
            properties = properties,
        )
        return
    }
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Column(
            modifier = modifier
                .widthIn(min = 280.dp, max = 560.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = palette.shadowTint(0.30f),
                    spotColor = palette.shadowTint(0.22f),
                )
                .clip(shape)
                .glassSurface(
                    shape = shape,
                    palette = palette,
                    // v0.6.5：无色透明玻璃弹窗 —— 中性白（深色模式中性深灰）底板，中心保留可读薄雾
                    fill = if (palette.isDark) Color(0xFF1C1C1F) else Color.White,
                    borderColor = palette.hairline,
                    centerAlpha = 0.76f,
                )
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 16.dp),
        ) {
            if (icon != null) {
                Box(modifier = Modifier.padding(bottom = 16.dp)) { icon() }
            }
            if (title != null) {
                Box(modifier = Modifier.padding(bottom = if (text != null) 16.dp else 4.dp)) {
                    ProvideTextStyle(LocalTextStyle.current) { title() }
                }
            }
            if (text != null) {
                Box(modifier = Modifier.padding(bottom = 20.dp)) { text() }
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissButton != null) dismissButton()
                    confirmButton()
                }
            }
        }
    }
}
