package com.muyun.miao.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.muyun.miao.core.dev.BuiltinPermissionSnapshot
import com.muyun.miao.core.dev.BuiltinPermissions
import com.muyun.miao.core.dev.LocAmcpCatalog
import com.muyun.miao.core.dev.LocAmcpServer
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 逆向与系统控制（v0.1.34 内置能力版）：
 * - 能力直接集成在软件内，AI 在对话中直接调用，无需单独启动服务或配置地址；
 * - 每个能力分组明确列出所需权限并实时校验：无权限时不可开启，显示清晰的权限不足提示；
 * - 页面不展示内部引擎名称，仅呈现用户可理解的能力与权限说明。
 */
@Composable
fun SettingsLocAmcpScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
    onOpenPhoneControl: () -> Unit = {},
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val server = state.mcpServers.firstOrNull { it.builtin == "locamcp" }
    val locState by LocAmcpServer.state.collectAsState()
    val binaryAvailable = remember { LocAmcpServer.resolveBinary(context) != null }
    val enabled = server?.enabled == true
    val tools = server?.tools.orEmpty()
    val enabledTools = tools.count { it.enabled }

    var refresh by remember { mutableStateOf(0) }
    var snapshot by remember { mutableStateOf(BuiltinPermissionSnapshot()) }
    var checkingRoot by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refresh) {
        checkingRoot = true
        snapshot = withContext(Dispatchers.IO) { BuiltinPermissions.snapshot(context, detectRoot = true) }
        checkingRoot = false
        // 权限被收回后自动关闭对应分组，保证「无权限不可开启」
        vm.syncBuiltinPermissions()
    }

    fun openAllFilesSettings() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            } else {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
        }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            vm.notify("请在系统设置中为沐云杪AI开启「所有文件访问权限」")
        }
    }

    fun openAccessibilitySettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        vm.notify("请在无障碍列表中找到「沐云杪AI」并开启后返回")
    }

    fun openShizuku() {
        runCatching {
            if (snapshot.shizuku) {
                val launch = context.packageManager.getLaunchIntentForPackage(PhoneControl.SHIZUKU_PKG)
                if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            }
        }.onFailure { vm.notify("无法打开 Shizuku，请手动前往「设置 → 手机控制」") }
    }

    fun grantFor(target: String) {
        when (target) {
            "files" -> openAllFilesSettings()
            "accessibility" -> openAccessibilitySettings()
            "system" -> onOpenPhoneControl()
            else -> Unit
        }
    }

    SettingsPage(
        title = "逆向与系统控制",
        subtitle = "内置能力 · 逆向分析 / 系统控制 / 网络与部署（AI 直接调用）",
        onBack = onBack,
    ) {
        // 总开关：内置能力，无服务/地址概念
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                enabled && locState.running -> palette.success
                                enabled -> palette.primary
                                else -> palette.textFaint
                            },
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "启用内置逆向与系统能力",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            !binaryAvailable -> "当前设备架构不支持（仅支持 arm64-v8a / x86_64）"
                            enabled && locState.running -> "已就绪 · 已识别 ${tools.size} 个工具，已启用 $enabledTools 个"
                            enabled -> "正在初始化内置工具…"
                            else -> "已关闭 · 开启后 AI 在对话中直接调用，无需启动服务"
                        },
                        color = if (!binaryAvailable) palette.danger else palette.textSub,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MiaoSwitch(
                    checked = enabled,
                    onCheckedChange = { want ->
                        if (want && !binaryAvailable) {
                            vm.notify("当前设备架构不支持内置工具（仅支持 arm64-v8a / x86_64）")
                        } else {
                            vm.toggleLocAmcp(want)
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "能力直接内置于本软件，由 AI 按需直接调用；不需要手动启动服务，也不作为外部 MCP 服务配置。仅当对应分组已开启且权限满足时才会生效。",
                color = palette.textFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
            if (locState.lastError.isNotBlank() && enabled && !locState.running) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "初始化失败：${locState.lastError}",
                    color = palette.danger,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        SettingsGap(16)

        // 权限与授权状态（功能开启前的校验基础）
        SettingsGroupLabel("权限与授权状态（开启对应功能前需满足）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                PermissionStatusRow(
                    title = "所有文件访问权限",
                    desc = if (snapshot.allFiles) "已授权：可读取/分析公共目录中的 APK、DEX、ELF、SO 与文件"
                    else "未授权：逆向分析、文件系统分组将不可开启",
                    ok = snapshot.allFiles,
                    actionText = if (snapshot.allFiles) "已授权" else "去授权",
                    actionEnabled = !snapshot.allFiles,
                    onClick = { openAllFilesSettings() },
                )
                SettingsRowDivider(palette)
                PermissionStatusRow(
                    title = "无障碍服务",
                    desc = if (snapshot.accessibility) "已开启：可用于 UI 树、点击输入、截图录屏等屏幕输入能力"
                    else "未开启：屏幕输入分组将不可开启（也可用 Root 替代）",
                    ok = snapshot.accessibility,
                    actionText = if (snapshot.accessibility) "已开启" else "去开启",
                    actionEnabled = !snapshot.accessibility,
                    onClick = { openAccessibilitySettings() },
                )
                SettingsRowDivider(palette)
                PermissionStatusRow(
                    title = "Root 权限",
                    desc = when {
                        checkingRoot -> "正在检测 su …"
                        snapshot.root -> "已授权：可开启系统控制分组并执行系统级操作"
                        else -> "未检测到可用 Root：系统控制分组需 Root 或安装 Shizuku"
                    },
                    ok = snapshot.root,
                    actionText = if (snapshot.root) "已授权" else "重新检测",
                    actionEnabled = !snapshot.root,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
                            vm.notify(if (ok) "检测到 Root 权限" else "未检测到可用 Root（su 不存在或未授权）")
                            refresh++
                        }
                    },
                )
                SettingsRowDivider(palette)
                PermissionStatusRow(
                    title = "Shizuku",
                    desc = if (snapshot.shizuku) "已安装：请在 Shizuku 内启动服务并授权本应用；可作为系统控制的免 Root 方案"
                    else "未安装：安装并授权 Shizuku 后可免 Root 开启系统控制",
                    ok = snapshot.shizuku,
                    actionText = if (snapshot.shizuku) "打开" else "去安装",
                    actionEnabled = true,
                    onClick = { openShizuku() },
                )
                SettingsRowDivider(palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Root / Shizuku 统一管理与检测",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    PillChip(text = "打开手机控制", selected = false, onClick = onOpenPhoneControl)
                }
            }
        }

        SettingsGap(16)

        // 能力分组 + 所需权限 + 校验开关
        SettingsGroupLabel("内置能力与权限要求（无权限不可开启）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                LocAmcpCatalog.CATEGORIES.forEachIndexed { index, cat ->
                    if (index > 0) SettingsRowDivider(palette)
                    val access = BuiltinPermissions.accessFor(cat, snapshot)
                    val catTools = tools.filter { LocAmcpCatalog.categoryOf(it.name) == cat }
                    val catEnabled = access.granted && catTools.isNotEmpty() && catTools.all { it.enabled }
                    Column(modifier = Modifier.padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "$cat · ${catTools.size} 个",
                                        color = palette.text,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    SettingsStatusPill(
                                        text = if (access.granted) "权限已满足" else "权限不足",
                                        active = access.granted,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = when (cat) {
                                        LocAmcpCatalog.REVERSE -> "APK/DEX/Smali/ARSC/AXML/ELF/SO 解析、反编译、签名与校验"
                                        LocAmcpCatalog.FILES -> "文件读写、复制、移动、删除、搜索与哈希"
                                        LocAmcpCatalog.SYSTEM -> "Shell 脚本、进程、应用管理、系统属性与设置"
                                        LocAmcpCatalog.INPUT -> "截图录屏、UI 树、坐标点击、滑动与文本输入"
                                        LocAmcpCatalog.NETDEPLOY -> "HTTP 请求、Ping、本地静态服务与远程站点发布部署"
                                        else -> "其他扩展能力"
                                    },
                                    color = palette.textFaint,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "所需权限：${access.required}",
                                    color = if (access.granted) palette.textSub else palette.danger,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                )
                                if (!access.granted) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = access.missingHint,
                                        color = palette.danger,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.alpha(if (access.granted) 1f else 0.45f)) {
                                MiaoSwitch(
                                    checked = catEnabled,
                                    onCheckedChange = { want ->
                                        if (want && !access.granted) {
                                            vm.notify(access.missingHint)
                                        } else {
                                            vm.setLocAmcpCategoryEnabled(cat, want)
                                        }
                                    },
                                )
                            }
                        }
                        if (!access.granted) {
                            Spacer(Modifier.height(6.dp))
                            PillChip(
                                text = when (access.grantTarget) {
                                    "files" -> "去开启所有文件访问权限"
                                    "system" -> "去手机控制授权 Root / Shizuku"
                                    "accessibility" -> "去开启无障碍服务"
                                    else -> "去授权"
                                },
                                selected = true,
                                onClick = { grantFor(access.grantTarget) },
                            )
                        }
                    }
                }
            }
        }

        SettingsGap(12)
        Text(
            text = "权限校验规则：未满足所需权限时，该分组开关不可开启并会显示权限不足提示；已开启后若在系统设置中收回权限，返回本页会自动关闭对应分组。AI 调用时同样会再次校验权限，权限不足会明确告知缺少的权限，不会伪造结果。\n说明：内置组件采用 MIT 开源许可（版权与许可全文随包见「开源许可」页）；全部能力运行在应用沙盒权限内，实际可执行范围以设备授权为准。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
        )
        SettingsGap(18)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    desc: String,
    ok: Boolean,
    actionText: String,
    actionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                SettingsStatusPill(text = if (ok) "已就绪" else "未授权", active = ok)
            }
            Spacer(Modifier.height(2.dp))
            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        PillChip(text = actionText, selected = actionEnabled, onClick = { if (actionEnabled) onClick() })
    }
}

@Composable
private fun SettingsRowDivider(palette: com.muyun.miao.core.ui.MiaoPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.hairline),
    )
}
