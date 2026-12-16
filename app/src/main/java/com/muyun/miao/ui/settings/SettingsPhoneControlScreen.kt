package com.muyun.miao.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 手机控制设置（参考 Aiqyll DeviceAccess / RootManager / ShizukuManager 与 dsh-Go 手机控制面板）：
 * 统一管理 AI 读取手机文件与操作手机所需的权限：所有文件访问、无障碍、Shizuku、Root。
 */
@Composable
fun SettingsPhoneControlScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val features = state.features

    var refresh by remember { mutableStateOf(0) }
    var rootAvailable by remember { mutableStateOf<Boolean?>(null) }
    var allFiles by remember { mutableStateOf(PhoneControl.hasAllFilesAccess(context)) }
    var accessibility by remember { mutableStateOf(PhoneControl.accessibilityEnabled(context)) }
    var shizukuInstalled by remember { mutableStateOf(PhoneControl.isShizukuInstalled(context)) }

    val filePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh++ }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refresh) {
        allFiles = PhoneControl.hasAllFilesAccess(context)
        accessibility = PhoneControl.accessibilityEnabled(context)
        shizukuInstalled = PhoneControl.isShizukuInstalled(context)
        rootAvailable = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
    }

    SettingsPage(
        title = "手机控制",
        subtitle = "AI 直接读取手机文件与操作手机",
        onBack = onBack,
    ) {
        // 总开关
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用手机控制", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "允许 AI 调用手机控制工具：读取共享存储文件、打开应用、执行返回/主页等基础操作与 Shell",
                        color = palette.textFaint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(checked = features.phoneControlEnabled, onCheckedChange = { on ->
                    vm.updateFeatures { it.copy(phoneControlEnabled = on) }
                })
            }
        }
        Spacer(Modifier.height(16.dp))

        SettingsGroupLabel("权限与能力")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            PermissionRow(
                title = "所有文件访问权限",
                desc = if (allFiles) "已授权：AI 可读取 /storage/emulated/0 内的文档与资料" else "未授权：无法列出/读取共享存储文件",
                ok = allFiles,
                actionText = if (allFiles) "已开启" else "去授权",
                enabled = !allFiles,
                onClick = {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        } else {
                            filePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                        vm.notify("请在系统设置为沐云杪AI开启文件访问权限")
                    }
                },
            )
            SettingsDivider()
            PermissionRow(
                title = "无障碍服务",
                desc = if (accessibility) "已开启：可执行返回 / 主页 / 最近任务 / 通知栏" else "未开启：基础手机操作不可用（可用 Root 替代）",
                ok = accessibility,
                actionText = if (accessibility) "已开启" else "去开启",
                enabled = true,
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    vm.notify("请在无障碍列表中找到「沐云杪AI」并开启")
                },
            )
            SettingsDivider()
            PermissionRow(
                title = "Shizuku",
                desc = if (shizukuInstalled) "已安装：请先在 Shizuku 内启动服务并授权本应用" else "未安装：安装 Shizuku 可获得免 Root 的 shell 能力",
                ok = shizukuInstalled,
                actionText = if (shizukuInstalled) "打开" else "去下载",
                enabled = true,
                onClick = {
                    if (shizukuInstalled) {
                        val launch = context.packageManager.getLaunchIntentForPackage(PhoneControl.SHIZUKU_PKG)
                        runCatching {
                            if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                        }.onFailure { vm.notify("无法打开 Shizuku") }
                    } else {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                        }.onFailure { vm.notify("无法打开下载页面") }
                    }
                },
            )
            SettingsDivider()
            PermissionRow(
                title = "Root 权限",
                desc = when (rootAvailable) {
                    null -> "正在检测 su …"
                    true -> "已授权：可执行 Root Shell 与系统级操作"
                    false -> "未检测到可用 su（Magisk / KernelSU / APatch 等）"
                },
                ok = rootAvailable == true,
                actionText = "检测",
                enabled = true,
                onClick = {
                    rootAvailable = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
                        rootAvailable = ok
                        vm.notify(if (ok) "检测到 Root 权限" else "未检测到可用 Root（su 不存在或未授权）")
                    }
                },
            )
        }
        Spacer(Modifier.height(16.dp))

        SettingsGroupLabel("权限模式")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("auto" to "自动", "accessibility" to "无障碍", "shizuku" to "Shizuku", "root" to "Root").forEach { (key, label) ->
                    PillChip(
                        text = label,
                        selected = features.phoneMode == key,
                        onClick = { vm.updateFeatures { it.copy(phoneMode = key) } },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val modeDesc = when (features.phoneMode) {
                "root" -> "优先使用 Root（su）执行 Shell 与全局操作；未授权时提示失败。"
                "shizuku" -> "使用 Shizuku 能力；未安装或未授权时降级为应用 shell。"
                "accessibility" -> "仅使用无障碍执行基础操作（返回/主页/最近任务/通知栏），不执行 Shell。"
                else -> "自动：有 Root 用 Root，否则可用无障碍；基础文件读取仅需「所有文件访问权限」。"
            }
            Text(text = modeDesc, color = palette.textSub, fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(6.dp))
            val capability = when {
                (features.phoneMode == "root" || features.phoneMode == "auto") && rootAvailable == true -> "Root"
                features.phoneMode == "shizuku" && shizukuInstalled -> "Shizuku"
                accessibility -> "无障碍"
                else -> "应用权限"
            }
            Text(
                text = "当前能力：$capability",
                color = palette.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(16.dp))

        SettingsGroupLabel("AI 可用的手机控制工具")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            val tools = listOf(
                "phone_list_files" to "列出手机共享存储目录（/storage/emulated/0）",
                "phone_read_file" to "读取手机文本文件内容（支持 Markdown/TXT/JSON/代码等）",
                "phone_open_app" to "按应用名或包名打开手机上的应用",
                "phone_action" to "执行返回 / 主页 / 最近任务 / 通知栏（需无障碍或 Root）",
                "phone_shell" to "以 Root / Shizuku（降级 shell）执行命令",
                "phone_status" to "查看当前手机控制权限状态",
                "phone_open_url" to "在内置浏览器打开网址或搜索词",
                "browse" to "AI 直接调用内置浏览器：打开网页或读取网页正文",
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                tools.forEach { (name, desc) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.primary.copy(alpha = 0.65f)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(name, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "所有路径限制在 /storage/emulated/0 内；无权限时工具会返回明确的授权提示，AI 不会伪造操作结果。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    ok: Boolean,
    actionText: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                SettingsStatusPill(text = if (ok) "已就绪" else "未授权", active = ok)
            }
            Spacer(Modifier.height(3.dp))
            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        PillChip(
            text = actionText,
            selected = enabled,
            onClick = { if (enabled) onClick() },
        )
    }
}

@Composable
private fun SettingsDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.hairline),
    )
}
