package com.muyun.miao.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.Radius
import com.muyun.miao.core.ui.Spacing
import com.muyun.miao.core.util.FileLogger

/**
 * 悬浮窗 / 防烧屏设置分区共用的组件适配：
 * 与 Aiqyll 的 SettingsGroupComponents / AppSwitch / SingleChoiceDialog 同名同参，
 * 视觉替换为沐云杪AI 的玻璃卡片与自绘开关。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/presentation/component/SettingsGroupComponents.kt、core/ui/AppSwitch.kt、core/ui/SingleChoiceDialog.kt
 * Modified: 按沐云杪AI 主题与组件重写样式，仅保留 Aiqyll 调用面。
 */

/** 全局开关适配：内部使用沐云杪AI 自绘 [MiaoSwitch]（视觉与其它设置页一致）。 */
@Composable
internal fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(modifier = modifier.alpha(if (enabled) 1f else 0.4f)) {
        if (onCheckedChange != null) {
            MiaoSwitch(checked = checked, onCheckedChange = { if (enabled) onCheckedChange(it) })
        } else {
            MiaoSwitch(checked = checked, onCheckedChange = {})
        }
    }
}

/** 单选弹窗的一个选项。 */
data class SingleChoiceOption<T>(
    val value: T,
    val label: String
)

/** 统一单选弹窗：点击选项立即回调并关闭，取消只关闭不修改。 */
@Composable
fun <T> SingleChoiceDialog(
    title: String,
    options: List<SingleChoiceOption<T>>,
    selectedValue: T? = null,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    cancelLabel: String? = null
) {
    val palette = MiaoColors.current
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    val resolvedCancelLabel = cancelLabel ?: "取消"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = palette.surface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(vertical = Spacing.lg)) {
                    Text(
                        text = title,
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.text,
                        modifier = Modifier.padding(horizontal = Spacing.xl)
                    )
                    if (description != null) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = description,
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = palette.textFaint,
                            modifier = Modifier.padding(horizontal = Spacing.xl)
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxListHeight)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.sm)
                    ) {
                        options.forEach { option ->
                            val selected = option.value == selectedValue
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(Radius.md))
                                    .background(
                                        if (selected) palette.primary.copy(alpha = 0.08f)
                                        else Color.Transparent
                                    )
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = {
                                            onSelect(option.value)
                                            onDismiss()
                                        }
                                    )
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Text(
                                    text = option.label,
                                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                                    color = palette.text,
                                    modifier = Modifier.padding(start = Spacing.sm)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(
                                horizontal = Spacing.lg,
                                vertical = Spacing.sm
                            )
                        ) {
                            Text(text = resolvedCancelLabel, color = palette.textSub)
                        }
                    }
                }
            }
        }
    }
}

/** 分组小标题：卡片上方灰色小字，左对齐。 */
@Composable
internal fun SettingsGroupHeader(text: String) {
    SettingsGroupLabel(text)
}

/** 玻璃分组卡片容器：内部按行排布，行间用 [SettingsDivider] 分隔。 */
@Composable
internal fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        Column(content = content)
    }
}

/**
 * 分组内单行：左侧线条图标 + 标题，右侧可选尾随组件（右箭头/开关/值）。
 *
 * @param icon 左侧图标，null 则标题与无图标行对齐。
 * @param trailing 右侧尾随内容（如 [AppSwitch]、chevron）。
 * @param onClick null 表示无点击行为（如开关行）；非 null 时行尾自动显示右箭头。
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = MiaoColors.current
    val baseModifier = modifier
        .fillMaxWidth()
        .let {
            if (onClick != null && enabled) it.clickable(onClick = onClick) else it
        }
        .padding(horizontal = Spacing.lg, vertical = 11.dp)
    Row(
        modifier = baseModifier.alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.text,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(Spacing.md))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.text
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = palette.textSub
                )
            }
        }
        trailing?.invoke(this)
        if (showChevron && onClick != null && enabled) {
            Spacer(Modifier.width(Spacing.xs))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 分组内行间分隔线（避让 SettingsPhoneControlScreen 同名私有函数，改名 OverlaySettingsDivider）：左右两端均缩进对齐行内容。 */
@Composable
internal fun OverlaySettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .height(1.dp)
            .background(MiaoColors.current.hairline)
    )
}

/** 跳转应用详情页（Aiqyll OemAutoStartGuide.openAppDetails 的等价实现）。 */
internal fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    )
    runCatching { context.startActivity(intent) }
        .onFailure { FileLogger.e("SettingsOverlay", "跳转应用详情页失败", it) }
}

/**
 * 应用回到前台回调（替代 Aiqyll 依赖的 lifecycle-runtime-compose `LifecycleResumeEffect`，
 * 避免新增离线环境未验证的依赖）。监听当前 Activity 的 onActivityResumed。
 */
@Composable
internal fun OnAppResume(onResume: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val current by rememberUpdatedState(onResume)
    DisposableEffect(activity) {
        val app = activity?.application ?: return@DisposableEffect onDispose {}
        val callback = object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {
                if (a === activity) current()
            }
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        app.registerActivityLifecycleCallbacks(callback)
        onDispose { app.unregisterActivityLifecycleCallbacks(callback) }
    }
}
