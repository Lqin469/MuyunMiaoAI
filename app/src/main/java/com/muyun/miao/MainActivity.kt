package com.muyun.miao

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.ChatScreen
import com.muyun.miao.ui.EditorScreen
import com.muyun.miao.ui.HomeScreen
import com.muyun.miao.ui.MemoryScreen
import com.muyun.miao.ui.NotesScreen
import com.muyun.miao.ui.Screen
import com.muyun.miao.ui.TodosScreen
import com.muyun.miao.ui.relativeTime
import com.muyun.miao.ui.settings.SettingsAboutScreen
import com.muyun.miao.ui.settings.SettingsAiScreen
import com.muyun.miao.ui.settings.SettingsAppearanceScreen
import com.muyun.miao.ui.settings.SettingsConversationScreen
import com.muyun.miao.ui.settings.SettingsDataScreen
import com.muyun.miao.ui.settings.SettingsGenerationScreen
import com.muyun.miao.ui.settings.SettingsModelEditScreen
import com.muyun.miao.ui.settings.SettingsProviderDetailScreen
import com.muyun.miao.ui.settings.SettingsProviderEditScreen
import com.muyun.miao.ui.settings.SettingsScreen
import com.muyun.miao.ui.settings.SettingsUsageScreen
import com.muyun.miao.core.model.EngineMode
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 应用入口：持有全局 ViewModel 的默认工厂（不引入 DI 框架）。 */
class MiaoApp : Application()

class MainActivity : ComponentActivity() {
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
        setContent {
            val vm: MiaoViewModel = viewModel()
            val state by vm.ui.collectAsState()
            MiaoTheme(themeId = state.themeId, themeMode = state.themeMode, customColor = state.customThemeColor) {
                ApplySystemBars()
                if (state.loaded) {
                    MiaoRoot(vm, state)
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
    Screen.Notes, Screen.Todos, Screen.Settings -> 1
    Screen.Memory, Screen.SettingsAppearance, Screen.SettingsConversation, Screen.SettingsAi,
    Screen.SettingsUsage, Screen.SettingsData, Screen.SettingsAbout -> 2
    Screen.SettingsGeneration, is Screen.SettingsProvider, is Screen.SettingsProviderDetail -> 3
    is Screen.SettingsModelEdit -> 4
    is Screen.Editor -> 2
}

/** 上次页面 key（Editor 不单独记忆，回退到其父级）。 */
private fun routeKey(screen: Screen): String = when (screen) {
    Screen.Home -> "home"
    Screen.Chat -> "chat"
    Screen.Notes -> "notes"
    Screen.Todos -> "todos"
    Screen.Settings -> "settings"
    Screen.Memory -> "memory"
    Screen.SettingsAppearance -> "settings_appearance"
    Screen.SettingsConversation -> "settings_conversation"
    Screen.SettingsAi -> "settings_ai"
    Screen.SettingsGeneration -> "settings_ai"
    is Screen.SettingsProvider -> "settings_ai"
    is Screen.SettingsProviderDetail -> "settings_ai"
    is Screen.SettingsModelEdit -> "settings_ai"
    Screen.SettingsUsage -> "settings_usage"
    Screen.SettingsData -> "settings_data"
    Screen.SettingsAbout -> "settings_about"
    is Screen.Editor -> "chat"
}

/** 设置中心子页路由（用于恢复上次页面）。 */
private fun settingsChildFor(key: String): Screen? = when (key) {
    "settings_appearance" -> Screen.SettingsAppearance
    "settings_conversation" -> Screen.SettingsConversation
    "settings_ai" -> Screen.SettingsAi
    "settings_usage" -> Screen.SettingsUsage
    "settings_data" -> Screen.SettingsData
    "settings_about" -> Screen.SettingsAbout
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
        "todos" -> listOf(top, Screen.Todos)
        "settings" -> listOf(top, Screen.Settings)
        "memory" -> listOf(top, Screen.Memory)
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
    var drawerOpen by remember { mutableStateOf(false) }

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

    BackHandler(enabled = drawerOpen) { drawerOpen = false }
    BackHandler(enabled = !drawerOpen && stack.size > 1) { back() }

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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (current.isTop()) {
                AppTopBar(
                    state = state,
                    isAi = current is Screen.Chat,
                    onMenu = { drawerOpen = true },
                    onSelectMode = { selectTop(it) },
                    onPlus = {
                        if (current is Screen.Home) {
                            push(Screen.Editor(null))
                        } else {
                            vm.newConversation()
                        }
                    },
                    onAiConfig = { push(Screen.SettingsAi) },
                    onToggleEngine = {
                        vm.setEngineMode(
                            if (state.engineMode == EngineMode.CLOUD) EngineMode.LOCAL else EngineMode.CLOUD,
                        )
                    },
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = current,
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
                        )
                        Screen.Todos -> TodosScreen(state = state, vm = vm, onBack = { back() })
                        Screen.Memory -> MemoryScreen(state = state, vm = vm, onBack = { back() })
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
                            onOpenGeneration = { push(Screen.SettingsGeneration) },
                        )
                        Screen.SettingsGeneration -> SettingsGenerationScreen(state, vm, onBack = { back() })
                        is Screen.SettingsProvider -> SettingsProviderEditScreen(
                            state = state,
                            vm = vm,
                            providerId = screen.providerId,
                            onBack = { back() },
                            onEditModel = { modelId ->
                                screen.providerId?.let { pid -> push(Screen.SettingsModelEdit(pid, modelId)) }
                            },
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
                        Screen.SettingsData -> SettingsDataScreen(state, vm, onBack = { back() })
                        Screen.SettingsAbout -> SettingsAboutScreen(state, vm, onBack = { back() })
                        is Screen.Editor -> EditorScreen(
                            state = state,
                            vm = vm,
                            noteId = screen.noteId,
                            onBack = { back() },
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
                    onClearAll = {
                        drawerOpen = false
                        vm.clearAllConversations()
                    },
                )
            }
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

@Composable
private fun AppTopBar(
    state: MiaoUiState,
    isAi: Boolean,
    onMenu: () -> Unit,
    onSelectMode: (Screen) -> Unit,
    onPlus: () -> Unit,
    onAiConfig: () -> Unit,
    onToggleEngine: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 窄屏（< 380dp）改为两行：导航键一行、AI 状态胶囊单独一行，避免按钮挤在一起
        val narrow = maxWidth < 380.dp
        if (narrow) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        icon = Icons.Rounded.Menu,
                        contentDescription = "打开菜单",
                        onClick = onMenu,
                        size = 42.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    ModeSwitch(
                        isAi = isAi,
                        aiCount = state.messages.size,
                        onSelect = onSelectMode,
                    )
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    GlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = if (isAi) "新对话" else "新建笔记",
                        onClick = onPlus,
                        size = 42.dp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    CloudLocalSwitch(
                        engineMode = state.engineMode,
                        onOpenConfig = onAiConfig,
                        onLongPress = onToggleEngine,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.Menu,
                    contentDescription = "打开菜单",
                    onClick = onMenu,
                    size = 42.dp,
                )
                Spacer(Modifier.width(12.dp))
                ModeSwitch(
                    isAi = isAi,
                    aiCount = state.messages.size,
                    onSelect = onSelectMode,
                )
                Spacer(Modifier.width(10.dp))
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = if (isAi) "新对话" else "新建笔记",
                    onClick = onPlus,
                    size = 42.dp,
                )
                Spacer(Modifier.width(12.dp))
                CloudLocalSwitch(
                    engineMode = state.engineMode,
                    onOpenConfig = onAiConfig,
                    onLongPress = onToggleEngine,
                )
            }
        }
    }
}

@Composable
private fun ModeSwitch(
    isAi: Boolean,
    aiCount: Int,
    onSelect: (Screen) -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(42.dp)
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
            text = if (aiCount > 0) "AI · ${minOf(aiCount, 99)}" else "AI",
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
 * 右上角引擎切换胶囊：[云端 | 本地]。
 * 点击进入 AI 设置配置界面；长按在云端 / 本地之间切换。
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
    Row(
        modifier = Modifier
            .height(40.dp)
            .pointerInput(engineMode) {
                detectTapGestures(
                    onTap = { onOpenConfig() },
                    onLongPress = { onLongPress() },
                )
            }
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.primary.copy(alpha = 0.10f),
                spotColor = palette.primary.copy(alpha = 0.08f),
            )
            .clip(shape)
            .background(palette.glass)
            .border(1.dp, palette.hairline, shape)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloudLocalSegment(text = "云端", selected = cloud)
        Spacer(Modifier.width(2.dp))
        CloudLocalSegment(text = "本地", selected = !cloud)
    }
}

@Composable
private fun CloudLocalSegment(text: String, selected: Boolean) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else palette.textSub,
        animationSpec = tween(MiaoMotion.QUICK_MS),
        label = "engineSegFg",
    )
    Box(
        modifier = Modifier
            .height(32.dp)
            .then(
                if (selected) {
                    Modifier
                        .clip(shape)
                        .background(
                            if (text == "云端") palette.primaryBrush()
                            else androidx.compose.ui.graphics.Brush.linearGradient(listOf(palette.success, palette.primary)),
                            shape,
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
    onClearAll: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("全部") }
    var moreOpen by remember { mutableStateOf(false) }
    val filters = listOf("全部", "今天", "近7天", "更早")
    val now = remember { System.currentTimeMillis() }

    val sorted = remember(state.conversations) {
        state.conversations.sortedByDescending { it.updatedAt }
    }
    val filtered = sorted.filter { conv ->
        val queryOk = query.isBlank() || conversationMatches(conv, query.trim())
        val filterOk = conversationMatchesFilter(conv, filter, now)
        queryOk && filterOk
    }
    val groups = if (query.isNotBlank()) {
        listOf("搜索结果 · ${filtered.size}" to filtered)
    } else {
        buildSessionGroups(filtered, now)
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
        // —— 固定头部：品牌来过天数 + 新对话 + 搜索 + 快捷胶囊 ——
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                // 层叠键：展开/收起底部「更多功能」
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .pressable(onClick = { moreOpen = !moreOpen }, shape = CircleShape, scaleDown = 0.9f)
                        .background(palette.surface.copy(alpha = 0.82f), CircleShape)
                        .border(1.dp, palette.hairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Layers,
                        contentDescription = "更多功能",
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
            // 快捷胶囊：知识库 / 待办 / 记忆（记忆点击进入用户记忆页）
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
                    onClick = { onNavigate(Screen.Notes) },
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
            }
            Spacer(Modifier.height(4.dp))
        }

        // —— 会话历史：标题 + 筛选 + 时间分组列表 ——
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.List,
                    contentDescription = null,
                    tint = palette.textSub,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "全部对话",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.textSub,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${filtered.size} 个会话",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                filters.forEach { item ->
                    PillChip(
                        text = item,
                        selected = filter == item,
                        onClick = { filter = item },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            if (filtered.isEmpty()) {
                if (query.isNotBlank()) {
                    EmptyHint(
                        icon = Icons.Rounded.Search,
                        title = "没有找到匹配的对话",
                        description = "换个关键词，或清空搜索查看全部会话",
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else if (state.conversations.isEmpty()) {
                    EmptyHint(
                        icon = MiaoIcons.Spark,
                        title = "还没有对话",
                        description = "点右上角「新对话」开始第一次聊天",
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    EmptyHint(
                        icon = Icons.Rounded.List,
                        title = "该分组暂无会话",
                        description = "切换上方筛选查看其它时间段的对话",
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                groups.forEach { (label, list) ->
                    Text(
                        text = label,
                        color = palette.textSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 22.dp, top = 8.dp, bottom = 2.dp),
                    )
                    list.forEach { conv ->
                        ConversationItem(
                            conversation = conv,
                            active = conv.id == state.currentConversationId && current is Screen.Chat,
                            query = query.trim(),
                            onClick = { onSwitchConversation(conv.id) },
                            onDelete = { onDeleteConversation(conv.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // —— 底部固定卡：更多功能 / 设置 ——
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
                // 更多功能（折叠）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(
                            onClick = { moreOpen = !moreOpen },
                            shape = RoundedCornerShape(16.dp),
                            scaleDown = 0.98f,
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MiaoIcons.Grid,
                        contentDescription = null,
                        tint = palette.text,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "更多功能",
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    val rot by animateFloatAsState(
                        targetValue = if (moreOpen) 180f else 0f,
                        animationSpec = tween(MiaoMotion.QUICK_MS),
                        label = "moreChevron",
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (moreOpen) "收起更多功能" else "展开更多功能",
                        tint = palette.textSub,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(rot),
                    )
                }
                AnimatedVisibility(
                    visible = moreOpen,
                    enter = fadeIn(tween(MiaoMotion.QUICK_MS)) + expandVertically(
                        animationSpec = tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Standard),
                    ),
                    exit = fadeOut(tween(MiaoMotion.QUICK_MS)) + shrinkVertically(
                        animationSpec = tween(MiaoMotion.QUICK_MS),
                    ),
                ) {
                    Column {
                        MenuDivider()
                        MenuRow(icon = Icons.Rounded.Home, title = "常规首页，今日概览") {
                            onNavigate(Screen.Home)
                        }
                        MenuRow(icon = Icons.Rounded.List, title = "知识库，${state.notes.size} 条") {
                            onNavigate(Screen.Notes)
                        }
                        MenuRow(icon = Icons.Rounded.CheckCircle, title = "待办清单，${state.todos.count { !it.done }} 项未完成") {
                            onNavigate(Screen.Todos)
                        }
                        MenuRow(icon = Icons.Rounded.Delete, title = "清空全部会话历史", tint = palette.danger, showChevron = false) {
                            onClearAll()
                        }
                    }
                }
                MenuDivider()
                MenuRow(icon = Icons.Rounded.Settings, title = "设置") { onOpenSettings() }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "沐云杪AI v0.1.6 · GPL-3.0 · 参考 dsh-Go / Aiqyll",
                color = palette.textFaint,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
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

/** 会话条目：标题 + 右侧「云端」+ 删除；搜索时附命中片段（关键词高亮）。 */
@Composable
private fun ConversationItem(
    conversation: Conversation,
    active: Boolean,
    query: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(14.dp)
    val snippet = remember(conversation.id, conversation.messages.size, conversation.updatedAt, query) {
        if (query.isBlank()) "" else findSnippet(conversation, query)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.98f)
            .background(
                if (active) palette.primary.copy(alpha = 0.08f) else Color.Transparent,
                shape,
            )
            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = conversation.title.ifBlank { "新对话" },
                color = if (active) palette.primary else palette.text,
                fontSize = 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (conversation.messages.isEmpty()) "空会话" else "云端",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .pressable(onClick = onDelete, shape = CircleShape, scaleDown = 0.85f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "删除会话",
                    tint = palette.textFaint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (snippet.isNotEmpty()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = highlightKeyword(snippet, query, palette.primary),
                color = palette.textSub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 24.dp),
            )
        }
    }
}

// ============================================================
// 会话时间分组 / 搜索辅助（参考 Aiqyll ChatDrawer 的分组口径）
// ============================================================

private fun sessionGroupKey(updatedAt: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> "today"
        days == 1L -> "yesterday"
        days <= 7L -> "7d"
        days <= 30L -> "30d"
        else -> YearMonth.from(day).toString()
    }
}

private fun sessionGroupLabel(key: String): String = when (key) {
    "today" -> "今天"
    "yesterday" -> "昨天"
    "7d" -> "7 天内"
    "30d" -> "30 天内"
    else -> {
        val parts = key.split("-")
        if (parts.size == 2) "${parts[0]}年${parts[1].trimStart('0')}月" else key
    }
}

private fun buildSessionGroups(
    list: List<Conversation>,
    now: Long,
): List<Pair<String, List<Conversation>>> {
    val groups = LinkedHashMap<String, MutableList<Conversation>>()
    list.forEach { conv ->
        groups.getOrPut(sessionGroupKey(conv.updatedAt, now)) { mutableListOf() }.add(conv)
    }
    return groups.map { (key, value) -> sessionGroupLabel(key) to value }
}

private fun conversationMatchesFilter(conv: Conversation, filter: String, now: Long): Boolean {
    val key = sessionGroupKey(conv.updatedAt, now)
    return when (filter) {
        "今天" -> key == "today"
        "近7天" -> key == "today" || key == "yesterday" || key == "7d"
        "更早" -> key == "30d" || (key != "today" && key != "yesterday" && key != "7d")
        else -> true
    }
}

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
