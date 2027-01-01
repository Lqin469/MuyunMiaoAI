package com.muyun.miao.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.KeepAliveHelper
import com.muyun.miao.core.device.MiaoNotificationCenter
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * v0.1.92：后台运行与保活设置（从独立「后台运行与保活」页迁入「设备控制与权限」）。
 * 保留保活增强状态卡与后台运行模式切换（关闭 / 标准 / 完全允许后台操作）。
 */
@Composable
fun BackgroundKeepAliveSection(
    state: MiaoUiState,
    vm: MiaoViewModel,
) {
    val palette = MiaoColors.current
    val features = state.features
    Column(modifier = Modifier.fillMaxWidth()) {
    // v0.1.42 保活增强：电池优化白名单 / 通知权限 / 前台服务与唤醒锁实时状态
    val context = LocalContext.current
    var batteryIgnored by remember { mutableStateOf(KeepAliveHelper.isIgnoringBatteryOptimizations(context)) }
    var notifyOk by remember { mutableStateOf(MiaoNotificationCenter.canPostNotifications(context)) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1200L)
            val ignored = KeepAliveHelper.isIgnoringBatteryOptimizations(context)
            val canNotify = MiaoNotificationCenter.canPostNotifications(context)
            if (ignored != batteryIgnored) batteryIgnored = ignored
            if (canNotify != notifyOk) notifyOk = canNotify
        }
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("保活增强", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "常驻前台服务 + CPU/网络唤醒锁 + 划掉任务后自动拉起 + 看门狗；完全允许后台操作时看门狗缩短到 3 分钟、使用低延迟网络锁并在开机后自动恢复。建议同时加入电池优化白名单并允许自启动（部分机型需在系统管家中手动放行）。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(10.dp))
            KeepAliveStatusRow(
                "后台运行模式",
                when {
                    !features.backgroundRun -> "已关闭"
                    features.backgroundFull -> "完全允许后台操作（3 分钟看门狗 / 开机自启）"
                    else -> "标准（15 分钟看门狗）"
                },
                features.backgroundRun,
            )
            KeepAliveStatusRow("前台保活服务", if (features.backgroundRun) "已开启" else "未开启", features.backgroundRun)
            KeepAliveStatusRow("电池优化白名单", if (batteryIgnored) "已放行（不受省电限制）" else "未加入（可能被系统限制后台）", batteryIgnored)
            KeepAliveStatusRow("通知权限", if (notifyOk) "已允许" else "未允许（保活通知不可见）", notifyOk)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!batteryIgnored) {
                    PillChip(
                        text = "加入电池优化白名单",
                        selected = true,
                        onClick = {
                            KeepAliveHelper.requestIgnoreBatteryOptimization(context)
                            vm.notify("请在系统弹窗中选择「允许」")
                        },
                    )
                }
                PillChip(
                    text = "自启动 / 关联启动",
                    selected = false,
                    onClick = {
                        val ok = KeepAliveHelper.openAutoStartSettings(context)
                        vm.notify(if (ok) "已打开系统自启动设置，请允许本应用自启动与关联启动" else "未找到厂商入口，可在应用信息中开启自启动 / 后台无限制")
                    },
                )
                PillChip(
                    text = "系统应用设置",
                    selected = false,
                    onClick = {
                        KeepAliveHelper.openAppSettings(context)
                        vm.notify("可在系统设置中开启自启动 / 后台无限制")
                    },
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))

    // 后台开关（v0.1.53：关闭 / 标准 / 完全允许后台操作）
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text("后台运行", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(
                when {
                    !features.backgroundRun -> "关闭：退出前台后不保持在线"
                    features.backgroundFull -> "完全允许后台操作：常驻唤醒锁 + 低延迟网络锁 + 3 分钟看门狗 + 开机自恢复；耗电会增加，建议加入电池优化白名单"
                    else -> "标准：前台保活服务 + 常驻通知 + 15 分钟看门狗，保持对话与任务在线（需通知权限）"
                },
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(
                    text = "关闭",
                    selected = !features.backgroundRun,
                    onClick = {
                        if (features.backgroundRun) {
                            vm.updateFeatures { it.copy(backgroundRun = false, backgroundFull = false) }
                            vm.notify("后台运行已关闭")
                        }
                    },
                )
                PillChip(
                    text = "标准",
                    selected = features.backgroundRun && !features.backgroundFull,
                    onClick = {
                        vm.updateFeatures { it.copy(backgroundRun = true, backgroundFull = false) }
                        vm.notify("后台运行已开启（标准）")
                    },
                )
                PillChip(
                    text = "完全允许后台操作",
                    selected = features.backgroundRun && features.backgroundFull,
                    onClick = {
                        vm.updateFeatures { it.copy(backgroundRun = true, backgroundFull = true) }
                        if (!KeepAliveHelper.isIgnoringBatteryOptimizations(context)) {
                            KeepAliveHelper.requestIgnoreBatteryOptimization(context)
                            vm.notify("已开启完全允许后台操作，请在弹窗中选择「允许」加入电池优化白名单")
                        } else {
                            vm.notify("已开启完全允许后台操作")
                        }
                    },
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun KeepAliveStatusRow(label: String, value: String, ok: Boolean) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (ok) Color(0xFF16A36A) else palette.danger),
        )
        Spacer(Modifier.width(7.dp))
        Text(label, color = palette.textSub, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(
            value,
            color = if (ok) Color(0xFF16A36A) else palette.danger,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).weight(1.2f, fill = false),
        )
    }
}
