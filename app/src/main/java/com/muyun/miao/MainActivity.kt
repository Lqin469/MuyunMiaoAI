package com.muyun.miao

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.util.FileLogger
import com.muyun.miao.core.device.FeatureServices
import com.muyun.miao.core.device.MiaoNotificationCenter
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.device.antburnin.applyAntiBurnMode
import com.muyun.miao.core.device.overlay.AgentOverlayService
import com.muyun.miao.core.model.ChatFolder
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.ui.EmptyHint
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoBackground
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoTheme
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.pressableLong
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.AllFeaturesScreen
import com.muyun.miao.ui.BackgroundTasksScreen
import com.muyun.miao.ui.BrowserScreen
import com.muyun.miao.ui.ChatScreen
import com.muyun.miao.ui.PermissionOnboardingScreen
import com.muyun.miao.ui.SheetDimState
import com.muyun.miao.ui.ConversationModelSheet
import com.muyun.miao.ui.EditorScreen
import com.muyun.miao.ui.HomeScreen
import com.muyun.miao.ui.SubAgentScreen
import com.muyun.miao.ui.TavernScreen
import com.muyun.miao.ui.TerminalScreen
import com.muyun.miao.ui.MemoryScreen
import com.muyun.miao.ui.NotesScreen
import com.muyun.miao.ui.Screen
import com.muyun.miao.ui.TodosScreen
import com.muyun.miao.ui.WorkspaceScreen
import com.muyun.miao.ui.manual.ManualScreen
import com.muyun.miao.ui.relativeTime
import com.muyun.miao.ui.settings.SettingsAboutScreen
import com.muyun.miao.ui.settings.SettingsAiScreen
import com.muyun.miao.ui.settings.SettingsAntiBurnScreen
import com.muyun.miao.ui.settings.SettingsAppearanceScreen
import com.muyun.miao.ui.settings.SettingsConversationScreen
import com.muyun.miao.ui.settings.SettingsDataScreen
import com.muyun.miao.ui.settings.SettingsEnvScreen
import com.muyun.miao.ui.settings.SettingsLocalModelScreen
import com.muyun.miao.ui.settings.SettingsMcpEditScreen
import com.muyun.miao.ui.settings.SettingsMcpScreen
import com.muyun.miao.ui.settings.SettingsModelEditScreen
import com.muyun.miao.ui.settings.SettingsSkillEditScreen
import com.muyun.miao.ui.settings.SettingsSkillsScreen
import com.muyun.miao.ui.settings.SettingsNotificationsScreen
import com.muyun.miao.ui.settings.SettingsOverlayScreen
import com.muyun.miao.ui.settings.SettingsPhoneControlScreen
import com.muyun.miao.ui.settings.SettingsProviderDetailScreen
import com.muyun.miao.ui.settings.SettingsProviderEditScreen
import com.muyun.miao.ui.settings.SettingsScreen
import com.muyun.miao.ui.settings.RunLogScreen
import com.muyun.miao.ui.settings.SettingsUsageScreen
import com.muyun.miao.ui.settings.SettingsBackupScreen
import com.muyun.miao.ui.settings.FileScanScreen
import com.muyun.miao.core.net.WebcatManager
import com.muyun.miao.ui.WebcatDialogHost
import com.muyun.miao.ui.workbench.WorkbenchPanel
import com.muyun.miao.ui.manual.SpotlightTour
import com.muyun.miao.ui.manual.SpotlightTourOverlay
import com.muyun.miao.ui.manual.tourAnchor
import com.muyun.miao.core.model.EngineMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 悬浮窗「打开会话」跳转桥：AgentOverlayService 发 extra → MainActivity 写入 → Compose 消费（Aiqyll AppNavigationRequests 等价实现）。 */
object MiaoOverlayNav {
    val openSessionId = MutableStateFlow<Long?>(null)
}

/** 应用入口：持有全局 ViewModel 的默认工厂（不引入 DI 框架）。 */
class MiaoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 手动单例容器（承接 Aiqyll 的 Hilt @Singleton：防烧屏 / 悬浮窗依赖）
        MiaoServices.init(this)
        // v0.1.69：webcat 云控冷启动（本机使用统计 + 后台拉配置/上报/弹窗，静默失败不阻塞）
        runCatching { WebcatManager.coldStart(this) }
        // v0.1.62：日志滚动落盘（filesDir/logs/miao.log，便于问题回溯）
        runCatching { com.muyun.miao.core.util.FileLogger.init(this) }
        // 通知渠道（完成 / 错误 / 后台服务 / 防烧屏 / 悬浮窗）
        runCatching { MiaoNotificationCenter.ensureChannels(this) }
        // 启动即加载 APK 内置模型元数据，避免首屏保存/选择模型时识别不到 1M/384K 而回退 128K/8K
        runCatching { com.muyun.miao.core.ai.ModelMetadataCatalog.ensureLoaded(this) }
        // 安装后首次启动自动生成 /storage/emulated/0/Mychangwu 及分类目录（无权限时回退应用专属目录）
        val app = this
        Thread {
            runCatching { DevWorkspace.ensureRoot(app) }
            // 统一开发数据管理位置（MuyunData）：环境/软件/数据/模型/配置（Mychangwu 仅存产物）
            runCatching {
                val wsRoot = DevWorkspace.resolveRoot(app).first
                val dataRoot = com.muyun.miao.core.dev.DataWorkspace.ensureRoot(app).first
                // 迁移旧版放在 Mychangwu/环境 的环境与工具目录到 MuyunData/环境
                val oldEnv = java.io.File(wsRoot, com.muyun.miao.core.dev.DataWorkspace.ENV_DIR)
                val newEnv = java.io.File(dataRoot, com.muyun.miao.core.dev.DataWorkspace.ENV_DIR)
                if (oldEnv.isDirectory && (oldEnv.listFiles()?.isNotEmpty() == true) && (newEnv.listFiles()?.isEmpty() != false)) {
                    if (!oldEnv.renameTo(newEnv)) {
                        oldEnv.copyRecursively(newEnv, overwrite = false)
                        oldEnv.deleteRecursively()
                    }
                }
            }
        }.start()
    }

    companion object {
        /** App 是否在前台（通知只在后台时发送，前台由灵动岛/应用内展示）。 */
        @Volatile
        var isForeground: Boolean = false
    }
}

class MainActivity : ComponentActivity() {
    /** 记录前台使用时长用（使用统计 · 每日应用使用时间）。 */
    private var appVm: MiaoViewModel? = null
    private var appResumeAt = 0L

    override fun onResume() {
        super.onResume()
        MiaoApp.isForeground = true
        appResumeAt = System.currentTimeMillis()
        runCatching { WebcatManager.onForeground() }
        // 回到应用时同步后台运行服务（授权后自动生效）
        runCatching {
            appVm?.let { vm -> FeatureServices.sync(this, vm.ui.value.features) }
        }
        // 从系统设置授权返回后补启防烧屏服务（Aiqyll 移植）
        lifecycleScope.launch {
            runCatching {
                val mode = MiaoServices.antiBurnInSettings.modeFlow.first()
                if (mode != AntiBurnInSettingsRepository.MODE_OFF) applyAntiBurnMode(this@MainActivity, mode)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOverlayIntent(intent)
    }

    /** 悬浮窗「打开会话」：带会话 id 时写入跳转桥（消费后立刻摘掉，避免 Activity 重建时重复跳转）。 */
    private fun consumeOverlayIntent(intent: Intent?) {
        val sid = intent?.getStringExtra(AgentOverlayService.EXTRA_OPEN_SESSION_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        intent.removeExtra(AgentOverlayService.EXTRA_OPEN_SESSION_ID)
        MiaoOverlayNav.openSessionId.value = sid.toLongOrNull()
    }

    override fun onPause() {
        super.onPause()
        MiaoApp.isForeground = false
        flushAppUsage()
        // v0.1.78：退到后台立即落盘进行中的回复（思考/正文/工具行），避免随后被系统回收导致内容丢失
        runCatching { appVm?.flushStreamingConversations() }
        runCatching { WebcatManager.onBackground(this) }
    }

    /** 把上次累计点以来的前台时长记入当天应用使用时间。 */
    private fun flushAppUsage() {
        val vm = appVm ?: return
        if (appResumeAt <= 0L) return
        val now = System.currentTimeMillis()
        val delta = now - appResumeAt
        appResumeAt = now
        if (delta > 0L) vm.addAppUsage(delta)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        // 悬浮窗「打开会话」（冷启动）
        consumeOverlayIntent(intent)
        // 防烧屏模式变化立即启停服务：始终模式无需再次手动切换；关闭模式立即停止（Aiqyll 移植）
        lifecycleScope.launch {
            MiaoServices.antiBurnInSettings.modeFlow.collect { mode ->
                applyAntiBurnMode(this@MainActivity, mode)
            }
        }
        setContent {
            val vm: MiaoViewModel = viewModel()
            appVm = vm
            val state by vm.ui.collectAsState()
            // 前台每 20 秒落一次使用时长，避免长时间停留或异常退出丢数据
            androidx.compose.runtime.LaunchedEffect(Unit) {
                while (isActive) {
                    delay(20_000L)
                    flushAppUsage()
                }
            }
            MiaoTheme(
                themeId = state.themeId,
                themeMode = state.themeMode,
                customColor = state.customThemeColor,
                wallpaper = state.wallpaper,
                imageTheme = state.imageTheme,
                customColors = state.customThemeColors,
            ) {
                ApplySystemBars()
                if (state.loaded) {
                    Box(Modifier.fillMaxSize()) {
                        // v0.1.55：全新安装首次启动显示权限申请页（右上角可跳过）
                        if (state.showPermissionOnboarding) {
                            PermissionOnboardingScreen(vm = vm)
                        } else {
                            MiaoRoot(vm, state)
                        }
                        // v0.1.62：工具确认卡片（pendingApproval）与移动数据安装确认（showMeteredEnvPrompt）
                        // 已改到 ChatScreen 输入框顶部内联展示，不再使用系统 AlertDialog 弹窗。
                        // v0.1.69：webcat 云控弹窗（更新 / 公告 / 时间通知，串行展示）
                        WebcatDialogHost()
                    }
                } else {
                    MiaoBackground {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "沐云杪",
                                color = MiaoColors.current.primary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 深色模式同步状态栏/导航栏图标明暗（Compose 里的系统栏样式跟随主题实时切换）。 */
@Composable
private fun ApplySystemBars() {
    val view = LocalView.current
    val dark = MiaoColors.current.isDark
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
}

private fun Screen.isTop(): Boolean = this is Screen.Home || this is Screen.Chat

private fun Screen.depth(): Int = when (this) {
    Screen.Home, Screen.Chat -> 0
    Screen.Notes, Screen.Knowledge, Screen.Todos, Screen.Settings, Screen.Workspace,
    Screen.AllFeatures, Screen.Terminal, Screen.Tavern, Screen.SubAgent, Screen.BackgroundTasks -> 1
    is Screen.Browser -> 1
    Screen.Memory, Screen.SettingsAppearance, Screen.SettingsConversation, Screen.SettingsAi,
    Screen.SettingsPhoneControl, Screen.SettingsNotifications, Screen.SettingsAntiBurn,
    Screen.SettingsOverlay, Screen.SettingsEnv, Screen.Manual,
    Screen.SettingsLocalModel, Screen.SettingsSkills, Screen.SettingsMcp,
    Screen.SettingsUsage, Screen.SettingsData, Screen.SettingsAbout, Screen.SettingsBackup, Screen.FileScan, Screen.RunLog -> 2
    is Screen.SettingsSkillEdit, is Screen.SettingsMcpEdit,
    is Screen.SettingsProvider, is Screen.SettingsProviderDetail -> 3
    is Screen.SettingsModelEdit -> 4
    is Screen.Editor -> 2
}

/** 上次页面 key（Editor 不单独记忆，回退到其父级）。 */
private fun routeKey(screen: Screen): String = when (screen) {
    Screen.Home -> "home"
    Screen.Chat -> "chat"
    Screen.Notes -> "notes"
    Screen.Knowledge -> "knowledge"
    Screen.Todos -> "todos"
    Screen.Settings -> "settings"
    Screen.Memory -> "memory"
    Screen.Workspace -> "workspace"
    Screen.AllFeatures -> "all_features"
    Screen.Terminal -> "terminal"
    Screen.Tavern -> "tavern"
    Screen.SubAgent -> "subagent"
    Screen.BackgroundTasks -> "background_tasks"
    is Screen.Browser -> "browser"
    Screen.SettingsPhoneControl -> "settings_phone_control"
    Screen.SettingsNotifications -> "settings_notifications"
    Screen.SettingsAntiBurn -> "settings_anti_burn"
    Screen.SettingsOverlay -> "settings_overlay"
    Screen.SettingsEnv -> "settings_env"
    Screen.Manual -> "manual"
    Screen.SettingsAppearance -> "settings_appearance"
    Screen.SettingsConversation -> "settings_conversation"
    Screen.SettingsAi -> "settings_ai"
    Screen.SettingsLocalModel -> "settings_local_model"
    Screen.SettingsSkills -> "settings_skills"
    is Screen.SettingsSkillEdit -> "settings_skills"
    Screen.SettingsMcp -> "settings_mcp"
    is Screen.SettingsMcpEdit -> "settings_mcp"
    is Screen.SettingsProvider -> "settings_ai"
    is Screen.SettingsProviderDetail -> "settings_ai"
    is Screen.SettingsModelEdit -> "settings_ai"
    Screen.SettingsUsage -> "settings_usage"
    Screen.SettingsData -> "settings_data"
    Screen.SettingsAbout -> "settings_about"
    Screen.SettingsBackup -> "settings_backup"
    Screen.FileScan -> "file_scan"
    Screen.RunLog -> "run_log"
    is Screen.Editor -> "chat"
}

/** 设置中心子页路由（用于恢复上次页面）。 */
private fun settingsChildFor(key: String): Screen? = when (key) {
    "settings_appearance" -> Screen.SettingsAppearance
    "settings_conversation" -> Screen.SettingsConversation
    "settings_ai" -> Screen.SettingsAi
    "settings_phone_control" -> Screen.SettingsPhoneControl
    "settings_notifications" -> Screen.SettingsNotifications
    "settings_anti_burn" -> Screen.SettingsAntiBurn
    "settings_overlay" -> Screen.SettingsOverlay
    "settings_env" -> Screen.SettingsEnv
    "settings_locamcp" -> Screen.SettingsPhoneControl
    "manual" -> Screen.Manual
    "settings_generation", "settings_local_model" -> Screen.SettingsLocalModel
    "settings_skills" -> Screen.SettingsSkills
    "settings_mcp" -> Screen.SettingsMcp
    "settings_usage" -> Screen.SettingsUsage
    "settings_data" -> Screen.SettingsData
    "settings_about" -> Screen.SettingsAbout
    "settings_backup" -> Screen.SettingsBackup
    "file_scan" -> Screen.FileScan
    "run_log" -> Screen.RunLog
    else -> null
}

/** 根据上次退出前的页面恢复入口（首次默认 AI 对话）。 */
private fun buildInitialStack(state: MiaoUiState): List<Screen> {
    val top = if (state.lastMode == "home") Screen.Home else Screen.Chat
    val settingsChild = settingsChildFor(state.lastScreen)
    if (settingsChild != null) {
        return listOf(top, Screen.Settings, settingsChild)
    }
    return when (state.lastScreen) {
        "home" -> listOf(Screen.Home)
        "chat" -> listOf(Screen.Chat)
        "notes" -> listOf(top, Screen.Notes)
        "knowledge" -> listOf(top, Screen.Knowledge)
        "todos" -> listOf(top, Screen.Todos)
        "settings" -> listOf(top, Screen.Settings)
        "memory" -> listOf(top, Screen.Memory)
        "workspace" -> listOf(top, Screen.Workspace)
        "all_features" -> listOf(top, Screen.AllFeatures)
        "terminal" -> listOf(top, Screen.Terminal)
        "tavern" -> listOf(top, Screen.Tavern)
        "subagent" -> listOf(top, Screen.SubAgent)
        "background_tasks" -> listOf(top, Screen.BackgroundTasks)
        "browser" -> listOf(top, Screen.Browser(""))
        "settings_phone_control" -> listOf(top, Screen.Settings, Screen.SettingsPhoneControl)
        "settings_notifications" -> listOf(top, Screen.Settings, Screen.SettingsNotifications)
        "settings_anti_burn" -> listOf(top, Screen.Settings, Screen.SettingsAntiBurn)
        "settings_overlay" -> listOf(top, Screen.Settings, Screen.SettingsOverlay)
        "settings_env" -> listOf(top, Screen.Settings, Screen.SettingsEnv)
        "settings_locamcp" -> listOf(top, Screen.Settings, Screen.SettingsPhoneControl)
        "manual" -> listOf(top, Screen.Manual)
        else -> listOf(Screen.Chat)
    }
}

@Composable
private fun MiaoRoot(vm: MiaoViewModel, state: MiaoUiState) {
    // 恢复上次退出前的页面；首次使用默认 AI 对话页
    val stack = remember {
        mutableStateListOf<Screen>().apply { addAll(buildInitialStack(state)) }
    }
    val current = stack.last()
    // v0.1.72：功能教学引导（聚光灯 + 操作封锁 + 跳过）状态与返回栈备份
    val tourStep by SpotlightTour.step.collectAsState()
    var tourStackBackup by remember { mutableStateOf<List<Screen>?>(null) }
    var drawerOpen by remember { mutableStateOf(false) }
    var workbenchOpen by remember { mutableStateOf(false) }
    var workbenchFullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(tourStep) {
        val idx = tourStep
        if (idx == null) {
            // 引导结束：恢复进入引导前的页面栈与面板状态
            drawerOpen = false
            workbenchOpen = false
            workbenchFullscreen = false
            val backup = tourStackBackup
            if (backup != null) {
                stack.clear()
                stack.addAll(backup)
                tourStackBackup = null
            }
            return@LaunchedEffect
        }
        if (tourStackBackup == null) tourStackBackup = stack.toList()
        val step = SpotlightTour.steps.getOrNull(idx) ?: return@LaunchedEffect
        FileLogger.i("Tour", "进入第 ${idx + 1}/${SpotlightTour.steps.size} 步 ${step.id}（${step.title}）")
        // 该功能位于抽屉/开发工作台内时自动展开对应面板，下一步自动收起
        drawerOpen = step.openDrawer
        workbenchOpen = step.openWorkbench
        if (!step.openWorkbench) workbenchFullscreen = false
        val target = step.screen ?: return@LaunchedEffect
        val nextStack = when (target) {
            Screen.Home, Screen.Chat, Screen.Manual, Screen.Settings -> listOf(target)
            is Screen.Browser -> listOf(target)
            Screen.SettingsAppearance, Screen.SettingsConversation, Screen.SettingsAi,
            Screen.SettingsLocalModel, Screen.SettingsSkills, Screen.SettingsMcp,
            Screen.SettingsUsage, Screen.SettingsData, Screen.SettingsAbout,
            Screen.SettingsBackup, Screen.FileScan, Screen.SettingsEnv,
            Screen.SettingsPhoneControl, Screen.SettingsNotifications,
            Screen.SettingsAntiBurn, Screen.SettingsOverlay, Screen.RunLog -> listOf(Screen.Settings, target)
            else -> listOf(Screen.Chat, target)
        }
        stack.clear()
        stack.addAll(nextStack)
    }
    // 会话长按菜单 / 重命名 / 删除确认（参考 Aiqyll 抽屉会话操作）
    var actionConv by remember { mutableStateOf<Conversation?>(null) }
    var lastActionConv by remember { mutableStateOf<Conversation?>(null) }
    var renameConv by remember { mutableStateOf<Conversation?>(null) }
    var deleteConv by remember { mutableStateOf<Conversation?>(null) }
    // 多选 / 移动文件夹 / 绑定目录（参考 Aiqyll 抽屉批量操作）
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var moveIds by remember { mutableStateOf<Set<Long>?>(null) }
    var bindConv by remember { mutableStateOf<Conversation?>(null) }
    var batchDeleteIds by remember { mutableStateOf<Set<Long>?>(null) }
    // 点击顶栏云端胶囊打开的「当前会话模型」底部弹层
    var modelSheetOpen by remember { mutableStateOf(false) }
    // 首次启动引导授予「所有文件访问权限」，用于在 /storage/emulated/0/Mychangwu 创建工作区
    val promptContext = LocalContext.current
    val promptPrefs = remember { promptContext.getSharedPreferences("miao_ui", Context.MODE_PRIVATE) }
    var showStoragePrompt by remember {
        mutableStateOf(
            !promptPrefs.getBoolean("workspace_storage_prompted", false) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                !Environment.isExternalStorageManager(),
        )
    }
    LaunchedEffect(drawerOpen) {
        if (!drawerOpen) {
            selecting = false
            selectedIds = emptySet()
        }
    }

    fun push(screen: Screen) {
        if (stack.last() != screen) stack.add(screen)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun selectTop(screen: Screen) {
        vm.rememberMode(if (screen is Screen.Home) "home" else "chat")
        if (stack.size == 1 && stack.last() == screen) return
        stack.clear()
        stack.add(screen)
    }

    fun goFromDrawer(target: Screen) {
        drawerOpen = false
        when (target) {
            Screen.Home, Screen.Chat -> selectTop(target)
            else -> push(target)
        }
    }

    // AI 通过 browse 请求打开网页（兼容旧版 phone_open_url 已移除）：消费 pendingBrowserUrl 并跳转内置浏览器
    LaunchedEffect(state.pendingBrowserUrl) {
        val url = state.pendingBrowserUrl
        if (url != null) {
            if (stack.last() != Screen.Browser(url)) push(Screen.Browser(url))
            vm.consumePendingBrowserUrl()
        }
    }

    // 悬浮窗气泡「打开会话」：跳到任务所属会话（Aiqyll EXTRA_OPEN_SESSION_ID 语义）
    val pendingOverlaySession by MiaoOverlayNav.openSessionId.collectAsState()
    LaunchedEffect(pendingOverlaySession) {
        val sid = pendingOverlaySession ?: return@LaunchedEffect
        MiaoOverlayNav.openSessionId.value = null
        if (state.conversations.any { it.id == sid }) {
            vm.switchConversation(sid)
            selectTop(Screen.Chat)
        }
    }

    BackHandler(enabled = drawerOpen) { drawerOpen = false }
    BackHandler(enabled = drawerOpen && selecting) {
        selecting = false
        selectedIds = emptySet()
    }
    BackHandler(enabled = !drawerOpen && stack.size > 1) { back() }
    BackHandler(enabled = actionConv != null) { actionConv = null }
    // 最后注册优先：模型弹层/开发工作台打开时返回键先收起，不退出页面；开发直显全屏时先退出全屏
    BackHandler(enabled = modelSheetOpen) { modelSheetOpen = false }
    BackHandler(enabled = workbenchOpen) {
        if (workbenchFullscreen) {
            workbenchFullscreen = false
        } else {
            workbenchOpen = false
        }
    }
    // v0.1.70：防误触返回手机桌面——主页/对话页根层级返回需在 2 秒内连按两次才退出，首次轻提示
    var lastBackAt by remember { mutableStateOf(0L) }
    BackHandler(
        enabled = stack.size <= 1 && !drawerOpen && !workbenchOpen && !modelSheetOpen &&
            actionConv == null && renameConv == null && deleteConv == null &&
            moveIds == null && bindConv == null && batchDeleteIds == null && !selecting,
    ) {
        val now = System.currentTimeMillis()
        if (lastBackAt > 0L && now - lastBackAt <= 2000L) {
            lastBackAt = 0L
            (promptContext as? android.app.Activity)?.finish()
        } else {
            lastBackAt = now
            Toast.makeText(promptContext, "再按一次返回桌面", Toast.LENGTH_SHORT).show()
        }
    }
    // v0.1.72：聚光灯引导期间封锁返回键（操作封锁；只能点「跳过」或走完引导）
    BackHandler(enabled = tourStep != null) { }

    // 每次页面变化都记住（编辑页记到其父级），下次启动直接回到该页
    LaunchedEffect(current) {
        val persistScreen = if (current is Screen.Editor) {
            stack.getOrNull(stack.lastIndex - 1) ?: Screen.Chat
        } else {
            current
        }
        vm.rememberScreen(routeKey(persistScreen))
    }

    MiaoBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // v0.1.69：主页任意位置左右横滑拉出侧栏（左→右：抽屉；右→左：开发工作台）
                // 阈值 48dp；纵向滚动 / 横向滚动等子组件消费事件后自动取消，不影响点击与输入
                .then(
                    if (!drawerOpen && !workbenchOpen && tourStep == null) {
                        Modifier.pointerInput(Unit) {
                            var total = 0f
                            var fired = false
                            val threshold = 48.dp.toPx()
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f; fired = false },
                                onDragEnd = { total = 0f; fired = false },
                                onDragCancel = { total = 0f; fired = false },
                            ) { change, dragAmount ->
                                if (fired) return@detectHorizontalDragGestures
                                total += dragAmount
                                if (total >= threshold) {
                                    fired = true
                                    change.consume()
                                    drawerOpen = true
                                } else if (total <= -threshold) {
                                    fired = true
                                    change.consume()
                                    workbenchFullscreen = false
                                    workbenchOpen = true
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            // 页面内容层：录制成 GraphicsLayer，顶部栏区域对它做模糊采样（磨砂透明背景）
            val pageLayer = rememberGraphicsLayer()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        pageLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(pageLayer)
                    },
            ) {
                AnimatedContent(
                    targetState = current,
                    // v0.1.26：状态栏内边距放到页面内容自身，录制层保持与根坐标一致（全屏 0,0 起）。
                    // 原来加在录制层 Box 上，页面层坐标整体下移了状态栏高度，顶部模糊采样时
                    // drawLayer 又从 y=0 绘制，导致顶部栏映出错位的重复画面（镜像/重影）。
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    transitionSpec = {
                        val from = initialState
                        val to = targetState
                        val bothTop = from.isTop() && to.isTop()
                        val forward = if (bothTop) to is Screen.Chat else to.depth() >= from.depth()
                        val enter = when {
                            bothTop -> fadeIn(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Emphasized)) +
                                slideInVertically(tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Emphasized)) { it / 14 } +
                                scaleIn(
                                    animationSpec = tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Emphasized),
                                    initialScale = 0.985f,
                                )
                            forward -> fadeIn(tween(MiaoMotion.QUICK_MS + 40)) +
                                slideInHorizontally(tween(MiaoMotion.PAGE_MS + 40, easing = MiaoMotion.Emphasized)) { it / 4 } +
                                scaleIn(
                                    animationSpec = tween(MiaoMotion.PAGE_MS + 40, easing = MiaoMotion.Emphasized),
                                    initialScale = 0.97f,
                                )
                            else -> fadeIn(tween(MiaoMotion.QUICK_MS + 40)) +
                                slideInHorizontally(tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Emphasized)) { -it / 8 }
                        }
                        val exit = when {
                            bothTop -> fadeOut(tween(MiaoMotion.QUICK_MS))
                            forward -> fadeOut(tween(MiaoMotion.QUICK_MS)) +
                                slideOutHorizontally(tween(MiaoMotion.PAGE_MS)) { -it / 10 } +
                                scaleOut(targetScale = 0.985f)
                            else -> fadeOut(tween(MiaoMotion.QUICK_MS)) +
                                slideOutHorizontally(tween(MiaoMotion.PAGE_MS)) { it / 5 } +
                                scaleOut(targetScale = 0.98f)
                        }
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "miaoPage",
                ) { screen ->
                    when (screen) {
                        Screen.Home -> HomeScreen(
                            state = state,
                            vm = vm,
                            onOpenEditor = { id -> push(Screen.Editor(id)) },
                            onOpenNotes = { push(Screen.Notes) },
                            onOpenTodos = { push(Screen.Todos) },
                            onOpenChat = { selectTop(Screen.Chat) },
                            onOpenWorkspace = { push(Screen.Workspace) },
                        )
                        Screen.Chat -> ChatScreen(
                            state = state,
                            vm = vm,
                            onOpenSettings = { push(Screen.SettingsAi) },
                        )
                        Screen.Notes -> NotesScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpenNote = { id -> push(Screen.Editor(id)) },
                            knowledge = false,
                        )
                        Screen.Knowledge -> NotesScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpenNote = { id -> push(Screen.Editor(id, knowledge = true)) },
                            knowledge = true,
                        )
                        Screen.Todos -> TodosScreen(state = state, vm = vm, onBack = { back() })
                        Screen.Memory -> MemoryScreen(state = state, vm = vm, onBack = { back() })
                        Screen.Workspace -> WorkspaceScreen(state = state, vm = vm, onBack = { back() })
                        Screen.AllFeatures -> AllFeaturesScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpen = { push(it) },
                        )
                        Screen.Terminal -> TerminalScreen(state = state, vm = vm, onBack = { back() })
                        Screen.Tavern -> TavernScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpenChat = { selectTop(Screen.Chat) },
                        )
                        Screen.SubAgent -> SubAgentScreen(state = state, vm = vm, onBack = { back() })
                        Screen.BackgroundTasks -> BackgroundTasksScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpenOverlay = { push(Screen.SettingsOverlay) },
                        )
                        is Screen.Browser -> BrowserScreen(
                            state = state,
                            vm = vm,
                            initialUrl = screen.url,
                            onBack = { back() },
                        )
                        Screen.Settings -> SettingsScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpen = { push(it) },
                        )
                        Screen.SettingsAppearance -> SettingsAppearanceScreen(state, vm, onBack = { back() })
                        Screen.SettingsConversation -> SettingsConversationScreen(state, vm, onBack = { back() })
                        Screen.SettingsAi -> SettingsAiScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onAddProvider = { push(Screen.SettingsProvider(null)) },
                            onOpenProvider = { id -> push(Screen.SettingsProviderDetail(id)) },
                        )
                        Screen.SettingsLocalModel -> SettingsLocalModelScreen(state, vm, onBack = { back() })
                        Screen.SettingsSkills -> SettingsSkillsScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onAdd = { push(Screen.SettingsSkillEdit(null)) },
                            onEdit = { id -> push(Screen.SettingsSkillEdit(id)) },
                        )
                        is Screen.SettingsSkillEdit -> SettingsSkillEditScreen(
                            state = state,
                            vm = vm,
                            skillId = screen.skillId,
                            onBack = { back() },
                        )
                        Screen.SettingsMcp -> SettingsMcpScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onAdd = { push(Screen.SettingsMcpEdit(null)) },
                            onEdit = { id -> push(Screen.SettingsMcpEdit(id)) },
                        )
                        is Screen.SettingsMcpEdit -> SettingsMcpEditScreen(
                            state = state,
                            vm = vm,
                            serverId = screen.serverId,
                            onBack = { back() },
                        )
                        is Screen.SettingsProvider -> SettingsProviderEditScreen(
                            state = state,
                            vm = vm,
                            providerId = screen.providerId,
                            onBack = { back() },
                        )
                        is Screen.SettingsProviderDetail -> SettingsProviderDetailScreen(
                            state = state,
                            vm = vm,
                            providerId = screen.providerId,
                            onBack = { back() },
                            onEdit = { push(Screen.SettingsProvider(screen.providerId)) },
                            onEditModel = { modelId -> push(Screen.SettingsModelEdit(screen.providerId, modelId)) },
                        )
                        is Screen.SettingsModelEdit -> SettingsModelEditScreen(
                            state = state,
                            vm = vm,
                            providerId = screen.providerId,
                            modelId = screen.modelId,
                            onBack = { back() },
                        )
                        Screen.SettingsUsage -> SettingsUsageScreen(state, vm, onBack = { back() })
                        Screen.SettingsPhoneControl -> SettingsPhoneControlScreen(state, vm, onBack = { back() })
                        Screen.SettingsNotifications -> SettingsNotificationsScreen(state, vm, onBack = { back() })
                        Screen.SettingsAntiBurn -> SettingsAntiBurnScreen(state, vm, onBack = { back() })
                        Screen.SettingsOverlay -> SettingsOverlayScreen(state, vm, onBack = { back() })
                        Screen.SettingsEnv -> SettingsEnvScreen(vm = vm, onBack = { back() })
                        Screen.Manual -> ManualScreen(onBack = { back() }, onNavigate = { push(it) })
                        Screen.SettingsData -> SettingsDataScreen(state, vm, onBack = { back() })
                        Screen.SettingsAbout -> SettingsAboutScreen(state, vm, onBack = { back() })
                        Screen.SettingsBackup -> SettingsBackupScreen(onBack = { back() })
                        Screen.FileScan -> FileScanScreen(vm = vm, onBack = { back() })
                        Screen.RunLog -> RunLogScreen(onBack = { back() })
                        is Screen.Editor -> EditorScreen(
                            state = state,
                            vm = vm,
                            noteId = screen.noteId,
                            onBack = { back() },
                            knowledge = screen.knowledge,
                        )
                    }
                }
            }

            // —— 顶部容器：透明磨砂 + 对下方页面内容实时模糊（参考 dsh-Go 顶部胶囊） ——
            if (current.isTop()) {
                val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
                    .asPaddingValues().calculateTopPadding()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                ) {
                    // 顶部栏与状态栏共用同一块一体化渐变+实时模糊背景，颜色完全统一
                    TopBarFrostedBackdrop(
                        layer = pageLayer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp + statusTop),
                    )
                    AppTopBar(
                        state = state,
                        isAi = current is Screen.Chat,
                        onMenu = { drawerOpen = true },
                        onSelectMode = { selectTop(it) },
                        onAiConfig = { modelSheetOpen = true },
                        onToggleEngine = {
                            vm.setEngineMode(
                                if (state.engineMode == EngineMode.CLOUD) EngineMode.LOCAL else EngineMode.CLOUD,
                            )
                        },
                    )
                    // v0.1.28：底部弹窗出现时顶部栏跟随页面一起变暗（遮罩盖在顶栏之上，颜色与页面遮罩一致）
                    val sheetDim by SheetDimState.visible.collectAsState()
                    if (sheetDim) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp + statusTop)
                                .background(Color(0x52101420))
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) { SheetDimState.onDismiss?.invoke() },
                        )
                    }
                }
            }

        }

        // —— 侧边抽屉：全屏遮罩独立一层，点击遮罩任意位置关闭 ——
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val drawerWidth = minOf(maxWidth * 0.84f, 336.dp)
            AnimatedVisibility(
                visible = drawerOpen,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(180)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x52101420))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { drawerOpen = false },
                )
            }
            AnimatedVisibility(
                visible = drawerOpen,
                modifier = Modifier.align(Alignment.TopStart),
                enter = slideInHorizontally(
                    animationSpec = tween(320, easing = MiaoMotion.Emphasized),
                ) { -it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(
                    animationSpec = tween(240, easing = MiaoMotion.Standard),
                ) { -it } + fadeOut(tween(180)),
            ) {
                DrawerPanel(
                    state = state,
                    current = current,
                    modifier = Modifier
                        .width(drawerWidth)
                        .fillMaxHeight(),
                    onClose = { drawerOpen = false },
                    onNavigate = { goFromDrawer(it) },
                    onNewChat = {
                        drawerOpen = false
                        vm.newConversation()
                        selectTop(Screen.Chat)
                    },
                    onOpenSettings = { goFromDrawer(Screen.Settings) },
                    onOpenMemory = {
                        drawerOpen = false
                        push(Screen.Memory)
                    },
                    onSwitchConversation = { id ->
                        drawerOpen = false
                        vm.switchConversation(id)
                        selectTop(Screen.Chat)
                    },
                    onDeleteConversation = { id -> vm.deleteConversation(id) },
                    onLongPressConversation = {
                        lastActionConv = it
                        actionConv = it
                    },
                    onClearAll = {
                        drawerOpen = false
                        vm.clearAllConversations()
                    },
                    selecting = selecting,
                    selectedIds = selectedIds,
                    onToggleSelect = { id ->
                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                    },
                    onSetSelection = { ids -> selectedIds = ids },
                    onExitSelection = {
                        selecting = false
                        selectedIds = emptySet()
                    },
                    onRequestMoveSelected = { if (selectedIds.isNotEmpty()) moveIds = selectedIds },
                    onRequestDeleteSelected = { if (selectedIds.isNotEmpty()) batchDeleteIds = selectedIds },
                    onCreateFolder = { name, project -> vm.createChatFolder(name, project) },
                    onUpdateFolder = { id, name, project -> vm.updateChatFolder(id, name, project) },
                    onDeleteFolder = { id -> vm.deleteChatFolder(id) },
                )
            }
        }

        // —— 当前会话模型选择底部弹层（点击顶栏云端胶囊打开） ——
        AnimatedVisibility(
            visible = modelSheetOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { modelSheetOpen = false },
            )
        }
        AnimatedVisibility(
            visible = modelSheetOpen,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Emphasized)) { it } +
                fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = slideOutVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it } +
                fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            ConversationModelSheet(
                state = state,
                vm = vm,
                onDismiss = { modelSheetOpen = false },
                onOpenApiSettings = { push(Screen.SettingsAi) },
            )
        }

        // —— 会话长按选择菜单（底部弹层，参考 Aiqyll SessionActionSheet） ——
        AnimatedVisibility(
            visible = actionConv != null,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { actionConv = null },
            )
        }
        AnimatedVisibility(
            visible = actionConv != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(MiaoMotion.COLLAPSE_MS, easing = MiaoMotion.Emphasized)) { it }
                + fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = slideOutVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard)) { it }
                + fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            ConversationActionSheet(
                conversation = lastActionConv ?: Conversation(0L),
                onDismiss = { actionConv = null },
                onTogglePin = {
                    actionConv?.let { vm.togglePinConversation(it.id) }
                    actionConv = null
                },
                onRename = {
                    renameConv = actionConv
                    actionConv = null
                },
                onCopy = {
                    actionConv?.let { vm.copyConversationText(it.id) }
                    actionConv = null
                },
                onExport = {
                    actionConv?.let { vm.exportConversation(it.id) }
                    actionConv = null
                },
                onDelete = {
                    deleteConv = actionConv
                    actionConv = null
                },
                onMultiSelect = {
                    actionConv?.let {
                        selecting = true
                        selectedIds = setOf(it.id)
                    }
                    actionConv = null
                },
                onMoveFolder = {
                    actionConv?.let { moveIds = setOf(it.id) }
                    actionConv = null
                },
                onBindDir = {
                    bindConv = actionConv
                    actionConv = null
                },
            )
        }

        // 移动到文件夹（单个/多选共用）
        moveIds?.let { ids ->
            MoveFolderDialog(
                count = ids.size,
                folders = state.folders,
                onDismiss = { moveIds = null },
                onCreateFolder = { name -> vm.createChatFolder(name) },
                onMove = { folderId ->
                    vm.moveConversations(ids, folderId)
                    moveIds = null
                    selecting = false
                    selectedIds = emptySet()
                },
            )
        }
        // 绑定目录
        bindConv?.let { conv ->
            BindDirectoryDialog(
                conversation = conv,
                onDismiss = { bindConv = null },
                onBind = { uri, name -> vm.bindConversationDir(conv.id, uri, name) },
            )
        }
        // 批量删除确认
        batchDeleteIds?.let { ids ->
            AlertDialog(
                onDismissRequest = { batchDeleteIds = null },
                containerColor = MiaoColors.current.surface,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text(
                        text = "删除所选会话",
                        color = MiaoColors.current.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = "确定删除所选 ${ids.size} 个会话吗？删除后这些会话的消息记录不可恢复。",
                        color = MiaoColors.current.textSub,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.deleteConversations(ids)
                        batchDeleteIds = null
                        selecting = false
                        selectedIds = emptySet()
                    }) {
                        Text("删除", color = MiaoColors.current.danger, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { batchDeleteIds = null }) {
                        Text("取消", color = MiaoColors.current.textSub)
                    }
                },
            )
        }

        renameConv?.let { conv ->
            RenameConversationDialog(
                conversation = conv,
                onDismiss = { renameConv = null },
                onConfirm = { title ->
                    vm.renameConversation(conv.id, title)
                    renameConv = null
                },
            )
        }
        deleteConv?.let { conv ->
            DeleteConversationDialog(
                conversation = conv,
                onDismiss = { deleteConv = null },
                onConfirm = {
                    vm.deleteConversation(conv.id)
                    deleteConv = null
                },
            )
        }

        if (showStoragePrompt) {
            val p = MiaoColors.current
            AlertDialog(
                onDismissRequest = {
                    showStoragePrompt = false
                    promptPrefs.edit().putBoolean("workspace_storage_prompted", true).apply()
                },
                containerColor = p.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("开启文件访问权限", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "为了自动创建开发工作区 /storage/emulated/0/Mychangwu，并保存 AI 在沙盒中开发的应用、代码、文档等产物，需要授予「所有文件访问权限」。\n\n暂不开启时，产物会先保存在应用专属目录，之后可在「开发沙盒」页再授权。",
                        color = p.textSub,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showStoragePrompt = false
                        promptPrefs.edit().putBoolean("workspace_storage_prompted", true).apply()
                        runCatching {
                            promptContext.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${promptContext.packageName}"),
                                ),
                            )
                        }.onFailure {
                            runCatching {
                                promptContext.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                            vm.notify("请在系统设置中为沐云杪AI开启文件访问权限")
                        }
                    }) {
                        Text("去开启", color = p.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showStoragePrompt = false
                        promptPrefs.edit().putBoolean("workspace_storage_prompted", true).apply()
                    }) {
                        Text("稍后", color = p.textSub)
                    }
                },
            )
        }

        // —— 右侧「开发工作台」侧边栏（信息 / 直显） ——
        AnimatedVisibility(
            visible = workbenchOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52101420))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { workbenchOpen = false },
            )
        }
        AnimatedVisibility(
            visible = workbenchOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(
                animationSpec = tween(300, easing = MiaoMotion.Emphasized),
            ) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = tween(250, easing = MiaoMotion.Standard),
            ) { it } + fadeOut(tween(160)),
        ) {
            WorkbenchPanel(
                state = state,
                vm = vm,
                onClose = { workbenchOpen = false; workbenchFullscreen = false },
                onOpenChat = {
                    workbenchOpen = false
                    selectTop(Screen.Chat)
                },
                onOpenFiles = {
                    workbenchOpen = false
                    push(Screen.Workspace)
                },
                onOpenSettings = {
                    workbenchOpen = false
                    push(Screen.Settings)
                },
                onOpenManual = {
                    workbenchOpen = false
                    push(Screen.Manual)
                },
                onOpenScan = {
                    workbenchOpen = false
                    workbenchFullscreen = false
                    push(Screen.FileScan)
                },
                onOpenPermissions = {
                    workbenchOpen = false
                    push(Screen.SettingsPhoneControl)
                },
                onOpenModelSheet = {
                    workbenchOpen = false
                    modelSheetOpen = true
                },
                fullscreen = workbenchFullscreen,
                onToggleFullscreen = { workbenchFullscreen = !workbenchFullscreen },
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (workbenchFullscreen) 1f else 0.88f)
                    .widthIn(max = 390.dp),
            )
        }

        // v0.1.72：功能教学聚光灯引导覆盖层（遮罩消费触摸 = 操作封锁，右上角跳过）
        tourStep?.let { idx ->
            SpotlightTourOverlay(
                stepIndex = idx,
                onNext = { SpotlightTour.next() },
                onPrev = { SpotlightTour.prev() },
                onSkip = { SpotlightTour.finish() },
            )
        }

        ToastHost(
            toast = state.toast,
            onConsume = { vm.consumeToast(it) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// ============================================================
// 顶部导航：菜单 + [常规 | AI] 分段 + 右侧 AI 配置/模型/余额
// ============================================================

/**
 * 顶部透明容器背景：优先用 GraphicsLayer + BlurEffect 实时模糊顶部栏背后的页面内容（API 31+），
 * 叠加竖向渐隐磨砂薄纱；低版本仅保留半透明薄纱（透明容器效果一致）。
 */
@Composable
private fun TopBarFrostedBackdrop(
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(
        modifier = modifier.drawBehind {
            if (blurSupported) {
                runCatching {
                    layer.renderEffect = BlurEffect(radiusX = 46f, radiusY = 46f, edgeTreatment = TileMode.Clamp)
                    clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height) {
                        drawLayer(layer)
                    }
                }
                layer.renderEffect = null
            }
            // v0.1.22：顶部栏容器一体化页面底色（与页面背景同色系），向下平滑过渡到透明模糊背景内容
            drawRect(
                brush = Brush.verticalGradient(
                    0f to palette.bgTop.copy(alpha = 0.99f),
                    0.60f to palette.bgTop.copy(alpha = 0.94f),
                    0.84f to palette.bgTop.copy(alpha = 0.46f),
                    1f to palette.bgTop.copy(alpha = 0f),
                ),
            )
        },
    )
}

@Composable
private fun AppTopBar(
    state: MiaoUiState,
    isAi: Boolean,
    onMenu: () -> Unit,
    onSelectMode: (Screen) -> Unit,
    onAiConfig: () -> Unit,
    onToggleEngine: () -> Unit,
) {
    // v0.1.72：顶部栏恢复上一个版本样式（菜单 + [常规 | AI] + 弹性空白 + 云端/本地胶囊），仍去除开发工作台展开按钮
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.tourAnchor("topbar.menu")) {
            GlassIconButton(
                icon = Icons.Rounded.Menu,
                contentDescription = "打开菜单",
                onClick = onMenu,
                size = 42.dp,
            )
        }
        Spacer(Modifier.width(12.dp))
        ModeSwitch(
            isAi = isAi,
            state = state,
            onSelect = onSelectMode,
        )
        Spacer(Modifier.weight(1f))
        CloudLocalSwitch(
            engineMode = state.engineMode,
            onOpenConfig = onAiConfig,
            onLongPress = onToggleEngine,
        )
    }
}

@Composable
private fun ModeSwitch(
    isAi: Boolean,
    state: MiaoUiState,
    onSelect: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    // v0.1.65：AI 旁改为对话进行中显示已使用小时数（累计使用时长 + 当前任务实时时长）
    // v0.1.66：对话结束后保留 3 秒再收缩回「AI」，宽度平滑过渡
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var showHours by remember { mutableStateOf(state.streaming) }
    var shownHours by remember { mutableStateOf(0.0) }
    LaunchedEffect(state.streaming) {
        if (state.streaming) {
            showHours = true
            val started = state.taskStartedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            while (true) {
                nowMs = System.currentTimeMillis()
                val usedMs = state.appUsage.values.sum() + (nowMs - started).coerceAtLeast(0L)
                shownHours = usedMs / 3_600_000.0
                delay(1000L)
            }
        } else if (showHours) {
            delay(3000L)
            showHours = false
        }
    }
    val aiLabel = if (showHours) "AI·%.1fh".format(java.util.Locale.US, shownHours) else "AI"
    Row(
        modifier = Modifier
            .height(42.dp)
            .animateContentSize(
                animationSpec = tween(durationMillis = MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard),
            )
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.16f),
                spotColor = palette.primary.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(palette.glass)
            .border(1.dp, palette.hairline, shape)
            .tourAnchor("topbar.mode")
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeSegment(
            text = "常规",
            selected = !isAi,
            onClick = { onSelect(Screen.Home) },
        )
        Spacer(Modifier.width(2.dp))
        ModeSegment(
            text = aiLabel,
            selected = isAi,
            onClick = { onSelect(Screen.Chat) },
        )
    }
}

@Composable
private fun ModeSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else palette.textSub,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "modeFg",
    )
    Box(
        modifier = Modifier
            .height(34.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.94f)
            .then(
                if (selected) {
                    Modifier
                        .shadow(
                            elevation = 5.dp,
                            shape = shape,
                            clip = false,
                            ambientColor = palette.primary.copy(alpha = 0.35f),
                            spotColor = palette.primary.copy(alpha = 0.25f),
                        )
                        .background(palette.primaryBrush(), shape)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * 右上角引擎状态胶囊：单个白玻璃胶囊「● 云端 / ● 本地」。
 * 圆点颜色区分引擎（云端=主色，本地=成功绿）；点击进入 AI 设置配置界面，长按在云端 / 本地之间切换。
 */
@Composable
private fun CloudLocalSwitch(
    engineMode: EngineMode,
    onOpenConfig: () -> Unit,
    onLongPress: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val cloud = engineMode == EngineMode.CLOUD
    val dotColor by animateColorAsState(
        targetValue = if (cloud) palette.primary else palette.success,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "engineDot",
    )
    Row(
        modifier = Modifier
            .height(42.dp)
            .pointerInput(engineMode) {
                detectTapGestures(
                    onTap = { onOpenConfig() },
                    onLongPress = { onLongPress() },
                )
            }
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.14f),
                spotColor = palette.primary.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(palette.glass)
            .border(1.dp, palette.hairline, shape)
            .tourAnchor("topbar.engine")
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = if (cloud) "云端" else "本地",
            color = palette.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ============================================================
// 侧边抽屉：会话历史 + 知识库/待办/记忆入口 + 设置入口
// ============================================================

@Composable
private fun DrawerPanel(
    state: MiaoUiState,
    current: Screen,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit,
    onSwitchConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onLongPressConversation: (Conversation) -> Unit,
    onClearAll: () -> Unit,
    selecting: Boolean,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onSetSelection: (Set<Long>) -> Unit,
    onExitSelection: () -> Unit,
    onRequestMoveSelected: () -> Unit,
    onRequestDeleteSelected: () -> Unit,
    onCreateFolder: (name: String, project: String) -> Unit,
    onUpdateFolder: (id: Long, name: String, project: String) -> Unit,
    onDeleteFolder: (id: Long) -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    var query by remember { mutableStateOf("") }
    var moreOpen by remember { mutableStateOf(false) }
    // v0.1.32：会话文件夹默认为空 = 全部收起，点击文件夹头才展开
    var expandedFolders by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var folderEditor by remember { mutableStateOf<FolderEditorState?>(null) }

    // 置顶在前、其余按最近更新倒序；搜索按标题/消息内容过滤
    val filtered = remember(state.conversations, query) {
        state.conversations
            .sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt })
            .filter { conv -> query.isBlank() || conversationMatches(conv, query.trim()) }
    }

    Column(
        modifier = modifier
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.28f),
                spotColor = palette.primary.copy(alpha = 0.20f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.97f))
            .border(1.dp, palette.hairline, shape)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // —— 固定头部：品牌 + 更多功能（层叠键）+ 新对话 + 搜索 + 快捷胶囊 ——
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .tourAnchor("drawer.header")
                .padding(start = 16.dp, end = 14.dp, top = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Spark,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "沐云杪AI",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(palette.primary),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "来过 ${state.daysUsed} 天",
                            color = palette.textSub,
                            fontSize = 11.sp,
                        )
                    }
                }
                // 层叠键（新对话左侧）：展开/收起「更多功能」内容
                val layerShape = CircleShape
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressable(onClick = { moreOpen = !moreOpen }, shape = layerShape, scaleDown = 0.9f)
                        .background(
                            if (moreOpen) palette.primary.copy(alpha = 0.12f) else palette.surface.copy(alpha = 0.82f),
                            layerShape,
                        )
                        .border(
                            1.dp,
                            if (moreOpen) palette.primary.copy(alpha = 0.32f) else palette.hairline,
                            layerShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Layers,
                        contentDescription = if (moreOpen) "收起更多功能" else "更多功能",
                        tint = if (moreOpen) palette.primary else palette.text,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                // 新对话主色胶囊
                val pillShape = RoundedCornerShape(999.dp)
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .pressable(onClick = onNewChat, shape = pillShape, scaleDown = 0.94f)
                        .shadow(
                            elevation = 6.dp,
                            shape = pillShape,
                            clip = false,
                            ambientColor = palette.primary.copy(alpha = 0.35f),
                            spotColor = palette.primary.copy(alpha = 0.25f),
                        )
                        .clip(pillShape)
                        .background(palette.primaryBrush(), pillShape)
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "新对话",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            // 多选操作条（长按会话 → 多选进入；参考 Aiqyll 批量选择）
            if (selecting) {
                Spacer(Modifier.height(10.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    elevation = 2.dp,
                    color = palette.primary.copy(alpha = 0.07f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "已选 ${selectedIds.size} 项",
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        PillChip(
                            text = "全选",
                            selected = filtered.isNotEmpty() && selectedIds.containsAll(filtered.map { it.id }),
                            onClick = { onSetSelection(filtered.map { it.id }.toSet()) },
                        )
                        PillChip(
                            text = "移动",
                            selected = false,
                            onClick = onRequestMoveSelected,
                        )
                        PillChip(
                            text = "删除",
                            selected = false,
                            onClick = onRequestDeleteSelected,
                        )
                        Text(
                            text = "取消",
                            color = palette.textSub,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .pressable(onClick = onExitSelection, shape = RoundedCornerShape(10.dp), scaleDown = 0.94f)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // 「更多功能」内容：由层叠键展开，紧贴头部下方显示（原底部折叠卡已移除）
            AnimatedVisibility(
                visible = moreOpen,
                enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + expandVertically(
                    animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard),
                ),
                exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(
                    animationSpec = tween(MiaoMotion.QUICK_MS),
                ),
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    shape = RoundedCornerShape(20.dp),
                    elevation = 4.dp,
                    color = palette.surface.copy(alpha = 0.95f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    MenuRow(icon = Icons.Rounded.Home, title = "常规首页，今日概览") {
                        moreOpen = false
                        onNavigate(Screen.Home)
                    }
                    MenuRow(icon = Icons.Rounded.List, title = "知识库，${state.knowledge.size} 条") {
                        moreOpen = false
                        onNavigate(Screen.Knowledge)
                    }
                    MenuRow(icon = Icons.Rounded.CheckCircle, title = "待办清单，${state.todos.count { !it.done }} 项未完成") {
                        moreOpen = false
                        onNavigate(Screen.Todos)
                    }
                    MenuRow(icon = MiaoIcons.Grid, title = "开发沙盒，Mychangwu 产物") {
                        moreOpen = false
                        onNavigate(Screen.Workspace)
                    }
                    MenuRow(icon = MiaoIcons.Layers, title = "更多功能，终端 / 内置环境 / 导出源码等") {
                        moreOpen = false
                        onNavigate(Screen.AllFeatures)
                    }
                    MenuDivider()
                    MenuRow(
                        icon = Icons.Rounded.Delete,
                        title = "清空全部会话历史",
                        tint = palette.danger,
                        showChevron = false,
                    ) {
                        moreOpen = false
                        onClearAll()
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // 搜索对话
            MiaoInput(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "搜索对话…",
                singleLine = true,
                minHeight = 44.dp,
                shape = RoundedCornerShape(999.dp),
                containerColor = palette.surface.copy(alpha = 0.76f),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                leading = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textFaint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailing = if (query.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .pressable(onClick = { query = "" }, shape = CircleShape, scaleDown = 0.86f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空搜索",
                                tint = palette.textFaint,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else null,
            )
            Spacer(Modifier.height(10.dp))
            // 快捷胶囊：知识库 / 记忆库 / 待办
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SoftChip(
                    text = "知识库",
                    icon = Icons.Rounded.List,
                    bg = palette.success.copy(alpha = 0.13f),
                    fg = palette.success,
                    onClick = { onNavigate(Screen.Knowledge) },
                )
                SoftChip(
                    text = "记忆库",
                    icon = Icons.Rounded.Favorite,
                    bg = if (state.memoryEnabled) Color(0xFF7C5CE6).copy(alpha = 0.13f)
                    else palette.text.copy(alpha = 0.06f),
                    fg = if (state.memoryEnabled) Color(0xFF6D4FD8) else palette.textSub,
                    onClick = onOpenMemory,
                )
                SoftChip(
                    text = "待办",
                    icon = Icons.Rounded.CheckCircle,
                    bg = palette.primary.copy(alpha = 0.11f),
                    fg = palette.primary,
                    onClick = { onNavigate(Screen.Todos) },
                )
                SoftChip(
                    text = "开发沙盒",
                    icon = MiaoIcons.Grid,
                    bg = palette.accent.copy(alpha = 0.14f),
                    fg = palette.primaryDeep,
                    onClick = { onNavigate(Screen.Workspace) },
                )
                SoftChip(
                    text = "更多功能",
                    icon = MiaoIcons.Layers,
                    bg = palette.primary.copy(alpha = 0.11f),
                    fg = palette.primary,
                    onClick = { onNavigate(Screen.AllFeatures) },
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        // —— 会话历史：扁平列表（无筛选条 / 无时间分组标题） ——
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (query.isNotBlank()) Icons.Rounded.Search else Icons.Rounded.List,
                    contentDescription = null,
                    tint = palette.textSub,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        selecting -> "选择会话"
                        query.isNotBlank() -> "搜索结果"
                        else -> "会话历史"
                    },
                    color = palette.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                if (!selecting) {
                    Row(
                        modifier = Modifier
                            .pressable(
                                onClick = {
                                    val currentProject = state.currentConversation?.let { c ->
                                        c.boundDirName.ifBlank {
                                            state.folders.firstOrNull { it.id == c.folderId }?.boundProject.orEmpty()
                                        }
                                    }.orEmpty()
                                    folderEditor = FolderEditorState(
                                        folder = null,
                                        name = "",
                                        project = currentProject,
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                scaleDown = 0.93f,
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MiaoIcons.Folder, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("新建文件夹", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = if (selecting) "${selectedIds.size} / ${filtered.size} 已选" else "${filtered.size} 个会话",
                    color = palette.textFaint,
                    fontSize = 10.sp,
                )
            }

            val flatMode = selecting || query.isNotBlank()
            val folderIds = state.folders.map { it.id }.toSet()
            val ungrouped = filtered.filter { it.folderId !in folderIds }

            if (flatMode) {
                if (filtered.isEmpty()) {
                    if (query.isNotBlank()) {
                        EmptyHint(
                            icon = Icons.Rounded.Search,
                            title = "没有找到匹配的对话",
                            description = "换个关键词，或清空搜索查看全部会话",
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        EmptyHint(
                            icon = MiaoIcons.Spark,
                            title = "还没有对话",
                            description = "点右上角「新对话」开始第一次聊天",
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                } else {
                    filtered.forEach { conv ->
                        ConversationItem(
                            conversation = conv,
                            active = conv.id == state.currentConversationId && current is Screen.Chat,
                            query = query.trim(),
                            onClick = {
                                if (selecting) onToggleSelect(conv.id) else onSwitchConversation(conv.id)
                            },
                            onLongPress = {
                                if (selecting) onToggleSelect(conv.id) else onLongPressConversation(conv)
                            },
                            onDelete = { onDeleteConversation(conv.id) },
                            selectionMode = selecting,
                            selected = conv.id in selectedIds,
                            folderName = state.folders.firstOrNull { it.id == conv.folderId }?.name,
                            boundDirName = conv.boundDirName,
                        )
                    }
                }
            } else {
                if (ungrouped.isEmpty() && state.folders.isEmpty()) {
                    EmptyHint(
                        icon = MiaoIcons.Spark,
                        title = "还没有对话",
                        description = "点右上角「新对话」开始第一次聊天；开发任务会自动生成项目文件夹",
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                ungrouped.forEach { conv ->
                    ConversationItem(
                        conversation = conv,
                        active = conv.id == state.currentConversationId && current is Screen.Chat,
                        query = "",
                        onClick = { onSwitchConversation(conv.id) },
                        onLongPress = { onLongPressConversation(conv) },
                        onDelete = { onDeleteConversation(conv.id) },
                        selectionMode = false,
                        selected = false,
                        folderName = null,
                        boundDirName = conv.boundDirName,
                    )
                }
                // 会话收纳文件夹：默认收起，点击展开查看历史会话（绑定项目后其中会话默认继续开发该项目）
                state.folders.sortedBy { it.createdAt }.forEach { folder ->
                    val children = filtered.filter { it.folderId == folder.id }
                    val expanded = folder.id in expandedFolders
                    val rowShape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 2.dp)
                            .pressable(
                                onClick = {
                                    expandedFolders = if (expanded) expandedFolders - folder.id else expandedFolders + folder.id
                                },
                                shape = rowShape,
                                scaleDown = 0.985f,
                            )
                            .background(
                                if (expanded) palette.primary.copy(alpha = 0.07f) else palette.text.copy(alpha = 0.035f),
                                rowShape,
                            )
                            .border(1.dp, if (expanded) palette.primary.copy(alpha = 0.22f) else palette.hairline, rowShape)
                            .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MiaoIcons.Folder,
                            contentDescription = null,
                            tint = if (expanded) palette.primary else palette.textSub,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = folder.name,
                                    color = palette.text,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (folder.boundProject.isNotBlank()) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "项目 · ${folder.boundProject}",
                                        color = palette.primary,
                                        fontSize = 8.5.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(palette.primary.copy(alpha = 0.10f))
                                            .padding(horizontal = 4.dp, vertical = 0.5.dp),
                                    )
                                }
                            }
                            Text(
                                text = "${children.size} 个会话" +
                                    (if (folder.boundProject.isNotBlank()) " · 继续开发「${folder.boundProject}」" else "") +
                                    " · ${if (expanded) "收起" else "展开"}",
                                color = palette.textFaint,
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val rotation by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (expanded) 180f else 0f,
                            animationSpec = androidx.compose.animation.core.tween(MiaoMotion.QUICK_MS),
                            label = "folderArrow",
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowRight,
                            contentDescription = if (expanded) "收起文件夹" else "展开文件夹",
                            tint = palette.textFaint,
                            modifier = Modifier
                                .size(14.dp)
                                .rotate(rotation),
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .pressable(
                                    onClick = {
                                        folderEditor = FolderEditorState(
                                            folder = folder,
                                            name = folder.name,
                                            project = folder.boundProject,
                                        )
                                    },
                                    shape = CircleShape,
                                    scaleDown = 0.84f,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "编辑文件夹",
                                tint = palette.textFaint,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(androidx.compose.animation.core.tween(MiaoMotion.QUICK_MS)) + expandVertically(
                            animationSpec = androidx.compose.animation.core.tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard),
                        ),
                        exit = fadeOut(androidx.compose.animation.core.tween(MiaoMotion.QUICK_MS)) +
                            shrinkVertically(androidx.compose.animation.core.tween(MiaoMotion.QUICK_MS)),
                    ) {
                        Column {
                            if (children.isEmpty()) {
                                Text(
                                    text = "该文件夹暂无会话，可在会话长按菜单或批量选择中移动到此处",
                                    color = palette.textFaint,
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    modifier = Modifier.padding(start = 24.dp, top = 4.dp, bottom = 2.dp, end = 12.dp),
                                )
                            } else {
                                children.forEach { conv ->
                                    ConversationItem(
                                        conversation = conv,
                                        active = conv.id == state.currentConversationId && current is Screen.Chat,
                                        query = "",
                                        onClick = { onSwitchConversation(conv.id) },
                                        onLongPress = { onLongPressConversation(conv) },
                                        onDelete = { onDeleteConversation(conv.id) },
                                        selectionMode = false,
                                        selected = false,
                                        folderName = folder.name,
                                        boundDirName = conv.boundDirName.ifBlank { folder.boundProject },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // —— 底部固定卡：设置（更多功能已移至头部层叠键） ——
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 4.dp, bottom = 6.dp),
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = 6.dp,
                color = palette.surface.copy(alpha = 0.95f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                MenuRow(icon = Icons.Rounded.Settings, title = "设置") { onOpenSettings() }
            }
        }
        folderEditor?.let { editor ->
            FolderEditorDialog(
                editor = editor,
                suggestions = (
                    state.conversations.map { it.boundDirName } +
                        state.folders.map { it.boundProject } +
                        state.conversations.map { it.title }
                    ).filter { it.isNotBlank() && it != "新对话" }.distinct().take(6),
                onDismiss = { folderEditor = null },
                onSave = { name, project ->
                    val target = editor.folder
                    if (target == null) onCreateFolder(name, project) else onUpdateFolder(target.id, name, project)
                    folderEditor = null
                },
                onDelete = {
                    editor.folder?.let { onDeleteFolder(it.id) }
                    folderEditor = null
                },
            )
        }
    }
}

private data class FolderEditorState(
    val folder: ChatFolder?,
    val name: String,
    val project: String,
)

/** 会话文件夹新建/编辑弹窗：自定义名称 + 绑定开发项目（留空名称时默认取绑定项目名/自动标题）。 */
@Composable
private fun FolderEditorDialog(
    editor: FolderEditorState,
    suggestions: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, project: String) -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    var name by remember(editor) { mutableStateOf(editor.name) }
    var project by remember(editor) { mutableStateOf(editor.project) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (editor.folder == null) "新建会话文件夹" else "编辑文件夹",
                color = palette.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "文件夹内历史会话默认收起，点击可展开；留空名称时默认用绑定项目名或自动生成标题。",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                MiaoInput(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "文件夹名称（留空自动生成）",
                    singleLine = true,
                    minHeight = 44.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                )
                MiaoInput(
                    value = project,
                    onValueChange = { if (it.length <= 24) project = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "绑定开发项目名（可选）",
                    singleLine = true,
                    minHeight = 44.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                )
                if (suggestions.isNotEmpty()) {
                    Text("快速选择项目 / 内容：", color = palette.textFaint, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        suggestions.forEach { item ->
                            PillChip(
                                text = item.take(10),
                                selected = project == item,
                                onClick = {
                                    project = item
                                    if (name.isBlank()) name = item.take(20)
                                },
                            )
                        }
                    }
                }
                if (project.isNotBlank()) {
                    Text(
                        text = "绑定后：文件夹内会话默认继续开发项目「${project.trim()}」，发送消息会归入该项目文件夹保存产物。",
                        color = palette.primary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), project.trim()) }) {
                Text(if (editor.folder == null) "创建" else "保存", color = palette.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editor.folder != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除文件夹", color = palette.danger, fontWeight = FontWeight.Medium)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消", color = palette.textSub)
                }
            }
        },
    )
}

@Composable
private fun MenuDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(1.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    tint: Color? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    val fg = tint ?: palette.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(16.dp), scaleDown = 0.98f)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showChevron) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SoftChip(
    text: String,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .height(34.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.93f)
            .background(bg, shape)
            .border(1.dp, fg.copy(alpha = 0.14f), shape)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 会话条目：标题 + 置顶/文件夹/绑定目录标记 + 右侧「云端」+ 删除；多选模式显示勾选；长按弹选择菜单。 */
@Composable
private fun ConversationItem(
    conversation: Conversation,
    active: Boolean,
    query: String,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    folderName: String? = null,
    boundDirName: String = "",
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    val snippet = remember(conversation.id, conversation.messages.size, conversation.updatedAt, query) {
        if (query.isBlank()) "" else findSnippet(conversation, query)
    }
    val baseModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 1.dp)
    val interactionModifier = if (selectionMode) {
        Modifier.pressable(onClick = onClick, shape = shape, scaleDown = 0.98f)
    } else {
        Modifier.pressableLong(onClick = onClick, onLongClick = onLongPress, shape = shape, scaleDown = 0.98f)
    }
    Column(
        modifier = baseModifier
            .then(interactionModifier)
            .background(
                when {
                    selectionMode && selected -> palette.primary.copy(alpha = 0.12f)
                    active -> palette.primary.copy(alpha = 0.08f)
                    else -> Color.Transparent
                },
                shape,
            )
            .padding(start = if (selectionMode) 8.dp else 8.dp, end = 4.dp, top = 6.5.dp, bottom = 6.5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else MiaoIcons.CircleOutline,
                    contentDescription = if (selected) "取消选择" else "选择会话",
                    tint = if (selected) palette.primary else palette.textFaint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            if (conversation.pinned) {
                Icon(
                    imageVector = MiaoIcons.Pin,
                    contentDescription = "已置顶",
                    tint = palette.primary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            // v0.1.26：侧边栏会话按钮缩小（标题 13.5sp / 更紧凑行高与删除键）
            Text(
                text = conversation.title.ifBlank { "新对话" },
                color = if (active) palette.primary else palette.text,
                fontSize = 13.5.sp,
                fontWeight = if (active || conversation.pinned) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (conversation.messages.isEmpty()) "空会话" else "云端",
                color = palette.textFaint,
                fontSize = 9.5.sp,
            )
            if (!selectionMode) {
                Spacer(Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .pressable(onClick = onDelete, shape = CircleShape, scaleDown = 0.85f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "删除会话",
                        tint = palette.textFaint,
                        modifier = Modifier.size(12.5.dp),
                    )
                }
            }
        }
        // 绑定目录/项目后会话自动归入同名文件夹：只显示一个文件夹标签，不再重复显示「目录 · 同名」
        val showBoundDir = boundDirName.isNotBlank() && (folderName.isNullOrBlank() || !boundDirName.equals(folderName, true))
        val hasMeta = !folderName.isNullOrBlank() || showBoundDir
        if (hasMeta) {
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!folderName.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = MiaoIcons.Folder,
                            contentDescription = null,
                            tint = palette.primary.copy(alpha = 0.75f),
                            modifier = Modifier.size(10.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = folderName,
                            color = palette.primary.copy(alpha = 0.85f),
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showBoundDir) {
                    Text(
                        text = "目录 · $boundDirName",
                        color = palette.textFaint,
                        fontSize = 9.5.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
        if (snippet.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = highlightKeyword(snippet, query, palette.primary),
                color = palette.textSub,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 22.dp),
            )
        }
    }
}

/**
 * 会话长按选择菜单（底部弹层，参考 Aiqyll ChatDrawer 的 SessionActionSheet 精简）：
 * 置顶/取消置顶、重命名、复制全文、删除会话。
 */
@Composable
private fun ConversationActionSheet(
    conversation: Conversation,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onMultiSelect: () -> Unit,
    onMoveFolder: () -> Unit,
    onBindDir: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .shadow(
                elevation = 24.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.24f),
                spotColor = palette.primary.copy(alpha = 0.18f),
            )
            .clip(shape)
            .background(palette.surface.copy(alpha = 0.98f))
            .border(1.dp, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.text.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = conversation.title.ifBlank { "新对话" },
            color = palette.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${conversation.messages.size} 条消息 · 长按会话可再次管理",
            color = palette.textFaint,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(Modifier.height(10.dp))
        SheetActionRow(
            icon = MiaoIcons.Pin,
            title = if (conversation.pinned) "取消置顶" else "置顶会话",
            tint = if (conversation.pinned) palette.primary else palette.text,
            onClick = onTogglePin,
        )
        SheetActionRow(
            icon = Icons.Rounded.CheckCircle,
            title = "多选",
            tint = palette.text,
            onClick = onMultiSelect,
        )
        SheetActionRow(
            icon = MiaoIcons.Folder,
            title = "移动到文件夹",
            tint = palette.text,
            onClick = onMoveFolder,
        )
        SheetActionRow(
            icon = MiaoIcons.Folder,
            title = if (conversation.boundDirName.isBlank()) "绑定目录" else "更改绑定目录（${conversation.boundDirName}）",
            tint = palette.text,
            onClick = onBindDir,
        )
        SheetActionRow(
            icon = Icons.Rounded.Edit,
            title = "重命名",
            tint = palette.text,
            onClick = onRename,
        )
        SheetActionRow(
            icon = MiaoIcons.Copy,
            title = "复制全文",
            tint = palette.text,
            onClick = onCopy,
        )
        SheetActionRow(
            icon = MiaoIcons.FileDoc,
            title = "导出会话",
            tint = palette.text,
            onClick = onExport,
        )
        SheetActionRow(
            icon = Icons.Rounded.Delete,
            title = "删除会话",
            tint = palette.danger,
            onClick = onDelete,
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    title: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(14.dp), scaleDown = 0.97f)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(13.dp))
        Text(
            text = title,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RenameConversationDialog(
    conversation: Conversation,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val palette = MiaoColors.current
    var text by remember(conversation.id) { mutableStateOf(conversation.title) }
    val clean = text.trim()
    val canSave = clean.isNotBlank() && clean != conversation.title && clean.length <= 40
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(text = "重命名会话", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                MiaoInput(
                    value = text,
                    onValueChange = { if (it.length <= 40) text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "输入会话名称",
                    singleLine = true,
                    minHeight = 48.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${clean.length}/40",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = canSave) {
                Text(
                    text = "保存",
                    color = if (canSave) palette.primary else palette.textFaint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textSub)
            }
        },
    )
}

/** 移动到文件夹弹窗：选择已有文件夹 / 移出文件夹 / 新建文件夹并移入。 */
@Composable
private fun MoveFolderDialog(
    count: Int,
    folders: List<ChatFolder>,
    onDismiss: () -> Unit,
    onCreateFolder: (String) -> Long,
    onMove: (Long) -> Unit,
) {
    val palette = MiaoColors.current
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (count > 1) "移动 $count 个会话" else "移动到文件夹",
                color = palette.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                FolderPickRow(
                    name = "移出文件夹（未分组）",
                    onClick = { onMove(0L) },
                )
                folders.forEach { folder ->
                    FolderPickRow(
                        name = folder.name,
                        onClick = { onMove(folder.id) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                MiaoInput(
                    value = newName,
                    onValueChange = { if (it.length <= 20) newName = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "新建文件夹名称",
                    singleLine = true,
                    minHeight = 44.dp,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = palette.glassSoft,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = {
                            val id = onCreateFolder(newName)
                            if (id != 0L) onMove(id)
                        },
                        enabled = newName.isNotBlank(),
                    ) {
                        Text(
                            text = "新建并移入",
                            color = if (newName.isNotBlank()) palette.primary else palette.textFaint,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textSub)
            }
        },
    )
}

@Composable
private fun FolderPickRow(
    name: String,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(12.dp), scaleDown = 0.97f)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiaoIcons.Folder,
            contentDescription = null,
            tint = palette.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 绑定目录弹窗：SAF 选择目录（OpenDocumentTree），可解除绑定。 */
@Composable
private fun BindDirectoryDialog(
    conversation: Conversation,
    onDismiss: () -> Unit,
    onBind: (String, String) -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // 持久化读取授权，重启后绑定目录仍可访问
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast(':')
                ?.ifBlank { "已绑定目录" } ?: "已绑定目录"
            onBind(uri.toString(), name)
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (conversation.boundDirName.isBlank()) "绑定目录" else "更改绑定目录",
                color = palette.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                Text(
                    text = "当前绑定：${conversation.boundDirName.ifBlank { "未绑定" }}",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "为会话关联一个本地目录（参考 Aiqyll 会话绑定工作区）；后续文件/工作区能力将读取该目录。",
                    color = palette.textSub,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                if (conversation.boundDir.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            onBind("", "")
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    ) {
                        Text(text = "解除绑定", color = palette.danger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { runCatching { launcher.launch(null) } }) {
                Text(text = "选择文件夹", color = palette.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textSub)
            }
        },
    )
}

@Composable
private fun DeleteConversationDialog(
    conversation: Conversation,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = MiaoColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(text = "删除会话", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Text(
                text = "确定删除「${conversation.title.ifBlank { "新对话" }}」吗？删除后该会话的消息记录不可恢复。",
                color = palette.textSub,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = "删除", color = palette.danger, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", color = palette.textSub)
            }
        },
    )
}

// ============================================================
// 搜索辅助
// ============================================================

private fun conversationMatches(conv: Conversation, query: String): Boolean {
    if (conv.title.contains(query, ignoreCase = true)) return true
    return conv.messages.any {
        it.content.contains(query, ignoreCase = true) || it.reasoning.contains(query, ignoreCase = true)
    }
}

private fun findSnippet(conv: Conversation, query: String): String {
    val hit = conv.messages.firstOrNull {
        it.content.contains(query, ignoreCase = true) || it.reasoning.contains(query, ignoreCase = true)
    } ?: return ""
    val source = (if (hit.content.contains(query, ignoreCase = true)) hit.content else hit.reasoning)
        .replace("\n", " ")
    val idx = source.indexOf(query, ignoreCase = true)
    if (idx < 0) return source.take(80)
    val start = (idx - 14).coerceAtLeast(0)
    val end = (idx + query.length + 34).coerceAtMost(source.length)
    return (if (start > 0) "…" else "") + source.substring(start, end) +
        (if (end < source.length) "…" else "")
}

private fun highlightKeyword(text: String, query: String, accent: Color): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(text)
    val idx = text.indexOf(query, ignoreCase = true)
    if (idx < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, idx))
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
            append(text.substring(idx, idx + query.length))
        }
        append(text.substring(idx + query.length))
    }
}

@Composable
private fun ToastHost(
    toast: ToastMsg?,
    onConsume: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastToast by remember { mutableStateOf(ToastMsg(0L, "")) }
    if (toast != null) lastToast = toast
    LaunchedEffect(toast?.id) {
        val current = toast ?: return@LaunchedEffect
        delay(2200)
        onConsume(current.id)
    }
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(tween(MiaoMotion.QUICK_MS + 40)) +
                slideInVertically(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Emphasized)) { it / 2 },
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xF01E232E))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    text = lastToast.text,
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}
