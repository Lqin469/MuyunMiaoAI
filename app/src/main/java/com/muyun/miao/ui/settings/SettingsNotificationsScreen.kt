package com.muyun.miao.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.MiaoLiveActivity
import com.muyun.miao.core.device.MiaoNotificationCenter
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/**
 * 通知设置（参考 dsh-Go 通知设置页）：
 * 允许通知（系统通知与顶部横幅）、提醒（一轮完成 / 出错或被停下 / 等你确认 / 向你提问）、实时活动（灵动岛 / 状态栏进度）。
 */
@Composable
fun SettingsNotificationsScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val features = state.features
    var systemAllowed by remember { mutableStateOf(MiaoNotificationCenter.canPostNotifications(context)) }
    // v0.1.45：实时活动可用性（通知权限 / 系统是否支持 / 是否被允许提升为灵动岛）
    var liveStatus by remember { mutableStateOf(MiaoLiveActivity.status(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        val allowedNow = MiaoNotificationCenter.canPostNotifications(context)
        systemAllowed = allowedNow
        liveStatus = MiaoLiveActivity.status(context)
        if (allowedNow) {
            vm.updateFeatures { it.copy(notifyEnabled = true) }
            vm.notify("已允许通知")
        } else {
            vm.updateFeatures { it.copy(notifyEnabled = false) }
            vm.notify("未获得通知权限，可再次打开开关或到系统设置中允许通知")
        }
    }

    fun refreshNotifyStatus() {
        systemAllowed = MiaoNotificationCenter.canPostNotifications(context)
        liveStatus = MiaoLiveActivity.status(context)
    }

    fun requestNotificationPermission() {
        val runtimeNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (runtimeNeeded) {
            // v0.1.58：开启通知必须真实弹出系统「允许通知」授权框
            vm.updateFeatures { it.copy(notifyEnabled = true) }
            runCatching { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                .onFailure {
                    openSystemNotificationSettings(context)
                    vm.notify("无法弹出授权框，请在系统通知设置中允许通知")
                }
        } else if (!MiaoNotificationCenter.canPostNotifications(context)) {
            vm.updateFeatures { it.copy(notifyEnabled = true) }
            openSystemNotificationSettings(context)
            vm.notify("系统通知总开关未开启，请在系统设置中允许通知")
        } else {
            vm.updateFeatures { it.copy(notifyEnabled = true) }
            refreshNotifyStatus()
            vm.notify("已开启通知")
        }
    }

    // 从系统设置页返回时刷新真实权限状态（避免仍显示旧状态）
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemAllowed = MiaoNotificationCenter.canPostNotifications(context)
                liveStatus = MiaoLiveActivity.status(context)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    SettingsPage(
        title = "通知",
        subtitle = "完成回复或需要你确认时提醒",
        onBack = onBack,
        tourAnchor = "settings.notifications",
    ) {
        // 允许通知
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("允许通知", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(if (systemAllowed) "系统通知与顶部横幅" else "未获得系统通知权限：开启开关会弹出系统「允许通知」授权框", color = if (systemAllowed) palette.textFaint else palette.warning, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(
                    checked = features.notifyEnabled && systemAllowed,
                    onCheckedChange = { on ->
                        if (on) {
                            requestNotificationPermission()
                        } else {
                            vm.updateFeatures { it.copy(notifyEnabled = false) }
                            vm.notify("已关闭通知")
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("提醒")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        ) {
            NotifyRow(
                title = "一轮完成",
                desc = "附带回复的开头",
                checked = features.notifyComplete,
                onChange = { on -> vm.updateFeatures { it.copy(notifyComplete = on) } },
            )
            NotifyDivider()
            NotifyRow(
                title = "出错或被停下",
                desc = "请求失败、引擎重启或被停止",
                checked = features.notifyError,
                onChange = { on -> vm.updateFeatures { it.copy(notifyError = on) } },
            )
            NotifyDivider()
            NotifyRow(
                title = "等你确认",
                desc = "运行命令、改文件等需要批准",
                checked = features.notifyConfirm,
                onChange = { on -> vm.updateFeatures { it.copy(notifyConfirm = on) } },
            )
            NotifyDivider()
            NotifyRow(
                title = "向你提问",
                desc = "AI 需要你回答",
                checked = features.notifyAsk,
                onChange = { on -> vm.updateFeatures { it.copy(notifyAsk = on) } },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "接收远程主机提醒，需保持 App 运行且在线（设置 → 更多功能 → 后台运行）",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(18.dp))

        SettingsGroupLabel("实时活动")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("显示实时活动", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "任务运行时在状态栏、锁屏或系统灵动岛上显示实时进度（系统实时活动通知）",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(
                    checked = features.liveActivity,
                    onCheckedChange = { on ->
                        vm.updateFeatures { it.copy(liveActivity = on) }
                        if (on) {
                            val needRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            if (needRuntime) {
                                requestNotificationPermission()
                            } else if (!MiaoNotificationCenter.canPostNotifications(context)) {
                                openSystemNotificationSettings(context)
                                vm.notify("实时活动需要通知权限：请在系统设置中允许通知")
                            } else {
                                refreshNotifyStatus()
                                vm.notify("已开启实时活动（执行时在系统灵动岛 / 状态栏显示进度）")
                            }
                        } else {
                            refreshNotifyStatus()
                            vm.notify("已关闭实时活动进度显示")
                        }
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            // v0.1.45：实时活动状态与引导（不显示时能直接看到卡在哪一层）
            val statusText = when {
                !liveStatus.notificationsEnabled -> "未获得通知权限：实时活动不会显示，请先开启通知权限"
                !liveStatus.liveUpdateSupported -> "当前系统低于 Android 16：仅在通知栏显示常驻进度通知"
                !liveStatus.canPromote -> "系统未允许本应用发布「实时活动」：只显示普通通知栏进度，不会进入灵动岛"
                liveStatus.lastPromotable == false -> "最近一次通知未满足提升结构要求，已回退为普通进度通知"
                else -> "实时活动已就绪：任务运行时会显示在状态栏 / 锁屏 / 系统灵动岛"
            }
            Text(
                text = statusText,
                color = if (liveStatus.notificationsEnabled && (!liveStatus.liveUpdateSupported || liveStatus.canPromote)) {
                    palette.textSub
                } else {
                    palette.warning
                },
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
            if (!liveStatus.notificationsEnabled || (liveStatus.liveUpdateSupported && !liveStatus.canPromote)) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!liveStatus.notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PillChip(
                            text = "开启通知权限",
                            selected = true,
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        )
                    }
                    PillChip(
                        text = "打开系统通知设置",
                        selected = false,
                        onClick = {
                            val ok = MiaoLiveActivity.openPromotionSettings(context)
                            liveStatus = MiaoLiveActivity.status(context)
                            if (!ok) vm.notify("当前系统没有可用的通知设置页")
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "基于 Android 16 Live Updates：小米 HyperOS 3.1+、OPPO/一加 ColorOS 16、荣耀 MagicOS 10 及以上会把进度直接画进系统灵动岛 / 超级岛；其余机型回退为通知栏常驻进度通知。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun NotifyRow(
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        MiaoSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NotifyDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.hairline),
    )
}

/** 打开本应用系统通知设置页（通知总开关被系统关闭或权限被永久拒绝时引导）。 */
private fun openSystemNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
