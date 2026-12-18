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

/** 权限缺失检测项：缺什么权限、哪些功能不可调用、去哪里授权。 */
private data class MissingPermissionItem(
    val permission: String,
    val blocked: String,
    val detail: String,
    val target: String,
)

/**
 * 设备控制与权限（v0.1.35，合并原「手机控制」与「逆向与系统控制」）：
 * - 顶部「缺少权限检测」明确列出缺失权限与因此不能调用的功能；
 * - 手机控制：所有文件访问 / 无障碍 / Shizuku / Root 真实检测与系统授权跳转、权限模式；
 * - 逆向与系统控制：内置能力（无需启动服务/不是外部 MCP），按分组校验权限，无权限不可开启；
 * - 全部权限与开关均为真实设备能力校验（BuiltinPermissions / PhoneControl）。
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

    val server = state.mcpServers.firstOrNull { it.builtin == "locamcp" }
    val locState by LocAmcpServer.state.collectAsState()
    val binaryAvailable = remember { LocAmcpServer.resolveBinary(context) != null }
    val builtinEnabled = server?.enabled == true
    val tools = server?.tools.orEmpty()
    val enabledTools = tools.count { it.enabled }

    var refresh by remember { mutableStateOf(0) }
    var detected by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(BuiltinPermissionSnapshot()) }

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
        snapshot = withContext(Dispatchers.IO) { BuiltinPermissions.snapshot(context, detectRoot = true) }
        detected = true
        // 权限变化后同步内置能力分组：已开启但权限被收回的分组自动关闭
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
            vm.notify("请在系统设置为沐云杪AI开启「所有文件访问权限」")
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
        }.onFailure { vm.notify("无法打开 Shizuku，请稍后重试") }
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
                        vm.notify("检测到 Root 权限")
                        refresh++
                    } else {
                        openShizuku()
                        vm.notify("未检测到 Root：可安装并授权 Shizuku，或授予 Root 后返回刷新")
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
                permission = "无障碍服务（或 Root 权限）",
                blocked = "屏幕输入",
                detail = "截图录屏、UI 树读取、坐标点击 / 滑动、文本输入",
                target = "accessibility",
            ),
        )
        if (!snapshot.root && !snapshot.shizuku) add(
            MissingPermissionItem(
                permission = "Root 权限或 Shizuku",
                blocked = "系统控制",
                detail = "Shell 脚本、进程与系统设置、系统属性、应用启停管理",
                target = "system",
            ),
        )
    }

    SettingsPage(
        title = "设备控制与权限",
        subtitle = "权限检测 · 手机控制 · 内置逆向与系统能力（AI 直接调用）",
        onBack = onBack,
    ) {
        // —— 1. 缺少权限检测：明确缺什么权限、哪些功能因此不可调用 ——
        SettingsGroupLabel("缺少权限检测")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("权限检测结果", color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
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
                    if (index > 0) Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.hairline),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.danger),
                        )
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
                        PillChip(
                            text = "去授权",
                            selected = true,
                            onClick = { grantFor(item.target) },
                        )
                    }
                }
            }
            if (detected) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (missingItems.isEmpty()) "无障碍 / 文件访问 / Root / Shizuku 均已检测" else "授权后返回本页会自动重新检测并同步可用功能",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    PillChip(
                        text = "重新检测",
                        selected = false,
                        onClick = { refresh++ },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // —— 2. 手机控制总开关 ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用手机控制", color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "允许 AI 调用手机控制工具：读取共享存储文件、打开应用、执行返回/主页等基础操作与 Shell",
                        color = palette.textFaint,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
                Spacer(Modifier.width(12.dp))
                MiaoSwitch(checked = features.phoneControlEnabled, onCheckedChange = { on ->
                    vm.updateFeatures { it.copy(phoneControlEnabled = on) }
                })
            }
        }
        Spacer(Modifier.height(14.dp))

        // —— 3. 权限与授权状态（真实检测 + 系统授权跳转） ——
        SettingsGroupLabel("权限与授权状态")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                PermissionRow(
                    title = "所有文件访问权限",
                    desc = if (snapshot.allFiles) "已授权：可读取 /storage/emulated/0 与逆向分析公共目录文件"
                    else "未授权：无法列出/读取共享存储文件，逆向分析与文件系统不可开启",
                    ok = snapshot.allFiles,
                    actionText = if (snapshot.allFiles) "已授权" else "去授权",
                    enabled = !snapshot.allFiles,
                    onClick = { openAllFilesSettings() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "无障碍服务",
                    desc = if (snapshot.accessibility) "已开启：可执行返回 / 主页 / 最近任务 / 通知栏与屏幕输入"
                    else "未开启：基础手机操作与屏幕输入不可用（可用 Root 替代）",
                    ok = snapshot.accessibility,
                    actionText = if (snapshot.accessibility) "已开启" else "去开启",
                    enabled = !snapshot.accessibility,
                    onClick = { openAccessibilitySettings() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "Shizuku",
                    desc = if (snapshot.shizuku) "已安装：请在 Shizuku 内启动服务并授权本应用"
                    else "未安装：安装 Shizuku 可获得免 Root 的 shell 与系统控制能力",
                    ok = snapshot.shizuku,
                    actionText = if (snapshot.shizuku) "打开" else "去下载",
                    enabled = true,
                    onClick = { openShizuku() },
                )
                SettingsDivider()
                PermissionRow(
                    title = "Root 权限",
                    desc = when {
                        !detected -> "正在检测 su …"
                        snapshot.root -> "已授权：可执行 Root Shell、系统控制与替代无障碍操作"
                        else -> "未检测到可用 su（Magisk / KernelSU / APatch 等）"
                    },
                    ok = snapshot.root,
                    actionText = if (snapshot.root) "已授权" else "检测",
                    enabled = !snapshot.root,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { PhoneControl.hasRoot() }
                            vm.notify(if (ok) "检测到 Root 权限" else "未检测到可用 Root（su 不存在或未授权）")
                            refresh++
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // —— 4. 权限模式 ——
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
            Text(text = modeDesc, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(6.dp))
            val capability = when {
                (features.phoneMode == "root" || features.phoneMode == "auto") && snapshot.root -> "Root"
                features.phoneMode == "shizuku" && snapshot.shizuku -> "Shizuku"
                snapshot.accessibility -> "无障碍"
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

        // —— 5. 内置逆向与系统能力（原逆向与系统控制，已集成） ——
        SettingsGroupLabel("内置逆向与系统能力")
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
                                builtinEnabled && locState.running -> palette.success
                                builtinEnabled -> palette.primary
                                else -> palette.textFaint
                            },
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "启用内置逆向与系统能力",
                        color = palette.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            !binaryAvailable -> "当前设备架构不支持（仅支持 arm64-v8a / x86_64）"
                            builtinEnabled && locState.running -> "已就绪 · 已识别 ${tools.size} 个工具，已启用 $enabledTools 个"
                            builtinEnabled -> "正在初始化内置工具…"
                            else -> "已关闭 · 开启后 AI 直接调用，无需启动服务"
                        },
                        color = if (!binaryAvailable) palette.danger else palette.textSub,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MiaoSwitch(
                    checked = builtinEnabled,
                    onCheckedChange = { want ->
                        if (want && !binaryAvailable) {
                            vm.notify("当前设备架构不支持内置工具（仅支持 arm64-v8a / x86_64）")
                        } else {
                            vm.toggleLocAmcp(want)
                        }
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "直接内置于本软件，AI 在对话中按需直接调用；不作为外部 MCP 服务配置。仅当对应分组已开启且权限满足时生效；无权限不可开启。",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
            if (locState.lastError.isNotBlank() && builtinEnabled && !locState.running) {
                Spacer(Modifier.height(4.dp))
                Text(text = "初始化失败：${locState.lastError}", color = palette.danger, fontSize = 10.5.sp, lineHeight = 15.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        // 分组开关 + 所需权限（无权限禁用并提示）
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column {
                LocAmcpCatalog.CATEGORIES.forEachIndexed { index, cat ->
                    if (index > 0) SettingsDivider()
                    val access = BuiltinPermissions.accessFor(cat, snapshot)
                    val catTools = tools.filter { LocAmcpCatalog.categoryOf(it.name) == cat }
                    val catEnabled = access.granted && catTools.isNotEmpty() && catTools.all { it.enabled }
                    Column(modifier = Modifier.padding(vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "$cat · ${catTools.size} 个",
                                        color = palette.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    SettingsStatusPill(
                                        text = if (!detected) "检测中" else if (access.granted) "权限已满足" else "权限不足",
                                        active = detected && access.granted,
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
                                    fontSize = 10.5.sp,
                                    lineHeight = 15.sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "所需权限：${access.required}",
                                    color = if (access.granted) palette.textSub else palette.danger,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                )
                                if (detected && !access.granted) {
                                    Text(
                                        text = access.missingHint,
                                        color = palette.danger,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.alpha(if (detected && access.granted) 1f else 0.42f)) {
                                MiaoSwitch(
                                    checked = catEnabled,
                                    onCheckedChange = { want ->
                                        if (want && !access.granted) {
                                            vm.notify(if (!detected) "正在检测权限，请稍候" else access.missingHint)
                                        } else {
                                            vm.setLocAmcpCategoryEnabled(cat, want)
                                        }
                                    },
                                )
                            }
                        }
                        if (detected && !access.granted) {
                            Spacer(Modifier.height(5.dp))
                            PillChip(
                                text = when (access.grantTarget) {
                                    "files" -> "去开启所有文件访问权限"
                                    "system" -> "去授权 Root / Shizuku"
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
        Spacer(Modifier.height(16.dp))

        // —— 6. AI 可用的手机控制工具 ——
        SettingsGroupLabel("AI 可用的手机控制工具")
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            val phoneTools = listOf(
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
                phoneTools.forEach { (name, desc) ->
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
