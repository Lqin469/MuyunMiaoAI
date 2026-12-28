package com.muyun.miao.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.link.DeviceLinkMode
import com.muyun.miao.core.device.link.FolderGrant
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.ScreenTitle

/**
 * v0.3.00（11 设备直连）：总开关默认全关 + 文件夹授权单 + 后台读屏/全自动开关。
 * 写/改/删除仍由 DevicePathGate 与 ExecutionGate 逐次硬闸门确认。
 */
@Composable
fun SettingsDeviceLinkScreen(vm: MiaoViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val palette = MiaoColors.current
    val f = state.features
    var path by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(DeviceLinkMode.READ_ONLY) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "设备连接与本地文件",
            subtitle = "AI 读写手机文件受总开关 + 文件夹授权单 + 解析后路径闸门共同约束；危险内容不可直接执行",
            onBack = onBack,
        )
        Spacer(Modifier.height(14.dp))

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToggleRow("本地文件访问总开关", "默认关闭。关闭时 AI 只能访问当前项目工作区；工作区外路径返回 DEVICE_LINK_DISABLED。", f.localFileAccess) { vm.setLocalFileAccess(it) }
                ToggleRow("device_shell（Root/Shizuku）", "默认关闭。开启后每次调用仍逐次确认且不可记忆。", f.deviceShellEnabled) { vm.setDeviceShellEnabled(it) }
                ToggleRow("后台读取当前屏幕", "默认关闭。仅 L1 无特权后台通道；锁屏/支付/密码/安装页自动暂停。", f.backgroundScreenRead) { vm.setBackgroundScreenRead(it) }
                ToggleRow("全自动持续执行", "开启后开发任务在段预算到顶时自动存档续接，直到验收通过；硬闸门弹窗仍需你确认。", f.autoRunEnabled) { vm.setAutoRunEnabled(it) }
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("文件夹授权单", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "最小权限路径：只允许访问授权目录。写/改/重命名逐次确认（非模块可记忆到文件夹前缀）；删除一律确认且不可记忆；/Android/data、/Android/obb、/data、/system、/proc、/sys 永久拒绝。",
                    color = palette.textSub, fontSize = 12.sp,
                )
                MiaoInput(value = path, onValueChange = { path = it }, modifier = Modifier.fillMaxWidth(), placeholder = "绝对路径，如 /storage/emulated/0/Documents", singleLine = true, minHeight = 44.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillChip("只读", mode == DeviceLinkMode.READ_ONLY, { mode = DeviceLinkMode.READ_ONLY })
                    PillChip("读写", mode == DeviceLinkMode.READ_WRITE, { mode = DeviceLinkMode.READ_WRITE })
                    PrimaryButton("添加授权", { vm.addDeviceGrant(path, mode); path = "" }, Modifier.weight(1f))
                }
                if (state.deviceGrants.isEmpty()) {
                    Text("暂无授权单。", color = palette.textSub, fontSize = 12.sp)
                } else {
                    state.deviceGrants.forEach { g -> GrantRow(g, onRemove = { vm.removeDeviceGrant(g.id) }) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("虚拟屏与读屏分档", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "L1 后台任务通道（无特权，已可用）：非屏控任务在后台继续，锁屏/敏感页自动暂停并要求人工恢复；后台读屏默认关闭。L2 真虚拟屏需 Android 14+ 且 Shizuku UserService/Root 长期进程，本机按能力探针如实提示，不支持时不静默回退主屏点击。",
                    color = palette.textSub, fontSize = 12.sp,
                )
                Text(
                    "后台执行策略：锁屏/熄屏暂停屏控；前台为支付/密码/安装/权限页暂停；悬浮窗审批仅提供「允许一次/拒绝」。",
                    color = palette.textSub, fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = MiaoColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, color = palette.textSub, fontSize = 12.sp)
        }
        MiaoSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun GrantRow(g: FolderGrant, onRemove: () -> Unit) {
    val palette = MiaoColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(g.canonicalPath, color = palette.text, fontSize = 13.sp)
            Text("${g.mode.name} · ${g.source} · ${g.id}", color = palette.textSub, fontSize = 11.sp)
        }
        PrimaryButton("移除", onRemove, Modifier.weight(0.3f))
    }
}
