package com.muyun.miao.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import com.muyun.miao.core.device.MiaoNotificationCenter
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch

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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        systemAllowed = MiaoNotificationCenter.canPostNotifications(context)
        vm.updateFeatures { it.copy(notifyEnabled = granted) }
        if (!granted) vm.notify("未获得通知权限，可到系统设置中开启")
    }

    SettingsPage(
        title = "通知",
        subtitle = "完成回复或需要你确认时提醒",
        onBack = onBack,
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
                    Text("系统通知与顶部横幅", color = palette.textFaint, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(
                    checked = features.notifyEnabled,
                    onCheckedChange = { on ->
                        if (on) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !systemAllowed) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                vm.updateFeatures { it.copy(notifyEnabled = true) }
                                vm.notify("已开启通知")
                            }
                        } else {
                            vm.updateFeatures { it.copy(notifyEnabled = false) }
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
            text = "接收远程主机提醒，需保持 App 运行且在线（设置 → 全部功能 → 后台运行）",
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
                        vm.notify(if (on) "已开启实时活动（执行时在系统灵动岛 / 状态栏显示进度）" else "已关闭实时活动进度显示")
                    },
                )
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
