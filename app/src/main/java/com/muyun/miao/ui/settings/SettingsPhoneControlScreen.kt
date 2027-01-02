package com.muyun.miao.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.ShizukuSupport
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.ui.common.BackgroundKeepAliveSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private data class DirectToolGroup(
    val title: String,
    val tools: String,
    val required: String,
    val granted: Boolean,
    val grantTarget: String,
)

/** 权限缺失检测项：缺什么权限、哪些功能不可调用、去哪里授权。 */
private data class MissingPermissionItem(
    val permission: String,
    val blocked: String,
    val detail: String,
    val target: String,
)

/**
 * 设备控制与权限（v0.1.47 去重重构）：
 * 1. 最上层：仅保留「启用内置逆向与系统能力」总开关（原「手机控制」工具与内置能力重复，已合并移除）；
 * 2. 权限与授权状态（融合权限模式）：权限模式按钮在最上面，下面紧接四项权限真实状态；
 * 3. 缺少权限检测：列出缺少权限与因此不能调用的功能；
 * 4. 能力分组与工具：统一由内置分组提供，权限符合时自动开启默认分组。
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
    var detected by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(BuiltinPermissionSnapshot()) }
    var shizukuInstalled by remember { mutableStateOf(false) }
    var shizukuBinder by remember { mutableStateOf(false) }

    val filePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refresh++ }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // Shizuku 应用内授权结果（Shizuku.requestPermission 弹窗点允许/拒绝后回调，无需跳转 Shizuku 应用）
    val shizukuPermissionListener = remember {
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == ShizukuSupport.REQUEST_CODE) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                vm.notify(if (granted) "Shizuku 已授权" else "Shizuku 授权被拒绝，可再次点「授权」重试")
                refresh++
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        ShizukuSupport.addPermissionListener(shizukuPermissionListener, mainHandler)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ShizukuSupport.removePermissionListener(shizukuPermissionListener)
        }
    }

    LaunchedEffect(refresh) {
        val (snap, installed, binder) = withContext(Dispatchers.IO) {
            // v0.1.55：每次刷新都清 root 缓存重新真实探测（su id / 无障碍连接 / Shizuku 授权）
            PhoneControl.invalidateRootCache()
            Triple(
                BuiltinPermissions.snapshot(context, detectRoot = true),
                PhoneControl.isShizukuInstalled(context),
                ShizukuSupport.isBinderAlive(),
            )
        }
        snapshot = snap
        shizukuInstalled = installed
        shizukuBinder = binder
        detected = true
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
            vm.notify("请在系统设置为沐云杪AI开启「所有文件访问权限」")
        }
    }

    fun openAccessibilitySettings() {
        // v0.6.0：统一安全跳转（详情页→无障碍列表→系统设置首页逐级回退，带 NEW_TASK），失败给出明确手动路径
        val opened = com.muyun.miao.core.util.AccessibilitySettingsNavigator.open(context)
        if (opened) {
            vm.notify("请在无障碍列表中找到「沐云杪AI」并开启后返回")
        } else {
            vm.notify("无法打开系统无障碍设置，请手动进入：系统设置 → 无障碍 → 已下载的服务 → 沐云杪AI 开启")
        }
    }

    fun downloadShizuku() {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { vm.notify("无法打开下载页，请稍后重试") }
    }

    /**
     * 直接获取 Shizuku 权限：服务已运行则调用 Shizuku.requestPermission 在当前应用内弹授权框（不跳转 Shizuku）；
     * 服务未运行且有 root 时先尝试后台自动启动 Shizuku 服务。
     */
    fun requestShizukuPermission() {
        scope.launch {
            val installed = withContext(Dispatchers.IO) { PhoneControl.isShizukuInstalled(context) }
            if (!installed) {
                downloadShizuku()
                vm.notify("未检测到 Shizuku：已打开下载页，安装并启动服务后返回本页点「授权」")
                return@launch
            }
            var alive = withContext(Dispatchers.IO) { ShizukuSupport.isBinderAlive() }
            if (!alive) {
                alive = withContext(Dispatchers.IO) {
                    if (!PhoneControl.hasRoot()) return@withContext false
                    val started = PhoneControl.runRootShell(
                        "sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh", 8000L,
                    ).ok || PhoneControl.runRootShell(
                        "sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh", 8000L,
                    ).ok || PhoneControl.runRootShell("sh /data/local/tmp/shizuku_starter.sh", 8000L).ok
                    if (!started) return@withContext false
                    repeat(15) {
                        delay(200)
                        if (ShizukuSupport.isBinderAlive()) return@withContext true
                    }
                    false
                }
            }
            if (!alive) {
                vm.notify("Shizuku 服务未运行：请先在 Shizuku 中启动服务，返回本页点「授权」即可直接弹窗授权")
                refresh++
                return@launch
            }
            if (withContext(Dispatchers.IO) { ShizukuSupport.hasPermission() }) {
                vm.notify("已获得 Shizuku 权限")
                refresh++
                return@launch
            }
            if (ShizukuSupport.shouldShowRationale()) {
                vm.notify("Shizuku 权限已被拒绝且不再询问：请在 Shizuku 应用内重置本应用权限后再点「授权」")
                refresh++
                return@launch
            }
            val requested = ShizukuSupport.requestPermission()
            vm.notify(if (requested) "已弹出 Shizuku 授权请求，请点「允许」" else "无法发起 Shizuku 授权，请确认 Shizuku 服务已启动")
        }
    }

    fun grantFor(target: String) {
        when (target) {
            "files" -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    runCatching { filePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE) }
                        .onFailure { openAllFilesSettings() }
                } else openAllFilesSettings()
            }
            "accessibility" -> openAccessibilitySettings()
            "system" -> {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
                    if (ok) {
                        vm.notify("检测到 root 权限")
                        refresh++
                    } else {
                        // 无 root：直接走应用内 Shizuku 授权弹窗，不再跳转 Shizuku 应用授权
                        requestShizukuPermission()
                    }
                }
            }
            else -> Unit
        }
    }

    val missingItems: List<MissingPermissionItem> = buildList {
        if (!snapshot.allFiles) add(
            MissingPermissionItem(
                permission = "所有文件访问权限",
                blocked = "逆向分析、文件系统",
                detail = "APK/DEX/ELF/SO 解析、反编译、签名校验；文件读写、复制、移动、删除、搜索与哈希",
                target = "files",
            ),
        )
        if (!snapshot.accessibility && !snapshot.root) add(
            MissingPermissionItem(
                permission = "无障碍服务（或 root 权限）",
                blocked = "屏幕输入",
                detail = "截图录屏、UI 树读取、坐标点击 / 滑动与文本输入",
                target = "accessibility",
            ),
        )
        if (!snapshot.root && !snapshot.shizuku) add(
            MissingPermissionItem(
                permission = "root 权限或 Shizuku",
                blocked = "系统控制 / Shell",
                detail = "Shell 脚本、进程与系统设置、系统属性、应用启停管理",
                target = "system",
            ),
        )
    }

    val capability = when {
        (features.phoneMode == "root" || features.phoneMode == "auto") && snapshot.root -> "root"
        snapshot.shizuku && features.phoneMode != "accessibility" && features.phoneMode != "root" -> "Shizuku"
        snapshot.accessibility -> "无障碍"
        else -> "应用权限"
    }

    SettingsPage(
        title = "设备控制与权限",
        subtitle = "权限与模式 · 缺少权限检测 · 后台运行与保活 · 内置能力分组",
        onBack = onBack,
        tourAnchor = "settings.permissions",
    ) {
        // —— 1. 内置工具直连说明（v0.1.54：不再使用 MCP，AI 通过 DEV_CALL 直接调用） ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(palette.success),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "内置工具 · 直接调用（无需 MCP）",
                        color = palette.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "AI 通过 DEV_CALL 直接调用全部内置能力：开发沙盒、内置 Linux 环境、应用发消息、设备界面操作与系统命令；无需添加 MCP 服务器，权限满足即可使用。",
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 15.5.sp,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // —— 2. 权限与授权状态（融合权限模式：模式按钮放在授权状态上面） ——
        SettingsGroupLabel("权限与授权状态")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Column {
                Text("权限模式", color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("auto" to "自动", "accessibility" to "无障碍", "shizuku" to "Shizuku", "root" to "root").forEach { (key, label) ->
                        PillChip(
                            text = label,
                            selected = features.phoneMode == key,
                            onClick = { vm.updateFeatures { it.copy(phoneMode = key) } },
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                val modeDesc = when (features.phoneMode) {
                    "root" -> "仅使用 root（su）执行 Shell 与系统命令；未授权时返回明确失败提示。"
                    "shizuku" -> "仅使用 Shizuku（应用内弹窗授权）执行 Shell；未授权时返回明确失败提示。"
                    "accessibility" -> "仅使用无障碍执行界面自动化（发消息/点击/输入等），不执行系统 Shell。"
                    else -> "自动：有 root 先用 root，没有 root 再用 Shizuku；两者都没有时返回授权引导，界面自动化仍可用无障碍。"
                }
                Text(
                    text = "$modeDesc 当前能力：$capability" + if (detected) {
                        if (missingItems.isEmpty()) " · 权限齐全" else " · 缺 ${missingItems.size} 项"
                    } else " · 检测中…",
                    color = palette.textSub,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

                PermissionRow(
                    title = "所有文件访问权限",
                    desc = if (snapshot.allFiles) "已授权：可读取 /storage/emulated/0 与逆向分析公共目录文件"
                    else "未授权：无法列出/读取共享存储文件，逆向分析与文件系统不可用",
                    ok = snapshot.allFiles,
                    actionText = if (snapshot.allFiles) "已授权" else "去授权",
                    enabled = !snapshot.allFiles,
                    onClick = { openAllFilesSettings() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "无障碍服务",
                    desc = when {
                        snapshot.accessibility -> "已真实连接：可执行界面读取、点击/输入、打开应用并按联系人发消息（无需 root）"
                        snapshot.accessibilityEnabled -> "系统设置已开启，但服务尚未连接：请关闭后重新开启「沐云杪AI」无障碍服务，返回本页自动检测"
                        else -> "未开启：发消息/界面自动化不可用（可开启无障碍或在自动模式下用 root/Shizuku）"
                    },
                    ok = snapshot.accessibility,
                    actionText = if (snapshot.accessibility) "已连接" else "去开启",
                    enabled = !snapshot.accessibility,
                    onClick = { openAccessibilitySettings() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "Shizuku",
                    desc = when {
                        snapshot.shizuku -> "已真实授权（Shizuku 服务运行中且已允许本应用）：自动模式无 root 时用 Shizuku 执行 shell"
                        !shizukuInstalled -> "未安装：安装 Shizuku 可获得免 root 的 shell 能力（自动模式无 root 时使用）"
                        !snapshot.shizukuReady -> "已安装但服务未运行：先在 Shizuku 内启动服务，返回本页点「授权」"
                        else -> "服务运行中，尚未授权：点「授权」在当前页面弹窗，无需跳转到 Shizuku 授权"
                    },
                    ok = snapshot.shizuku,
                    actionText = when {
                        snapshot.shizuku -> "已授权"
                        !shizukuInstalled -> "去下载"
                        !shizukuBinder -> "启动"
                        else -> "授权"
                    },
                    enabled = !snapshot.shizuku,
                    onClick = { requestShizukuPermission() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "root 权限",
                    desc = when {
                        !detected -> "正在检测 su …"
                        snapshot.root -> "已真实授权（su id 返回 uid=0）：自动模式优先用 root 执行系统命令"
                        else -> "未检测到可用 su（Magisk / KernelSU / APatch 等）"
                    },
                    ok = snapshot.root,
                    actionText = if (snapshot.root) "已授权" else "检测",
                    enabled = !snapshot.root,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { PhoneControl.invalidateRootCache(); PhoneControl.hasRoot() }
                            vm.notify(if (ok) "检测到 root 权限" else "未检测到可用 root（su 不存在或未授权）")
                            refresh++
                        }
                    },
                )
                SettingsDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (missingItems.isEmpty() && detected) "权限变化后自动同步；权限满足时自动开启逆向分析、文件系统等默认分组"
                        else "授权后返回本页会自动重新检测并同步可用功能",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    PillChip(text = "重新检测", selected = false, onClick = { PhoneControl.invalidateRootCache(); refresh++ })
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // —— 3. 缺少权限检测：缺什么权限 → 哪些功能不可调用 ——
        SettingsGroupLabel("缺少权限检测")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("权限检测结果", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            !detected -> "正在检测设备权限…"
                            missingItems.isEmpty() -> "权限齐全：当前已开启的功能均可被 AI 调用"
                            else -> "缺少 ${missingItems.size} 项权限，以下功能无法开启或调用"
                        },
                        color = when {
                            !detected -> palette.textSub
                            missingItems.isEmpty() -> palette.success
                            else -> palette.danger
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                if (detected) {
                    SettingsStatusPill(
                        text = if (missingItems.isEmpty()) "权限齐全" else "缺 ${missingItems.size} 项",
                        active = missingItems.isEmpty(),
                    )
                }
            }
            if (detected && missingItems.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                missingItems.forEachIndexed { index, item ->
                    if (index > 0) SettingsDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.danger))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "缺少「${item.permission}」→ 不可调用：${item.blocked}",
                                color = palette.text,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = item.detail,
                                color = palette.textFaint,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        PillChip(text = "去授权", selected = true, onClick = { grantFor(item.target) })
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // —— 3.5 后台运行与保活（v0.1.92：由原独立页面迁入） ——
        SettingsGroupLabel("后台运行与保活")
        BackgroundKeepAliveSection(state = state, vm = vm)
        Spacer(Modifier.height(14.dp))

        // —— 4. 直连能力分组与权限要求（无 MCP 开关，按权限自动可用） ——
        SettingsGroupLabel("直连工具分组（权限满足即可调用）")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                val groups = listOf(
                    DirectToolGroup(
                        "文件读写与编辑（Aiqyll 思路）",
                        "write_file / append_file / edit_file / read_file / list_files / search_files / make_dir / delete_file；支持 Mychangwu 与共享存储绝对路径",
                        "工作区无需权限；共享存储读写需所有文件访问权限",
                        snapshot.allFiles,
                        "files",
                    ),
                    DirectToolGroup(
                        "逆向分析（原生解析，无需 MCP）",
                        "apk_info / apk_analyze / apk_verify / axml_dump / dex_info / dex_strings / dex_search；反编译 Java/Smali 走内置 Alpine 环境 env_install env=reverse + env_call",
                        "读取共享存储 APK 需所有文件访问权限（工作区文件无需）",
                        snapshot.allFiles,
                        "files",
                    ),
                    DirectToolGroup(
                        "开发沙盒与内置环境",
                        "run / preview / browse / subagent / js_run（内置 JS 引擎）/ env_list / env_check / lite 默认已就绪（无需安装）/ env_call / env_remove / data_list / system_info",
                        "无需额外权限（沙盒写入 Mychangwu / 容器环境在应用内运行）",
                        true,
                        "none",
                    ),
                    DirectToolGroup(
                        "应用发消息与界面自动化",
                        "app_send_message / device_ui（screen / dump / texts / click / type / tap / swipe / scroll / long_press / intent / clipboard / open / apps / screenshot 等）",
                        "无障碍服务（已真实连接）",
                        snapshot.accessibility || snapshot.root,
                        "accessibility",
                    ),
                    DirectToolGroup(
                        "系统命令",
                        "device_shell / system_info（自动模式：有 root 先用 root，否则用 Shizuku 执行 shell 命令）",
                        "root 权限或 Shizuku 已授权",
                        snapshot.root || snapshot.shizuku,
                        "system",
                    ),
                )
                groups.forEachIndexed { index, g ->
                    if (index > 0) SettingsDivider()
                    Column(modifier = Modifier.padding(vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = g.title,
                                color = palette.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            SettingsStatusPill(
                                text = when {
                                    !detected -> "检测中"
                                    g.granted -> "已就绪"
                                    else -> "需授权"
                                },
                                active = detected && g.granted,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(g.tools, color = palette.textSub, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "所需权限：${g.required}",
                            color = if (g.granted) palette.textSub else palette.danger,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                        )
                        if (detected && !g.granted) {
                            Spacer(Modifier.height(5.dp))
                            PillChip(
                                text = when (g.grantTarget) {
                                    "accessibility" -> "去开启无障碍服务"
                                    "system" -> "去授权 root / Shizuku（应用内弹窗）"
                                    else -> "去授权"
                                },
                                selected = true,
                                onClick = { grantFor(g.grantTarget) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "说明：v0.1.58 起 lite 开发环境默认自动就绪（无需安装）（BusyBox + Rhino JS 引擎，零下载）与 Mika 风格界面观察/滚动查找策略；系统控制、文件写入/编辑、逆向分析等均为直连工具（Aiqyll 文件/系统工具思路 + 原生 APK/DEX/AXML 解析重写），不注册 MCP 服务，AI 通过 DEV_CALL 直接调用；历史对话遗留的旧 MCP_CALL 写法会自动翻译为直连调用。所有权限均为真实探测，权限不足时返回授权引导，不会伪造结果。",
            color = palette.textFaint,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        )
        SettingsGap(18)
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
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = palette.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                SettingsStatusPill(text = if (ok) "已就绪" else "未授权", active = ok)
            }
            Spacer(Modifier.height(3.dp))
            Text(desc, color = palette.textFaint, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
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
