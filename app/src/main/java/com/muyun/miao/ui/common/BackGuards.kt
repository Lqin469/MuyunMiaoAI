package com.muyun.miao.ui.common

import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.muyun.miao.core.util.BackEntry
import com.muyun.miao.core.util.BackRegistry

/**
 * v0.3.15：键盘/返回键统一守卫（重写 v0.3.14 的多 BackHandler 方案）。
 *
 * 问题根因：
 *  - v0.3.14 给每个页面各注册一个系统 BackHandler，并用组合期读取的 `WindowInsets.isImeVisible`
 *    控制启用；IME 显隐状态更新、弹层位于独立 Dialog 窗口、以及 `SoftwareKeyboardController.hide()`
 *    对 AndroidView(EditText) 无效等情况，会让返回键绕过收键盘直接触发退页/关弹层/丢草稿。
 *
 * 现在：
 *  1. 页面/弹层仍写 `AppBackHandler { ... }`，但只登记到 [BackRegistry]，不直接占用系统返回回调；
 *  2. 根级 [ImeBackGuard] 是 Activity 窗口唯一的系统 BackHandler，**始终启用**：每次按返回时
 *     动态查询当前窗口 insets / 输入法状态，键盘可见 → 只收起键盘且不回调页面；否则按 LIFO
 *     分发页面返回；
 *  3. Dialog 内使用 [AppDialogBackGuard]：Dialog 设为 dismissOnBackPress=false，键盘可见只收键盘，
 *     否则才关闭弹层，避免在对话框输入（重命名、角色卡、全屏输入、优化要求等）时丢草稿。
 */
@Composable
fun AppBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val latest by rememberUpdatedState(onBack)
    val entry = remember { BackEntry() }
    DisposableEffect(entry) {
        BackRegistry.add(entry)
        onDispose { BackRegistry.remove(entry) }
    }
    SideEffect {
        entry.enabled = enabled
        entry.action = { latest() }
    }
}

/** Activity 窗口唯一的系统返回回调：键盘优先只收键盘，键盘收起后才分发页面返回。 */
@Composable
fun ImeBackGuard() {
    val view = LocalView.current
    BackHandler(enabled = true) {
        if (ImeBridge.isVisible(view)) {
            ImeBridge.hide(view)
        } else if (!BackRegistry.dispatch()) {
            // 没有任何页面回调（如权限引导页）：按系统默认返回桌面，不残留无响应
            runCatching { (view.context as? Activity)?.moveTaskToBack(true) }
        }
    }
}

/** Dialog 窗口内的返回守卫：键盘可见只收键盘，否则才执行 onDismiss。 */
@Composable
fun AppDialogBackGuard(onDismiss: () -> Unit) {
    val view = LocalView.current
    val latest by rememberUpdatedState(onDismiss)
    BackHandler(enabled = true) {
        if (ImeBridge.isVisible(view)) {
            ImeBridge.hide(view)
        } else {
            latest()
        }
    }
}

object ImeBridge {
    /** 动态判断当前窗口软键盘是否可见（窗口 insets + 输入法状态 + 高度差兜底）。 */
    fun isVisible(view: View): Boolean {
        runCatching {
            val insets = ViewCompat.getRootWindowInsets(view)
            if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val insets = view.rootWindowInsets
                if (insets != null && insets.isVisible(android.view.WindowInsets.Type.ime())) return true
            }
        }
        // 注意：不使用 IMM.isAcceptingText 兜底——键盘收起后输入框仍保持焦点时它可能持续为 true，
        // 会导致第二次返回仍被当成「键盘可见」而无法退页。
        // 高度差兜底：可见区域比根视图矮出 18% 以上视为键盘占据（避开状态栏/导航栏的小差值）
        runCatching {
            val rootH = view.rootView.height
            if (rootH > 0) {
                val r = Rect()
                view.getWindowVisibleDisplayFrame(r)
                val visible = r.bottom - r.top
                if (visible > 0 && rootH - visible > rootH * 0.18f) return true
            }
        }
        return false
    }

    /** 收起软键盘（同时走 InputMethodManager 与 WindowInsetsController，兼容 AndroidView EditText 与 Compose 输入框）。 */
    fun hide(view: View) {
        runCatching {
            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val target = view.findFocus() ?: view
            val token = target.windowToken ?: view.windowToken
            if (imm != null && token != null) imm.hideSoftInputFromWindow(token, 0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { view.windowInsetsController?.hide(android.view.WindowInsets.Type.ime()) }
        }
        // view 可能还没刷新布局，下一帧再兜底一次，避免部分 ROM 首次 hide 不生效
        runCatching {
            view.post {
                runCatching {
                    val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    val target = view.findFocus() ?: view
                    val token = target.windowToken ?: view.windowToken
                    if (imm != null && token != null) imm.hideSoftInputFromWindow(token, 0)
                }
            }
        }
    }
}
