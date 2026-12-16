package com.muyun.miao.ui.settings

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.muyun.miao.R
import com.muyun.miao.core.device.antburnin.AntiBurnInService
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.Spacing
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/** 预览区底色：深蓝。 */
private val PREVIEW_BACKGROUND = Color(0xFF0D1F3C)

/** 预览线颜色轮换表，首帧为亮青色（与设计图一致）。 */
private val PREVIEW_COLORS = listOf(
    Color(0xFF00FFFF),
    Color(0xFFFF0000),
    Color(0xFF00FF00),
    Color(0xFF0000FF),
    Color(0xFFFFFF00),
    Color(0xFFFF00FF)
)

/**
 * 「防烧屏」设置块：模式选择行 + 展开的配置区（扫描线预览 / 线条高度 / 间隔时间 / 刷新速度 /
 * 恢复默认配置）。模式为关闭时仅显示模式行。
 *
 * 模式切换立即生效：非关闭模式启动 [AntiBurnInService]（无悬浮窗权限时提示并跳转系统设置），
 * 关闭即停止服务。参数改动实时写入 DataStore，服务运行中即时生效。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/presentation/component/AntiBurnInSection.kt
 * Modified: 图标/按钮/颜色适配沐云杪AI 主题与组件，模式行包进 SettingsGroup，外层滚动与标题交给 SettingsAntiBurnScreen；逻辑与文案照搬。
 */
@Composable
internal fun AntiBurnInSection(
    mode: Int,
    onSelectMode: (Int) -> Unit,
    lineHeight: Int,
    onLineHeightChange: (Int) -> Unit,
    interval: Int,
    onIntervalChange: (Int) -> Unit,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onRestoreDefaults: () -> Unit
) {
    val context = LocalContext.current
    var showModeDialog by remember { mutableStateOf(false) }
    val modeLabel = stringResource(
        when (mode) {
            AntiBurnInSettingsRepository.MODE_ALWAYS -> R.string.settings_anti_burn_mode_always
            AntiBurnInSettingsRepository.MODE_TASK -> R.string.settings_anti_burn_mode_task
            AntiBurnInSettingsRepository.MODE_TASK_BLACK -> R.string.settings_anti_burn_mode_black
            else -> R.string.settings_anti_burn_mode_off
        }
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.Refresh,
                title = stringResource(R.string.settings_anti_burn_title),
                subtitle = modeLabel,
                onClick = { showModeDialog = true },
                trailing = {
                    Text(
                        text = stringResource(R.string.settings_anti_burn_mode_change),
                        style = MaterialTheme.typography.bodySmall,
                        color = MiaoColors.current.primary
                    )
                }
            )
        }

        if (showModeDialog) {
            SingleChoiceDialog(
                title = stringResource(R.string.settings_anti_burn_title),
                description = stringResource(R.string.settings_option_apply_immediately),
                options = listOf(
                    SingleChoiceOption(
                        AntiBurnInSettingsRepository.MODE_OFF,
                        stringResource(R.string.settings_anti_burn_mode_off)
                    ),
                    SingleChoiceOption(
                        AntiBurnInSettingsRepository.MODE_ALWAYS,
                        stringResource(R.string.settings_anti_burn_mode_always)
                    ),
                    SingleChoiceOption(
                        AntiBurnInSettingsRepository.MODE_TASK,
                        stringResource(R.string.settings_anti_burn_mode_task)
                    ),
                    SingleChoiceOption(
                        AntiBurnInSettingsRepository.MODE_TASK_BLACK,
                        stringResource(R.string.settings_anti_burn_mode_black)
                    )
                ),
                selectedValue = mode,
                onSelect = { value ->
                    // 先持久化模式：即使悬浮窗权限缺失，返回授权后也能由
                    // MainActivity 的 modeFlow 监听自动拉起服务，不必再切一次。
                    onSelectMode(value)
                    if (value == AntiBurnInSettingsRepository.MODE_OFF) {
                        context.stopService(
                            Intent(context, AntiBurnInService::class.java)
                        )
                    } else if (Settings.canDrawOverlays(context)) {
                        ContextCompat.startForegroundService(
                            context,
                            Intent(context, AntiBurnInService::class.java)
                        )
                    } else {
                        Toast.makeText(
                            context,
                            R.string.settings_anti_burn_overlay_required,
                            Toast.LENGTH_SHORT
                        ).show()
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                },
                onDismiss = { showModeDialog = false }
            )
        }

        if (mode != AntiBurnInSettingsRepository.MODE_OFF) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.md, bottom = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                if (mode != AntiBurnInSettingsRepository.MODE_TASK_BLACK) {
                    AntiBurnInPreview(lineHeight = lineHeight, speed = speed)
                }
                AntiBurnInSlider(
                    label = stringResource(R.string.settings_anti_burn_line_height, lineHeight),
                    value = lineHeight.toFloat(),
                    valueRange = 1f..100f,
                    onValueChange = { onLineHeightChange(it.roundToInt()) }
                )
                AntiBurnInSlider(
                    label = stringResource(R.string.settings_anti_burn_interval, interval),
                    value = interval.toFloat(),
                    valueRange = 1f..300f,
                    onValueChange = { onIntervalChange(it.roundToInt()) }
                )
                AntiBurnInSlider(
                    label = stringResource(
                        R.string.settings_anti_burn_speed,
                        String.format(Locale.US, "%.1f", speed)
                    ),
                    value = speed,
                    valueRange = 0.1f..10f,
                    onValueChange = { onSpeedChange((it * 10f).roundToInt() / 10f) }
                )
                PrimaryButton(
                    text = stringResource(R.string.settings_anti_burn_restore_defaults),
                    onClick = {
                        onRestoreDefaults()
                        Toast.makeText(
                            context,
                            R.string.settings_anti_burn_defaults_restored,
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 扫描线预览：深蓝底上一条横线按「刷新速度」周期从顶部扫到底部，每轮换一次颜色。
 * 线的高度取自「线条高度」参数（100px 上限在此缩放到 40dp 内，避免预览中过粗）。
 */
@Composable
private fun AntiBurnInPreview(lineHeight: Int, speed: Float) {
    var progress by remember { mutableFloatStateOf(0f) }
    var colorIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(speed) {
        val frames = ((speed * 1000f) / 16f).roundToInt().coerceAtLeast(1)
        progress = 0f
        while (true) {
            for (frame in 1..frames) {
                progress = frame.toFloat() / frames
                delay(16L)
            }
            colorIndex = (colorIndex + 1) % PREVIEW_COLORS.size
        }
    }

    val lineHeightDp = with(LocalDensity.current) { lineHeight.toDp() }.coerceIn(1.dp, 40.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PREVIEW_BACKGROUND)
    ) {
        Box(
            modifier = Modifier
                .offset(y = (maxHeight - lineHeightDp) * progress)
                .fillMaxWidth()
                .height(lineHeightDp)
                .background(PREVIEW_COLORS[colorIndex])
        )
    }
}

@Composable
private fun AntiBurnInSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        // Slider 的 M3 拇指触控高度会向上伸出轨道，留出间距避免压住 label。
        Spacer(Modifier.height(Spacing.xs))
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
