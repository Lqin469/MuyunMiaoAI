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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoBackground
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoPalettes
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.MiaoTheme
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.core.ui.primaryBrush
import com.muyun.miao.ui.ChatScreen
import com.muyun.miao.ui.EditorScreen
import com.muyun.miao.ui.HomeScreen
import com.muyun.miao.ui.NotesScreen
import com.muyun.miao.ui.Screen
import com.muyun.miao.ui.SettingsScreen
import com.muyun.miao.ui.relativeTime
import com.muyun.miao.ui.TodosScreen
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
            MiaoTheme(themeId = state.themeId) {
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

private fun Screen.isTop(): Boolean = this is Screen.Home || this is Screen.Chat

private fun Screen.depth(): Int = when (this) {
    Screen.Home, Screen.Chat -> 0
    Screen.Notes, Screen.Todos, Screen.Settings -> 1
    is Screen.Editor -> 2
}

/** 上次页面 key（Editor 不单独记忆，回退到其父级）。 */
private fun routeKey(screen: Screen): String = when (screen) {
    Screen.Home -> "home"
    Screen.Chat -> "chat"
    Screen.Notes -> "notes"
    Screen.Todos -> "todos"
    Screen.Settings -> "settings"
    is Screen.Editor -> "chat"
}

/** 根据上次退出前的页面恢复入口（默认 AI 对话）。 */
private fun buildInitialStack(state: MiaoUiState): List<Screen> {
    val top = if (state.lastMode == "home") Screen.Home else Screen.Chat
    return when (state.lastScreen) {
        "home" -> listOf(Screen.Home)
        "chat" -> listOf(Screen.Chat)
        "notes" -> listOf(top, Screen.Notes)
        "todos" -> listOf(top, Screen.Todos)
        "settings" -> listOf(top, Screen.Settings)
        else -> listOf(Screen.Chat)
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
                    onStatus = { push(Screen.Settings) },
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
                            onOpenSettings = { push(Screen.Settings) },
                        )
                        Screen.Notes -> NotesScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                            onOpenNote = { id -> push(Screen.Editor(id)) },
                        )
                        Screen.Settings -> SettingsScreen(
                            state = state,
                            vm = vm,
                            onBack = { back() },
                        )
                        Screen.Todos -> TodosScreen(state = state, vm = vm, onBack = { back() })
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

        // —— 侧边抽屉（参考 Aiqyll 分组设置行 + dsh-Go 右侧大圆角玻璃抽屉）——
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val drawerWidth = minOf(maxWidth * 0.84f, 336.dp)
            AnimatedVisibility(
                visible = drawerOpen,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(180)),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(0x52101420))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { drawerOpen = false },
                )
            }
            AnimatedVisibility(
                visible = drawerOpen,
                enter = slideInHorizontally(
                    animationSpec = tween(320, easing = MiaoMotion.Emphasized),
                ) { -it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(
                    animationSpec = tween(240, easing = MiaoMotion.Standard),
                ) { -it } + fadeOut(tween(180)),
            ) {
                DrawerPanel(
                    state = state,
                    vm = vm,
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
                    onSwitchConversation = { id ->
                        drawerOpen = false
                        vm.switchConversation(id)
                        selectTop(Screen.Chat)
                    },
                    onDeleteConversation = { id -> vm.deleteConversation(id) },
                    onClearChat = {
                        drawerOpen = false
                        vm.clearChat()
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
// 顶部导航：菜单 + [常规 | AI] 分段 + 新建 + 云端状态
// ============================================================

@Composable
private fun AppTopBar(
    state: MiaoUiState,
    isAi: Boolean,
    onMenu: () -> Unit,
    onSelectMode: (Screen) -> Unit,
    onPlus: () -> Unit,
    onStatus: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧：汉堡菜单（打开侧边栏）
        GlassIconButton(
            icon = Icons.Rounded.Menu,
            contentDescription = "打开菜单",
            onClick = onMenu,
            size = 44.dp,
        )
        Spacer(Modifier.width(8.dp))
        // 中间：[常规 | AI] 双按钮分段（参考图：选中 AI 为主色胶囊）
        ModeSwitch(
            isAi = isAi,
            aiCount = state.messages.size,
            onSelect = onSelectMode,
        )
        Spacer(Modifier.weight(1f))
        // 右侧：新建
        GlassIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = if (isAi) "新对话" else "新建笔记",
            onClick = onPlus,
            size = 44.dp,
        )
        Spacer(Modifier.width(8.dp))
        // 云端状态胶囊
        CloudStatusPill(
            configured = state.config.isConfigured,
            onClick = onStatus,
        )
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
            .height(44.dp)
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
            .height(36.dp)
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
            .padding(horizontal = 14.dp),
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

@Composable
private fun CloudStatusPill(configured: Boolean, onClick: () -> Unit) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(44.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.94f)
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
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dot by animateColorAsState(
            targetValue = if (configured) palette.success else palette.textFaint,
            animationSpec = tween(MiaoMotion.SETTLE_MS),
            label = "cloudDot",
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (configured) "云端" else "待配置",
            color = palette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ============================================================
// 侧边抽屉
// ============================================================

@Composable
private fun DrawerPanel(
    state: MiaoUiState,
    vm: MiaoViewModel,
    current: Screen,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onClearChat: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    val pendingTodos = state.todos.count { !it.done }
    val orderedConversations = state.conversations.sortedByDescending { it.updatedAt }
    val totalChars = state.conversations.sumOf { c -> c.messages.sumOf { it.content.length } }
    val estTokens = (totalChars / 1.6).roundToInt()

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
            .background(Color.White.copy(alpha = 0.97f))
            .border(1.dp, palette.hairline, shape)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 品牌头部
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(palette.primary, palette.accent))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "沐云杪AI",
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "v0.1.2 · 个人 AI 笔记",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
            GlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "关闭菜单",
                onClick = onClose,
                size = 34.dp,
            )
        }

        // 云端口径卡
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .pressable(onClick = onOpenSettings, shape = RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            elevation = 2.dp,
            color = palette.primary.copy(alpha = 0.06f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (state.config.isConfigured) palette.success else palette.warning),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.config.isConfigured) {
                            "云端 · ${state.config.provider.label}"
                        } else {
                            "云端 API 未配置"
                        },
                        color = palette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (state.config.isConfigured) {
                            state.config.model.ifBlank { "未选择模型" }
                        } else {
                            "点此填写 API Key 与模型"
                        },
                        color = palette.textSub,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // 新对话主按钮
        PrimaryButton(
            text = "开始新对话",
            icon = Icons.Rounded.Add,
            onClick = onNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        // 可滚动内容：会话历史 + 功能 + 设置
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            // —— 会话历史（参考 dsh-Go 会话列表 + Aiqyll 多会话） ——
            SectionLabel(
                text = "会话历史",
                modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp),
            )
            if (orderedConversations.isEmpty()) {
                Text(
                    text = "还没有会话，点上方「开始新对话」",
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                )
            } else {
                orderedConversations.forEach { conv ->
                    ConversationRow(
                        conversation = conv,
                        active = conv.id == state.currentConversationId && current is Screen.Chat,
                        onClick = { onSwitchConversation(conv.id) },
                        onDelete = { onDeleteConversation(conv.id) },
                    )
                }
            }

            // —— 功能入口 ——
            SectionLabel(
                text = "功能",
                modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp),
            )
            DrawerRow(
                icon = Icons.Rounded.Home,
                title = "常规首页",
                subtitle = "今日概览 · 待办 · 最近笔记",
                selected = current is Screen.Home,
                onClick = { onNavigate(Screen.Home) },
            )
            DrawerRow(
                icon = Icons.Rounded.List,
                title = "笔记",
                subtitle = "共 ${state.notes.size} 篇 · 搜索 / 标签 / 置顶",
                selected = current is Screen.Notes,
                onClick = { onNavigate(Screen.Notes) },
            )
            DrawerRow(
                icon = Icons.Rounded.CheckCircle,
                title = "待办清单",
                subtitle = if (state.todos.isEmpty()) "还没有待办" else "$pendingTodos 项未完成 · ${state.todos.count { it.done }}/${state.todos.size} 已完成",
                selected = current is Screen.Todos,
                onClick = { onNavigate(Screen.Todos) },
            )

            // —— 设置（参考 Aiqyll 分组设置：外观 / 对话记忆 / 用量与数据） ——
            SectionLabel(
                text = "设置",
                modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp),
            )
            DrawerRow(
                icon = Icons.Rounded.Star,
                title = "外观主题",
                subtitle = "当前：${MiaoPalettes.byId(state.themeId).name}",
                onClick = null,
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiaoPalettes.all.forEach { item ->
                            val selected = item.id == state.themeId
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .pressable(
                                        onClick = { vm.setTheme(item.id) },
                                        shape = CircleShape,
                                        scaleDown = 0.85f,
                                    )
                                    .then(
                                        if (selected) Modifier.border(2.dp, item.primary, CircleShape)
                                        else Modifier,
                                    )
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(item.primary, item.accent))),
                            )
                        }
                    }
                },
            )
            DrawerRow(
                icon = Icons.Rounded.Favorite,
                title = "笔记记忆",
                subtitle = if (state.memoryEnabled) "已开启：对话参考最近 5 条笔记" else "已关闭：对话不参考笔记",
                onClick = { vm.setMemoryEnabled(!state.memoryEnabled) },
                trailing = {
                    MiaoSwitch(
                        checked = state.memoryEnabled,
                        onCheckedChange = { vm.setMemoryEnabled(it) },
                    )
                },
            )
            DrawerRow(
                icon = MiaoIcons.Spark,
                title = "显示思考过程",
                subtitle = if (state.showReasoning) "已开启：回复上方折叠展示推理" else "已关闭：隐藏模型推理内容",
                onClick = { vm.setShowReasoning(!state.showReasoning) },
                trailing = {
                    MiaoSwitch(
                        checked = state.showReasoning,
                        onCheckedChange = { vm.setShowReasoning(it) },
                    )
                },
            )
            DrawerRow(
                icon = Icons.Rounded.Settings,
                title = "更多设置",
                subtitle = "云端 API 与模型 · 用量统计（约 $estTokens tokens）· 数据管理 · 关于",
                selected = current is Screen.Settings,
                onClick = onOpenSettings,
            )
            DrawerRow(
                icon = Icons.Rounded.Delete,
                title = "清空当前对话",
                subtitle = if (state.messages.isEmpty()) "当前没有对话记录" else "删除当前会话的 ${state.messages.size} 条消息",
                tint = palette.danger,
                onClick = if (state.messages.isEmpty()) null else onClearChat,
            )
        }

        // 底部信息
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.hairline),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "沐云杪AI · 全新重写版 v0.1.2",
                color = palette.textSub,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "GPL-3.0 · 动效参考 dsh-Go / Aiqyll",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
            Text(
                text = "github.com/Lqin469/MuyunMiaoAI",
                color = palette.textFaint,
                fontSize = 10.sp,
            )
        }
    }
}

/** 会话历史行（标题 + 消息数/相对时间 + 删除）。 */
@Composable
private fun ConversationRow(
    conversation: Conversation,
    active: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .pressable(onClick = onClick, shape = shape, scaleDown = 0.97f)
            .background(if (active) palette.primary.copy(alpha = 0.10f) else Color.Transparent, shape)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    if (active) palette.primary.copy(alpha = 0.14f)
                    else palette.text.copy(alpha = 0.06f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiaoIcons.Spark,
                contentDescription = null,
                tint = if (active) palette.primary else palette.textSub,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = conversation.title.ifBlank { "新对话" },
                color = if (active) palette.primary else palette.text,
                fontSize = 14.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = if (conversation.messages.isEmpty()) {
                    "空会话 · ${relativeTime(conversation.updatedAt)}"
                } else {
                    "${conversation.messages.size} 条消息 · ${relativeTime(conversation.updatedAt)}"
                },
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .pressable(onClick = onDelete, shape = CircleShape, scaleDown = 0.85f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = "删除会话",
                tint = palette.textFaint,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun DrawerRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean = false,
    tint: Color? = null,
    onClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(18.dp)
    val fg = tint ?: if (selected) palette.primary else palette.textSub
    val enabled = onClick != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .pressable(onClick = onClick, shape = shape, scaleDown = 0.97f)
                        .background(
                            if (selected) palette.primary.copy(alpha = 0.10f) else Color.Transparent,
                            shape,
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(fg.copy(alpha = if (selected) 0.14f else 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) fg else palette.textFaint.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = when {
                    !enabled -> palette.textFaint
                    selected -> palette.primary
                    else -> palette.text
                },
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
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
