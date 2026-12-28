package com.muyun.miao.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.module.ModuleInstallRecord
import com.muyun.miao.core.module.ModuleState
import com.muyun.miao.core.module.ModuleTrustLevel
import com.muyun.miao.core.module.SharedStorageMode
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.ScreenTitle
import com.muyun.miao.core.ui.MiaoSwitch
import kotlinx.coroutines.delay

/**
 * v0.3.00：设置 → AI 功能模块（B5 模块管理与开发者模式）。
 * 展示许可/能力/信任等级/校验摘要，支持导入 .miumod.zip、扫描待安装目录、启用/停用、卸载 60 秒撤销窗口与开发者模式开关。
 */
@Composable
fun SettingsModulesScreen(vm: MiaoViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val palette = MiaoColors.current
    val context = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var confirmDev by remember { mutableStateOf(false) }
    var confirmLegacy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshModules() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) vm.moduleInstallBytes(bytes, uri.lastPathSegment ?: "miumod.zip")
            else vm.setModuleMessage("读取文件失败")
        }
    }

    val sdcardMode = state.modules.firstOrNull()?.let { _ -> null }
    var localMode by remember { mutableStateOf<SharedStorageMode?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "AI 功能模块",
            subtitle = "声明式清单 + 容器脚本 · 工具以 mod__<包>__<工具> 进入原生调用；PRoot 不是安全沙箱",
            onBack = onBack,
        )
        Spacer(Modifier.height(14.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("开发者模式", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "默认关闭；关闭时拒绝安装 LOCAL_DEV 本地开发模块。开启即表示你知悉模块脚本以你的权限在 PRoot 容器内运行。",
                            color = palette.textSub, fontSize = 12.sp,
                        )
                    }
                    MiaoSwitch(checked = state.moduleDeveloperMode, onCheckedChange = { if (it) confirmDev = true else vm.setModuleDeveloperMode(false) })
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "导入 .miumod.zip",
                        onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        modifier = Modifier.weight(1f),
                        enabled = !state.moduleBusy,
                    )
                    PrimaryButton(
                        text = "扫描待安装目录",
                        onClick = { vm.scanPendingModules() },
                        modifier = Modifier.weight(1f),
                        enabled = !state.moduleBusy,
                    )
                }
                if (state.moduleMessage.isNotBlank()) {
                    Text(state.moduleMessage, color = palette.primary, fontSize = 12.sp)
                }
                if (state.moduleBusy) Text("处理中…", color = palette.textSub, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("容器共享存储挂载（/sdcard）", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "默认 NONE：不把共享存储挂载进容器；LEGACY_RW 为兼容开关（默认关闭，开启需二次确认并写审计）。",
                    color = palette.textSub, fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip("NONE", localMode == null, { vm.setSdcardMountMode(SharedStorageMode.NONE); localMode = SharedStorageMode.NONE })
                    PillChip("READ_ONLY", localMode == SharedStorageMode.READ_ONLY, { vm.setSdcardMountMode(SharedStorageMode.READ_ONLY); localMode = SharedStorageMode.READ_ONLY })
                    PillChip("LEGACY_RW", localMode == SharedStorageMode.LEGACY_RW, { confirmLegacy = true })
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (state.modules.isEmpty()) {
            Text("尚未安装模块。可导入 .miumod.zip（开发者模式）或使用内置官方逆向分析模块。", color = palette.textSub, fontSize = 13.sp)
        }
        state.modules.forEach { rec ->
            ModuleCard(rec = rec, now = now, vm = vm)
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(20.dp))
    }

    if (confirmDev) {
        AlertDialog(
            onDismissRequest = { confirmDev = false },
            title = { Text("开启开发者模式？") },
            text = { Text("模块脚本以你的权限在容器内运行；PRoot 不是内核级安全沙箱。请只安装你信任的本地开发模块。") },
            confirmButton = { TextButton(onClick = { confirmDev = false; vm.setModuleDeveloperMode(true) }) { Text("我已知悉并开启") } },
            dismissButton = { TextButton(onClick = { confirmDev = false }) { Text("取消") } },
        )
    }
    if (confirmLegacy) {
        AlertDialog(
            onDismissRequest = { confirmLegacy = false },
            title = { Text("开启 LEGACY_RW 兼容挂载？") },
            text = { Text("将把手机共享存储以可写方式挂载到容器 /sdcard，扩大脚本可触达范围；仅为兼容旧工作流，默认不建议开启。开启会写入审计。") },
            confirmButton = { TextButton(onClick = { confirmLegacy = false; localMode = SharedStorageMode.LEGACY_RW; vm.setSdcardMountMode(SharedStorageMode.LEGACY_RW) }) { Text("确认开启") } },
            dismissButton = { TextButton(onClick = { confirmLegacy = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun ModuleCard(rec: ModuleInstallRecord, now: Long, vm: MiaoViewModel) {
    val palette = MiaoColors.current
    val remaining = ((rec.undoDeadlineAt - now) / 1000L).coerceAtLeast(0L)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rec.pkg, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("v${rec.version} · ${rec.trustLevel} · ${rec.state}", color = palette.primary, fontSize = 12.sp)
                }
                val badge = when (rec.trustLevel) {
                    ModuleTrustLevel.OFFICIAL_BUILTIN -> "官方内置"
                    ModuleTrustLevel.LOCAL_DEV -> "本地开发 · 未签名"
                    ModuleTrustLevel.THIRD_PARTY -> "第三方"
                }
                Text(badge, color = if (rec.trustLevel == ModuleTrustLevel.LOCAL_DEV) palette.danger else palette.textSub, fontSize = 11.sp)
            }
            Text("许可：${rec.license} · 校验：${rec.manifestSha256.take(12)}…", color = palette.textSub, fontSize = 12.sp)
            if (rec.lastProbeError.isNotBlank()) {
                Text("最近探测：${rec.lastProbeError.take(180)}", color = palette.warning, fontSize = 12.sp)
            }
            if (rec.trustLevel == ModuleTrustLevel.LOCAL_DEV) {
                Text("⚠ 未签名本地开发模块：请确认来源可信后再启用", color = palette.danger, fontSize = 11.sp)
            }
            if (rec.state == ModuleState.UNINSTALL_PENDING) {
                Text("回收站中：${remaining} 秒内可撤销；到期仅删除受管 .trash/${rec.pkg}", color = palette.warning, fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (rec.state) {
                    ModuleState.INSTALLED_DISABLED -> PrimaryButton("启用", { vm.moduleEnable(rec.pkg) }, Modifier.weight(1f))
                    ModuleState.HEALTHY -> PrimaryButton("停用", { vm.moduleDisable(rec.pkg) }, Modifier.weight(1f))
                    ModuleState.DEGRADED -> PrimaryButton("重试探测/启用", { vm.moduleEnable(rec.pkg) }, Modifier.weight(1f))
                    ModuleState.UNINSTALL_PENDING -> {
                        PrimaryButton("撤销卸载", { vm.moduleUndoUninstall(rec.pkg) }, Modifier.weight(1f))
                        PrimaryButton("立即清理", { vm.moduleCommitUninstall(rec.pkg) }, Modifier.weight(1f))
                    }
                    else -> Text(rec.state.name, color = palette.textSub, fontSize = 12.sp)
                }
                if (rec.state == ModuleState.HEALTHY || rec.state == ModuleState.DEGRADED || rec.state == ModuleState.INSTALLED_DISABLED) {
                    PrimaryButton("卸载", { vm.moduleUninstall(rec.pkg) }, Modifier.weight(1f))
                }
            }
        }
    }
}
