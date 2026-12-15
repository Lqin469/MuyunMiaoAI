package com.muyun.miao

import com.muyun.miao.core.ui.MiaoIcons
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoBackground
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoTheme
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.ChatScreen
import com.muyun.miao.ui.EditorScreen
import com.muyun.miao.ui.HomeScreen
import com.muyun.miao.ui.NotesScreen
import com.muyun.miao.ui.Screen
import com.muyun.miao.ui.SettingsScreen
import com.muyun.miao.ui.TodosScreen
import kotlinx.coroutines.delay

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

private data class TabSpec(
    val screen: Screen,
    val label: String,
    val icon: ImageVector,
)

private val tabs = listOf(
    TabSpec(Screen.Home, "首页", Icons.Rounded.Home),
    TabSpec(Screen.Notes, "笔记", Icons.Rounded.List),
    TabSpec(Screen.Chat, "对话", MiaoIcons.Spark),
    TabSpec(Screen.Settings, "设置", Icons.Rounded.Settings),
)

private fun Screen.isTab(): Boolean =
    this is Screen.Home || this is Screen.Notes || this is Screen.Chat || this is Screen.Settings

private fun Screen.tabIndex(): Int = when (this) {
    Screen.Home -> 0
    Screen.Notes -> 1
    Screen.Chat -> 2
    Screen.Settings -> 3
    else -> -1
}

private fun Screen.depth(): Int = when (this) {
    is Screen.Editor, is Screen.Todos -> 1
    else -> 0
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiaoRoot(vm: MiaoViewModel, state: com.muyun.miao.MiaoUiState) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val current = stack.last()
    val imeVisible = WindowInsets.isImeVisible

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else stack.clear().also { stack.add(Screen.Home) }
    }

    fun selectTab(screen: Screen) {
        if (stack.size == 1 && stack.last() == screen) return
        stack.clear()
        stack.add(screen)
    }

    BackHandler(enabled = stack.size > 1 || current !is Screen.Home) { back() }

    MiaoBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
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
                        val bothTab = from.isTab() && to.isTab()
                        val forward = when {
                            bothTab -> to.tabIndex() > from.tabIndex()
                            else -> to.depth() >= from.depth()
                        }
                        val enter = when {
                            bothTab -> fadeIn(tween(MiaoMotion.SETTLE_MS, easing = MiaoMotion.Emphasized)) +
                                slideInVertically(tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Emphasized)) { it / 12 } +
                                scaleIn(
                                    animationSpec = tween(MiaoMotion.PAGE_MS, easing = MiaoMotion.Emphasized),
                                    initialScale = 0.98f,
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
                            bothTab -> fadeOut(tween(MiaoMotion.QUICK_MS))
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
                            onOpenNotes = { selectTab(Screen.Notes) },
                            onOpenTodos = { push(Screen.Todos) },
                            onOpenChat = { selectTab(Screen.Chat) },
                        )
                        Screen.Notes -> NotesScreen(
                            state = state,
                            vm = vm,
                            onOpenNote = { id -> push(Screen.Editor(id)) },
                        )
                        Screen.Chat -> ChatScreen(
                            state = state,
                            vm = vm,
                            onOpenSettings = { selectTab(Screen.Settings) },
                        )
                        Screen.Settings -> SettingsScreen(state = state, vm = vm)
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
            if (current.isTab() && !imeVisible) {
                BottomBar(
                    current = current,
                    onSelect = { selectTab(it) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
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

@Composable
private fun BottomBar(
    current: Screen,
    onSelect: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = MiaoColors.current
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(12.dp, shape, clip = false, ambientColor = palette.primary.copy(alpha = 0.20f), spotColor = palette.primary.copy(alpha = 0.16f))
            .clip(shape)
            .background(palette.glass)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = current == tab.screen
            val bg by animateColorAsState(
                targetValue = if (selected) palette.primary.copy(alpha = 0.12f) else Color.Transparent,
                animationSpec = tween(MiaoMotion.SETTLE_MS),
                label = "tabBg",
            )
            val fg by animateColorAsState(
                targetValue = if (selected) palette.primary else palette.textFaint,
                animationSpec = tween(MiaoMotion.QUICK_MS),
                label = "tabFg",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .pressable(
                        onClick = { onSelect(tab.screen) },
                        shape = RoundedCornerShape(22.dp),
                        scaleDown = MiaoMotion.TAB_SCALE,
                    )
                    .background(bg, RoundedCornerShape(22.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = fg,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    text = tab.label,
                    color = fg,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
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
                    .padding(bottom = 112.dp, start = 24.dp, end = 24.dp)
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
