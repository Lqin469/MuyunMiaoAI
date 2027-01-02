package com.muyun.miao.ui

import android.Manifest
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.BuiltinPermissionSnapshot
import com.muyun.miao.core.dev.BuiltinPermissions
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.ShizukuSupport
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoBackground
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * 新用户首次启动权限申请页（v0.1.55）：
 * - 右上角「跳过」随时跳过并记住不再弹出；
 * - 权限状态均为真实探测（通知 / 所有文件访问 / 无障碍已连接 / root / Shizuku 已授权）；
 * - 每一项都可直接在本页发起系统授权（通知弹窗、所有文件访问页、无障碍服务页、Shizuku 应用内授权弹窗、su 探测）。
 */
@Composable
fun PermissionOnboardingScreen(vm: MiaoViewModel) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var snapshot by remember { mutableStateOf(BuiltinPermissionSnapshot()) }
    var detected by remember { mutableStateOf(false) }
    var notificationGranted by remember { mutableStateOf(checkNotification(context)) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationGranted = granted || checkNotification(context)
        refresh++
    }
    val shizukuListener = remember {
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == ShizukuSupport.REQUEST_CODE) {
                vm.notify(if (grantResult == PackageManager.PERMISSION_GRANTED) "Shizuku 已授权" else "Shizuku 授权被拒绝，可再次点「授权」重试")
                refresh++
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        ShizukuSupport.addPermissionListener(shizukuListener, mainHandler)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ShizukuSupport.removePermissionListener(shizukuListener)
        }
    }

    LaunchedEffect(refresh) {
        val snap = withContext(Dispatchers.IO) {
            // 每次回到页面都重新真实探测 su / Shizuku / 无障碍连接状态
            PhoneControl.invalidateRootCache()
            BuiltinPermissions.snapshot(context, detectRoot = true)
        }
        snapshot = snap
        notificationGranted = checkNotification(context)
        detected = true
    }

    fun finish(skip: Boolean) {
        // 避免与主页的旧「创建工作区」权限提示重复弹出
        runCatching {
            context.getSharedPreferences("miao_ui", Context.MODE_PRIVATE)
                .edit().putBoolean("workspace_storage_prompted", true).apply()
        }
        if (skip) vm.notify("已跳过，稍后可在「设置 → 设备控制与权限」授权")
        vm.completePermissionOnboarding()
    }

    fun openAllFiles() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
                )
            } else {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
        }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
            vm.notify("请在系统设置中为沐云杪AI开启「所有文件访问权限」")
        }
    }

    fun openAccessibility() {
        // v0.6.0：统一安全跳转（详情页→无障碍列表→系统设置首页逐级回退，带 NEW_TASK），失败不再静默无响应
        val opened = com.muyun.miao.core.util.AccessibilitySettingsNavigator.open(context)
        if (opened) {
            vm.notify("请在无障碍列表中找到「沐云杪AI」并开启，返回后自动检测连接状态")
        } else {
            vm.notify("无法打开系统无障碍设置，请手动进入：系统设置 → 无障碍 → 已下载的服务 → 沐云杪AI 开启")
        }
    }

    fun requestShizuku() {
        scope.launch {
            val (installed, ready, granted) = withContext(Dispatchers.IO) {
                Triple(
                    PhoneControl.isShizukuInstalled(context),
                    ShizukuSupport.isReady(),
                    ShizukuSupport.hasPermission(),
                )
            }
            when {
                granted -> {
                    vm.notify("Shizuku 已授权")
                    refresh++
                }
                !installed -> {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    vm.notify("未检测到 Shizuku：已打开下载页，安装并启动服务后返回点「授权」")
                }
                !ready -> vm.notify("Shizuku 服务未运行：请先启动 Shizuku 服务后返回点「授权」")
                ShizukuSupport.shouldShowRationale() ->
                    vm.notify("Shizuku 权限已被拒绝且不再询问：请在 Shizuku 应用内重置本应用权限后再试")
                else -> {
                    val asked = ShizukuSupport.requestPermission()
                    vm.notify(if (asked) "已弹出 Shizuku 授权请求，请点「允许」" else "无法发起 Shizuku 授权，请确认服务已启动")
                }
            }
        }
    }

    fun probeRoot() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                PhoneControl.invalidateRootCache()
                PhoneControl.hasRoot()
            }
            vm.notify(if (ok) "root 已授权（su 探测成功）" else "未检测到 root 权限（无 su 或未授权）")
            refresh++
        }
    }

    MiaoBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                // 顶部：右上角「跳过」
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .pressable(onClick = { finish(skip = true) }, shape = RoundedCornerShape(999.dp), scaleDown = 0.93f)
                            .background(palette.surface.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text("跳过", color = palette.textSub, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "开启所需权限",
                    color = palette.text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "沐云杪AI 需要以下权限来操作手机、读写文件与执行系统命令；全部权限仅在发起对应操作时使用，可随时跳过并在「设置 → 设备控制与权限」中管理。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(16.dp))

                // 权限总览进度
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = 3.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val ready = listOf(
                        notificationGranted,
                        snapshot.allFiles,
                        snapshot.accessibility,
                        snapshot.root || snapshot.shizuku,
                    ).count { it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("授权进度", color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (!detected) "正在真实检测权限状态…" else "已就绪 $ready / 4 项 · 无障碍连接与 root/Shizuku 均为实时探测",
                                color = if (ready >= 4) palette.success else palette.textSub,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        PillChip(text = "重新检测", selected = false, onClick = { refresh++ })
                    }
                }
                Spacer(Modifier.height(12.dp))

                // 1. 通知
                OnboardingPermissionCard(
                    title = "通知权限",
                    desc = "任务完成、出错或需要确认时在后台通知你；不影响 AI 对话与工具调用。",
                    statusText = if (notificationGranted) "已开启" else "未开启（可选）",
                    granted = notificationGranted,
                    actionText = if (notificationGranted) "已开启" else "开启通知",
                    actionEnabled = !notificationGranted,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))

                // 2. 所有文件访问权限
                OnboardingPermissionCard(
                    title = "所有文件访问权限",
                    desc = "用于 Mychangwu 工作区、共享存储文件读写/编辑/搜索，以及读取并逆向分析 APK。",
                    statusText = if (snapshot.allFiles) "已授权" else "未授权",
                    granted = snapshot.allFiles,
                    actionText = if (snapshot.allFiles) "已授权" else "去授权",
                    actionEnabled = detected && !snapshot.allFiles,
                    onClick = { openAllFiles() },
                )
                Spacer(Modifier.height(10.dp))

                // 3. 无障碍服务
                OnboardingPermissionCard(
                    title = "无障碍服务",
                    desc = "原生设备自动化：读取界面、点击/输入、打开应用并按联系人发消息（无需 root）。",
                    statusText = when {
                        snapshot.accessibility -> "已开启并已连接"
                        snapshot.accessibilityEnabled -> "系统已开启但服务未连接：请关闭后重新开启"
                        else -> "未开启"
                    },
                    granted = snapshot.accessibility,
                    actionText = if (snapshot.accessibility) "已就绪" else "去开启",
                    // v0.6.0：不依赖 root/Shizuku 探测完成，任何时候点击都能跳转系统无障碍设置页（避免检测期间点击无响应）
                    actionEnabled = !snapshot.accessibility,
                    onClick = { openAccessibility() },
                )
                Spacer(Modifier.height(10.dp))

                // 4. root / Shizuku 系统命令
                val shellGranted = snapshot.root || snapshot.shizuku
                OnboardingPermissionCard(
                    title = "root / Shizuku（系统命令）",
                    desc = "用于设备控制里的系统 Shell 命令。自动模式：检测到 root 优先用 root，否则用 Shizuku。",
                    statusText = when {
                        snapshot.root -> "root 已授权（优先使用）"
                        snapshot.shizuku -> "Shizuku 已授权"
                        !detected -> "检测中…"
                        snapshot.shizukuInstalled && !snapshot.shizukuReady -> "Shizuku 已安装但服务未运行"
                        snapshot.shizukuInstalled -> "Shizuku 待授权"
                        else -> "未检测到 root / Shizuku（可选）"
                    },
                    granted = shellGranted,
                    actionText = if (shellGranted) "已就绪" else if (snapshot.shizukuInstalled) "授权 Shizuku" else "检测 root",
                    actionEnabled = detected && !shellGranted,
                    onClick = { if (snapshot.shizukuInstalled) requestShizuku() else probeRoot() },
                    secondaryAction = if (!shellGranted && !snapshot.shizukuInstalled) {
                        { probeRoot() }
                    } else null,
                    secondaryText = "检测 root",
                )
                Spacer(Modifier.height(22.dp))

                // 底部按钮
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = { finish(skip = false) }, shape = RoundedCornerShape(18.dp), scaleDown = 0.97f)
                        .background(palette.primary, RoundedCornerShape(18.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (detected) "完成，进入沐云杪AI" else "进入沐云杪AI",
                        color = palette.onPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "未授权的功能在调用时会给出明确提示，不会伪造执行结果；之后可在「设置 → 设备控制与权限」随时授权。",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun OnboardingPermissionCard(
    title: String,
    desc: String,
    statusText: String,
    granted: Boolean,
    actionText: String,
    actionEnabled: Boolean,
    onClick: () -> Unit,
    secondaryAction: (() -> Unit)? = null,
    secondaryText: String = "",
) {
    val palette = MiaoColors.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = 4.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (granted) palette.success else palette.textFaint),
                )
                Spacer(Modifier.width(8.dp))
                Text(title, color = palette.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    text = statusText,
                    color = if (granted) palette.success else palette.textSub,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(desc, color = palette.textSub, fontSize = 11.5.sp, lineHeight = 16.5.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillChip(text = actionText, selected = actionEnabled, onClick = { if (actionEnabled) onClick() })
                if (secondaryAction != null && secondaryText.isNotBlank()) {
                    PillChip(text = secondaryText, selected = false, onClick = secondaryAction)
                }
                if (granted) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private fun checkNotification(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 33) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
