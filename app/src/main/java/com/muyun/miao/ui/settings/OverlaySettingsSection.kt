package com.muyun.miao.ui.settings

import com.muyun.miao.core.ui.OnAppResume

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.muyun.miao.R
import com.muyun.miao.core.device.overlay.OverlaySettingsRepository
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.Spacing
import java.io.File
import kotlin.math.roundToInt

/**
 * 「悬浮窗助手」设置分区：总开关 / 显示内容 / 形象 / 行为 四组。
 *
 * 两条与其它分区不同的规矩：
 * - 总开关不能直接写库：没有悬浮窗权限时开了也没用，必须先跳系统授权页；回来再自动补上。
 * - 六个显示项开关只是"显示什么"，不影响采集（采集在 OverlayFeed，成本可忽略），
 *   所以不需要重启服务，改完下一帧就生效。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/presentation/OverlaySettingsSection.kt
 * Modified: 图标换成沐云杪AI 可用图标；collectAsStateWithLifecycle → collectAsState；LifecycleResumeEffect → OnAppResume；
 *           外层滚动与边距交给 SettingsOverlayScreen；其余分组、文案与交互照搬。
 */
@Composable
internal fun OverlaySettingsSection(viewModel: OverlaySettingsViewModel) {
    val context = LocalContext.current
    val enabled by viewModel.enabled.collectAsState()
    val display by viewModel.display.collectAsState()
    val avatarError by viewModel.avatarError.collectAsState()

    // 去系统设置授权后回来才置位：不能点一下就认为开了
    var pendingEnable by remember { mutableStateOf(false) }
    var showPermissionHint by remember { mutableStateOf(false) }
    var showIdlePicker by remember { mutableStateOf(false) }

    val pickAvatar = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importAvatar(it) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 通知被拒也继续启用：前台服务通知由系统展示，缺权限只影响可见性 */ }

    OnAppResume {
        if (pendingEnable) {
            if (viewModel.canDrawOverlays()) {
                pendingEnable = false
                showPermissionHint = false
                viewModel.setEnabled(true)
            } else {
                showPermissionHint = true
            }
        }
    }

    fun requestToggle(next: Boolean) {
        if (!next) {
            pendingEnable = false
            showPermissionHint = false
            viewModel.setEnabled(false)
            return
        }
        if (!viewModel.canDrawOverlays()) {
            pendingEnable = true
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }.onFailure { openAppDetails(context) }
            return
        }
        // Android 13+ 前台服务通知需要通知权限；缺了不阻止启用，但先问一次
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.setEnabled(true)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        // ── 组一：总开关 ──
        SettingsGroupHeader(text = stringResource(R.string.overlay_group_general))
        SettingsGroup {
            SettingsRow(
                icon = MiaoIcons.CircleOutline,
                title = stringResource(R.string.overlay_toggle_title),
                subtitle = stringResource(
                    when {
                        enabled -> R.string.overlay_toggle_subtitle_on
                        showPermissionHint -> R.string.overlay_permission_hint
                        else -> R.string.overlay_toggle_subtitle_off
                    }
                ),
                showChevron = false,
                trailing = {
                    AppSwitch(checked = enabled, onCheckedChange = { requestToggle(it) })
                }
            )
        }

        // ── 组二：显示内容 ──
        SettingsGroupHeader(text = stringResource(R.string.overlay_group_content))
        SettingsGroup {
            OverlayToggleRow(
                icon = Icons.Rounded.Refresh,
                titleRes = R.string.overlay_show_progress,
                subtitleRes = R.string.overlay_show_progress_desc,
                checked = display.showProgress,
                onChange = { viewModel.setToggle(OverlayToggle.PROGRESS, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = Icons.Rounded.Star,
                titleRes = R.string.overlay_show_thinking,
                subtitleRes = R.string.overlay_show_thinking_desc,
                checked = display.showThinking,
                onChange = { viewModel.setToggle(OverlayToggle.THINKING, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = MiaoIcons.Layers,
                titleRes = R.string.overlay_show_reply,
                subtitleRes = R.string.overlay_show_reply_desc,
                checked = display.showReply,
                onChange = { viewModel.setToggle(OverlayToggle.REPLY, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = Icons.Rounded.Star,
                titleRes = R.string.overlay_show_balance,
                subtitleRes = R.string.overlay_show_balance_desc,
                checked = display.showBalance,
                onChange = { viewModel.setToggle(OverlayToggle.BALANCE, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = Icons.Rounded.Build,
                titleRes = R.string.overlay_show_model,
                subtitleRes = R.string.overlay_show_model_desc,
                checked = display.showModel,
                onChange = { viewModel.setToggle(OverlayToggle.MODEL, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = Icons.Rounded.Star,
                titleRes = R.string.overlay_show_tokens,
                subtitleRes = R.string.overlay_show_tokens_desc,
                checked = display.showTokens,
                onChange = { viewModel.setToggle(OverlayToggle.TOKENS, it) }
            )
            OverlaySettingsDivider()
            OverlayToggleRow(
                icon = Icons.Rounded.DateRange,
                titleRes = R.string.overlay_show_elapsed,
                subtitleRes = R.string.overlay_show_elapsed_desc,
                checked = display.showElapsed,
                onChange = { viewModel.setToggle(OverlayToggle.ELAPSED, it) }
            )
        }

        // ── 组三：形象 ──
        SettingsGroupHeader(text = stringResource(R.string.overlay_group_avatar))
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.Person,
                title = stringResource(R.string.overlay_avatar_current),
                subtitle = display.avatarPath
                    ?.let { File(it).name }
                    ?: stringResource(R.string.overlay_avatar_default),
                showChevron = false,
                trailing = {
                    TextButton(onClick = {
                        pickAvatar.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) {
                        Text(stringResource(R.string.overlay_avatar_pick))
                    }
                }
            )
            OverlaySettingsDivider()
            SettingsRow(
                icon = MiaoIcons.Image,
                title = stringResource(R.string.overlay_avatar_reset),
                enabled = display.avatarPath != null,
                onClick = { viewModel.resetAvatar() },
                showChevron = false
            )
        }
        if (avatarError) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.md, top = Spacing.xs, end = Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.overlay_avatar_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { viewModel.clearAvatarError() }) {
                    Text("关闭")
                }
            }
        }

        // ── 组四：行为 ──
        SettingsGroupHeader(text = stringResource(R.string.overlay_group_behavior))
        SettingsGroup {
            SettingsRow(
                icon = Icons.Rounded.DateRange,
                title = stringResource(R.string.overlay_idle_title),
                subtitle = idleLabel(display.idleHideSeconds),
                onClick = { showIdlePicker = true }
            )
            OverlaySettingsDivider()
            Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                // 拖动过程只改本地预览：每帧写一次 DataStore 会让主线程卡顿，
                // 用户以为"滑块拖不动/没反应"，正是问题 3 体感的一部分。
                var previewScale by remember(display.bubbleScale) {
                    mutableFloatStateOf(display.bubbleScale)
                }
                Text(
                    text = stringResource(
                        R.string.overlay_scale_title,
                        (previewScale * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = previewScale,
                    onValueChange = { previewScale = it },
                    onValueChangeFinished = { viewModel.setBubbleScale(previewScale) },
                    valueRange = OverlaySettingsRepository.SCALE_MIN..OverlaySettingsRepository.SCALE_MAX,
                    // 0.8~1.3 每 0.1 一档 → 中间 4 个停靠点
                    steps = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.overlay_scale_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OverlaySettingsDivider()
            Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                var previewBall by remember(display.ballScale) {
                    mutableFloatStateOf(display.ballScale)
                }
                Text(
                    text = stringResource(
                        R.string.overlay_ball_scale_title,
                        (previewBall * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = previewBall,
                    onValueChange = { previewBall = it },
                    onValueChangeFinished = { viewModel.setBallScale(previewBall) },
                    valueRange = OverlaySettingsRepository.BALL_SCALE_MIN..
                        OverlaySettingsRepository.BALL_SCALE_MAX,
                    // 0.6 ~ 1.4，每 0.1 一档 → 中间 7 个停靠点
                    steps = 7,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.overlay_ball_scale_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OverlaySettingsDivider()
            Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                var previewAlpha by remember(display.bubbleAlpha) {
                    mutableFloatStateOf(display.bubbleAlpha)
                }
                Text(
                    text = stringResource(
                        R.string.overlay_alpha_title,
                        (previewAlpha * 100).roundToInt()
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = previewAlpha,
                    onValueChange = { previewAlpha = it },
                    onValueChangeFinished = { viewModel.setBubbleAlpha(previewAlpha) },
                    valueRange = OverlaySettingsRepository.BUBBLE_ALPHA_MIN..
                        OverlaySettingsRepository.BUBBLE_ALPHA_MAX,
                    // 0.4 ~ 1.0，每 0.1 一档 → 中间 5 个停靠点
                    steps = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.overlay_alpha_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showIdlePicker) {
        SingleChoiceDialog(
            title = stringResource(R.string.overlay_idle_title),
            options = OverlaySettingsRepository.IDLE_HIDE_OPTIONS.map { seconds ->
                SingleChoiceOption(seconds, idleLabel(seconds))
            },
            selectedValue = display.idleHideSeconds,
            onSelect = {
                viewModel.setIdleHideSeconds(it)
                showIdlePicker = false
            },
            onDismiss = { showIdlePicker = false },
            description = stringResource(R.string.overlay_idle_desc)
        )
    }
}

@Composable
private fun OverlayToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    titleRes: Int,
    subtitleRes: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    SettingsRow(
        icon = icon,
        title = stringResource(titleRes),
        subtitle = stringResource(subtitleRes),
        showChevron = false,
        trailing = {
            AppSwitch(checked = checked, onCheckedChange = onChange)
        }
    )
}

/** 收起时机的人话文案；0 表示"不收起"。 */
@Composable
private fun idleLabel(seconds: Int): String =
    if (seconds <= 0) stringResource(R.string.overlay_idle_never)
    else stringResource(R.string.overlay_idle_seconds, seconds)
